package com.hsh.mybrowser;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 🎤 말로 바로가기 추가 — "네이버 추가해 줘", "경기도청 바로가기 넣어줘" 처럼 말하면 찾아서 홈(또는 폴더)에 담는다.
 *
 * 부르는 곳
 * - 홈 그리드의 `🎤 말로 추가` 타일(`+ 추가` 바로 옆) → Bridge.voiceShortcut()
 * - 바로가기 시트의 '말로 바로가기 추가' 줄 → ShortcutFolderSheet
 * - MainActivity.onActivityResult 한 줄이 인식 결과를 이 파일로 넘김 (Feature에는 결과 알림이 없음)
 *
 * 외부 AI 토큰 없이 도는 2단계
 * 1) `Pure.SITES` 사전(한국에서 자주 쓰는 사이트 80여 개) — 즉시 맞춰서 바로 담음
 * 2) 사전에 없으면 다음(Daum) 검색 결과를 백그라운드에서 받아 `○○ (도메인) 추가할까요?` 1탭 확인 후 담음
 *    (검색도 실패하면 이름·주소를 직접 넣는 창을 열어 준다)
 *
 * ※ 1.0.90: 확인 창은 시스템 AlertDialog 대신 **둥근 카드**(SheetUi.confirmSite) — 파비콘/첫 글자 배지 +
 *   굵은 이름 + 도메인 + "바로가기에 추가할까요?" + [취소]·[추가] 50:50. 폭은 화면폭−32dp(최대 380dp)라
 *   폴드 커버 화면에서도 오른쪽 버튼이 잘리지 않는다. 직접 입력 창도 같은 카드 모양(키보드가 올라와도 스크롤).
 *
 * ※ 기기 음성 인식기(삼성·구글)가 없으면 곧바로 직접 입력 창으로 넘어간다 — RECORD_AUDIO 권한은 쓰지 않음
 *   (시스템 음성 인식 창이 알아서 처리. AndroidManifest의 <queries> 두 줄이 있어야 인식기를 찾을 수 있음)
 * ※ 화면·저장은 ShortcutFolderSheet/ShortcutFolderStore가 맡고, 이 파일은 '말 → 이름·주소'만 한다.
 */
final class VoiceShortcutAdd implements Feature {

    /** 음성 인식 창 요청 번호 (MainActivity.REQ_FILE = 11 과 겹치지 않게) */
    static final int REQ_SPEECH = 12;

    final MainActivity a;

    /** 담을 폴더 이름 ("" = 홈) — 말을 시작할 때 정해 둔다 */
    private String folder = "";
    /** 요청 순서 — 늦게 온 검색 결과가 다음 요청을 덮지 않게 */
    private int seq;
    private Dialog dialog;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    VoiceShortcutAdd(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 시작

    /** 🎤 말로 추가 (intoFolder "" = 홈) */
    void start(String intoFolder) {
        folder = ShortcutFolderStore.Pure.folderOrHome(a.shortcuts.store.all(),
                intoFolder == null ? "" : intoFolder);
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "사이트 이름을 말해 주세요 (예: 네이버, 경기도청)");
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
        if (!canRecognize() || i.resolveActivity(a.getPackageManager()) == null) {
            a.toast("이 폰에서는 음성 인식을 쓸 수 없어요");
            askManually("", false);
            return;
        }
        try {
            a.startActivityForResult(i, REQ_SPEECH);
        } catch (ActivityNotFoundException | SecurityException e) {
            askManually("", false);   // 인식기를 못 열면 직접 입력으로
        }
    }

    /** 기기에 음성 인식기가 있는지 (없으면 직접 입력으로 넘어감) */
    private boolean canRecognize() {
        try {
            if (SpeechRecognizer.isRecognitionAvailable(a)) return true;
        } catch (RuntimeException ignored) {
        }
        try {
            Intent service = new Intent(RecognitionService.SERVICE_INTERFACE);
            return !a.getPackageManager().queryIntentServices(service, 0).isEmpty();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    /** 음성 인식 결과 받기 — 처리했으면 true (MainActivity.onActivityResult에서 한 줄로 부름) */
    boolean onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_SPEECH) return false;
        if (resultCode != Activity.RESULT_OK) return true;   // 그냥 취소 — 조용히
        ArrayList<String> list = data == null
                ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        String said = list != null && !list.isEmpty() && list.get(0) != null ? list.get(0).trim() : "";
        if (said.isEmpty()) {
            a.toast("말을 듣지 못했어요");
            askManually("", true);
            return true;
        }
        handle(said);
        return true;
    }

    // ------------------------------------------------------------------ 말 → 사이트

    /** 말한 문장(또는 직접 입력한 이름)을 사이트로 → 사전에 있으면 바로 담고, 없으면 검색 */
    void handle(String said) {
        final String core = Pure.clean(said);
        if (core.isEmpty()) {
            askManually("", true);
            return;
        }
        Pure.Site hit = Pure.lookup(core);
        if (hit != null) {
            add(hit);
            return;
        }
        final String query = Pure.stripParticle(core);
        final int my = ++seq;
        a.toast("'" + query + "'을(를) 찾아볼게요");
        io.execute(() -> {
            List<Pure.Site> found = findAllOnWeb(query);
            a.runOnUiThread(() -> {
                if (my != seq) return;   // 그사이 새로 말했으면 이 결과는 버림
                if (found.isEmpty()) {
                    a.toast("'" + query + "'을(를) 못 찾았어요");
                    askManually(query, true);
                } else {
                    confirmCandidate(found, 0, query);
                }
            });
        });
    }

    /** 무료 웹 검색 (백그라운드 스레드) — Daum 모바일 결과에서 공식 사이트 상자 → 일반 결과 순 */
    private Pure.Site search(String query) {
        return findOnWeb(query);
    }

    /**
     * 사이트 하나를 무료 웹 검색으로 찾기 (백그라운드 스레드에서 부를 것 — 네트워크를 쓴다).
     * 말로 이동(VoiceCommand)도 같은 길을 쓴다.
     */
    Pure.Site findOnWeb(String query) {
        String html = fetch(Pure.searchUrl(query));
        return html == null ? null : Pure.parseDaum(html, query);
    }
    /** 다음 검색 결과의 사이트 후보 (최대 5개, 도메인 겹침 없음) — 말로 추가·말로 이동(다른 사이트)이 함께 쓴다 */
    List<Pure.Site> findAllOnWeb(String query) {
        String html = fetch(Pure.searchUrl(query));
        return html == null ? new ArrayList<>() : Pure.parseDaumCandidates(html, query);
    }
    
    private String fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(9000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36"
                    + " (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 900000) break;   // 검색 페이지는 이보다 작다 (무한히 받지 않게)
            }
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ------------------------------------------------------------------ 담기·묻기

    /** 사이트를 지금 목록(홈 또는 폴더)에 담기 — 이미 있으면 알려만 줌 */
    private void add(Pure.Site s) {
        dismiss();
        String f = ShortcutFolderStore.Pure.folderOrHome(a.shortcuts.store.all(), folder);
        boolean ok = a.shortcuts.store.add(s.name, s.url, f);
        if (ok) {
            a.toast(f.isEmpty() ? s.name + " 바로가기를 홈에 추가했어요"
                    : "'" + f + "' 폴더에 " + s.name + " 추가했어요");
            if (a.shortcuts.isOpen()) a.shortcuts.render();   // 시트가 떠 있으면 목록도 새로
        } else {
            a.toast(s.name + "은(는) 이미 바로가기에 있어요");
        }
    }

    /** 검색으로 찾은 사이트 — 잘못 찾을 수 있으니 1탭으로 확인 (1.0.90 둥근 카드) */
    private void confirmCandidate(final List<Pure.Site> candidates, final int idx, final String query) {
        dismiss();
        Pure.Site s = candidates.get(idx);
        boolean hasNext = idx + 1 < candidates.size();
        String ask = candidates.size() >= 2 ? "바로가기에 추가할까요? (" + (idx + 1) + "/" + candidates.size() + ")" : "바로가기에 추가할까요?";
        dialog = SheetUi.confirmSite(a, s.name, s.url, ask, "추가", () -> add(s), "이 사이트 아님", () -> { if (hasNext) { confirmCandidate(candidates, idx + 1, query); } else { a.toast("다른 후보가 없어요. 직접 입력해 보세요"); askManually(query, true); } }, "웹 검색", () -> { dismiss(); a.bars.go(a.bars.searchUrl(query)); });
        dialog.show();
    }

    /**
     * 직접 입력 카드 (음성 인식기가 없거나, 듣지 못했거나, 검색으로 못 찾았을 때).
     * alsoUrl = true 면 주소 칸도 함께 — 이름만 넣어도 되고, 주소를 넣으면 그대로 담는다.
     */
    private void askManually(String name, boolean alsoUrl) {
        dismiss();
        LinearLayout box = SheetUi.card(a, 24);
        box.addView(SheetUi.heading(a, alsoUrl ? "직접 입력" : "말로 추가", 17));
        EditText nameIn = SheetUi.input(a, name, "사이트 이름 (예: 경기도청)", 40);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        p1.topMargin = a.dp(16);
        box.addView(nameIn, p1);
        EditText urlIn = null;
        if (alsoUrl) {
            urlIn = SheetUi.input(a, "", "주소 (모르면 비워 두세요 — 예: gg.go.kr)", 200);
            LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            p2.topMargin = a.dp(8);
            box.addView(urlIn, p2);
        }
        final EditText urlField = urlIn;
        LinearLayout btns = SheetUi.buttons(a, "취소", v -> dismiss(), "추가",
                a.accent(), a.onAccent(), v -> {
                    String n = nameIn.getText().toString().trim();
                    String u = urlField == null ? "" : urlField.getText().toString().trim();
                    if (n.isEmpty() && u.isEmpty()) {
                        a.toast("이름이나 주소를 입력해 주세요");
                        return;
                    }
                    if (!u.isEmpty()) {
                        String url = Pure.fullUrl(u);
                        if (url.isEmpty()) {
                            a.toast("주소가 올바르지 않아요 (예: gg.go.kr)");
                            return;
                        }
                        add(new Pure.Site(ShortcutFolderStore.Pure.title(n, url), url));
                        return;
                    }
                    dismiss();
                    handle(n);
                });
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        p3.topMargin = a.dp(18);
        box.addView(btns, p3);
        dialog = SheetUi.cardDialog(a, box);
        dialog.show();
        nameIn.requestFocus();
    }

    private void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    @Override
    public void onDestroy() {
        seq++;
        io.shutdownNow();
        dismiss();
    }

    // ================================================================== 순수 로직

    /** 안드로이드 없이 도는 부분 (tests/VoiceShortcutCheck.java가 JDK로 확인 — 여기엔 안드로이드 import 금지) */
    static final class Pure {
        private Pure() {
        }

        /** 찾은 사이트 한 곳 */
        static final class Site {
            final String name;
            final String url;

            Site(String name, String url) {
                this.name = name == null ? "" : name.trim();
                this.url = url == null ? "" : url.trim();
            }
        }

        /**
         * 자주 쓰는 사이트 사전 — {이름, 주소, 별칭…}.
         * 별칭은 서로 겹치지 않게 (같은 별칭이 두 사이트에 있으면 어느 쪽인지 알 수 없음 — 테스트가 확인).
         * 주소는 휴대폰에서 열기 좋은 모바일 주소를 우선.
         */
        static final String[][] SITES = {
                {"네이버", "https://m.naver.com", "naver", "네이버닷컴"},
                {"유튜브", "https://m.youtube.com", "youtube", "유튜부", "유투브"},
                {"구글", "https://www.google.com", "google"},
                {"다음", "https://m.daum.net", "daum"},
                {"쿠팡", "https://m.coupang.com", "coupang"},
                {"네이버 지도", "https://m.map.naver.com", "네이버지도", "지도"},
                {"카카오맵", "https://map.kakao.com", "카카오맵", "카카오지도", "카카오 맵", "다음지도"},
                {"나무위키", "https://namu.wiki", "namuwiki"},
                {"당근", "https://www.daangn.com", "당근마켓", "당근 마켓", "daangn"},
                {"멜론", "https://m.melon.com", "melon"},
                {"지마켓", "https://m.gmarket.co.kr", "gmarket", "G마켓"},
                {"11번가", "https://m.11st.co.kr", "11st", "십일번가"},
                {"옥션", "https://m.auction.co.kr", "auction"},
                {"정부24", "https://www.gov.kr", "정부이십사", "gov24"},
                {"홈택스", "https://www.hometax.go.kr", "hometax", "국세청홈택스"},
                {"코레일", "https://www.letskorail.com", "korail", "코레일톡", "기차예매"},
                {"에스알", "https://etk.srail.kr", "SRT", "srt", "에스알티"},
                {"클리앙", "https://www.clien.net", "clien", "clien.net"},
                {"디시인사이드", "https://m.dcinside.com", "디시", "dcinside"},
                {"루리웹", "https://m.ruliweb.com", "ruliweb"},
                {"뽐뿌", "https://www.ppomppu.co.kr", "ppomppu"},
                {"에펨코리아", "https://www.fmkorea.com", "펨코", "fmkorea"},
                {"보배드림", "https://www.bobaedream.co.kr", "bobaedream"},
                {"엠엘비파크", "https://mlbpark.donga.com", "MLB파크", "mlbpark", "파크"},
                {"에스엘알클럽", "https://www.slrclub.com", "SLR클럽", "slrclub"},
                {"인스타그램", "https://www.instagram.com", "인스타", "instagram", "insta"},
                {"페이스북", "https://m.facebook.com", "페북", "facebook"},
                {"엑스", "https://x.com", "X", "트위터", "twitter"},
                {"깃허브", "https://github.com", "github", "git hub"},
                {"클로드", "https://claude.ai", "claude", "클로드AI"},
                {"챗지피티", "https://chatgpt.com", "챗GPT", "chatgpt", "gpt", "지피티", "gtp", "지티피", "쳇GPT", "쳇지피티"},   // gtp·지티피 = 음성 인식이 자주 바꿔 적는 말 (2.0.47, 사용자 요청)
                {"제미나이", "https://gemini.google.com", "gemini", "제미니"},
                {"넷플릭스", "https://www.netflix.com", "netflix"},
                {"티빙", "https://www.tving.com", "tving"},
                {"웨이브", "https://www.wavve.com", "wavve"},
                {"왓챠", "https://watcha.com", "watcha"},
                {"디즈니플러스", "https://www.disneyplus.com", "디즈니", "disney"},
                {"쿠팡플레이", "https://www.coupangplay.com", "coupangplay"},
                {"유튜브 뮤직", "https://music.youtube.com", "유튜브뮤직", "youtubemusic"},
                {"배달의민족", "https://www.baemin.com", "배민", "baemin"},
                {"요기요", "https://www.yogiyo.co.kr", "yogiyo"},
                {"알라딘", "https://www.aladin.co.kr", "aladin"},
                {"교보문고", "https://www.kyobobook.co.kr", "교보", "kyobo"},
                {"예스24", "https://www.yes24.com", "yes24", "예스이십사"},
                {"리디", "https://ridibooks.com", "ridibooks", "리디북스"},
                {"토스", "https://toss.im", "toss"},
                {"카카오뱅크", "https://m.kakaobank.com", "kakaobank"},
                {"국민은행", "https://m.kbstar.com", "KB국민은행", "kbstar", "kb"},
                {"신한은행", "https://m.shinhan.com", "신한", "shinhan"},
                {"우리은행", "https://m.wooribank.com", "우리", "wooribank"},
                {"하나은행", "https://m.hanabank.com", "하나", "hanabank"},
                {"농협", "https://m.nonghyup.com", "농협은행", "nonghyup"},
                {"네이버페이", "https://m.pay.naver.com", "naverpay"},
                {"카카오페이", "https://m.kakaopay.com", "kakaopay"},
                {"지그재그", "https://m.zigzag.kr", "zigzag"},
                {"무신사", "https://www.musinsa.com", "musinsa"},
                {"올리브영", "https://m.oliveyoung.co.kr", "oliveyoung"},
                {"마켓컬리", "https://www.kurly.com", "컬리", "kurly"},
                {"이마트", "https://emart.ssg.com", "emart"},
                {"쓱", "https://www.ssg.com", "SSG", "쓱닷컴", "ssg"},
                {"홈플러스", "https://www.homeplus.co.kr", "homeplus"},
                {"다이소", "https://www.daisomall.co.kr", "daiso", "다이소몰"},
                {"네이버 블로그", "https://m.blog.naver.com", "블로그", "naverblog"},
                {"티스토리", "https://www.tistory.com", "tistory"},
                {"브런치", "https://brunch.co.kr", "brunch"},
                {"레딧", "https://www.reddit.com", "reddit"},
                {"아마존", "https://www.amazon.com", "amazon"},
                {"알리익스프레스", "https://m.aliexpress.com", "알리", "aliexpress"},
                {"테무", "https://www.temu.com", "temu"},
                {"쉬인", "https://www.shein.com", "shein"},
                {"트위치", "https://m.twitch.tv", "twitch"},
                {"네이버 웹툰", "https://comic.naver.com", "웹툰", "naverwebtoon"},
                {"카카오웹툰", "https://webtoon.kakao.com", "kakaowebtoon"},
                {"네이버 카페", "https://m.cafe.naver.com", "카페", "navercafe"},
                {"다음 카페", "https://m.cafe.daum.net", "daumcafe", "다음카페"},
                {"에브리타임", "https://everytime.kr", "everytime", "에타"},
                {"잡코리아", "https://www.jobkorea.co.kr", "jobkorea"},
                {"사람인", "https://www.saramin.co.kr", "saramin"},
                {"알바천국", "https://www.alba.co.kr", "albamon", "알바몬"},
                {"워크넷", "https://www.work.go.kr", "worknet", "고용노동부워크넷"},
                {"고용24", "https://www.work24.go.kr", "work24"},
                {"기상청", "https://www.weather.go.kr", "weather", "날씨"},
                {"스포티파이", "https://open.spotify.com", "spotify"},
                {"인프런", "https://www.inflearn.com", "inflearn"},
                {"노션", "https://www.notion.so", "notion"},
                {"네이버 메일", "https://mail.naver.com", "네이버메일", "navermail", "네이버 메일함", "메일"},
                {"지메일", "https://mail.google.com", "Gmail", "gmail", "구글메일", "구글 메일"},
                {"다음 메일", "https://mail.daum.net", "다음메일", "daummail", "한메일"},
                {"중고나라", "https://cafe.naver.com/joonggonara", "joonggonara"},
                {"번개장터", "https://m.bunjang.co.kr", "bunjang", "번개"},
                {"오늘의집", "https://ohou.se", "ohou", "오늘의 집"},
        };

        /** 뒤에 붙는 군더더기 (동사·불용어) — 긴 것부터 뗀다 */
        private static final String[] TAIL_WORDS = {
                "추가해주세요", "추가해줄래", "추가해줘", "추가해", "추가해요", "추가",
                "등록해주세요", "등록해줘", "등록해", "등록",
                "넣어주세요", "넣어줘", "넣어줄래", "넣어",
                "만들어줘", "만들어", "열어줘", "열어줄래", "열어", "보여줘", "보여",
                "검색해줘", "검색해", "찾아줘", "찾아",
                "바로가기", "홈페이지", "웹사이트", "사이트", "페이지", "링크", "즐겨찾기", "다이얼",
                "부탁해요", "부탁해", "부탁", "제발", "좀", "해줘", "해", "줘", "줌", "요",
        };

        /** 앞에 붙는 군더더기 (한 글자는 이름을 망칠 수 있어 두 글자 이상만) */
        private static final String[] HEAD_WORDS = {
                "저기요", "저기", "이거", "그거", "저거", "제발", "우리", "내가", "나", "내", "좀", "음", "어", "그",
        };

        /** 뗄 수 있는 조사 (이름 끝에 붙은 것만 · 뗀 뒤 두 글자 이상 남을 때) */
        private static final String[] PARTICLES = {
                "에서", "으로", "에게", "한테", "을", "를", "이", "가", "은", "는",
        };

        /** 검색엔진·광고·추적 링크 (바로가기로 삼지 않음) */
        private static final String[] BAD_HOSTS = {
                "duckduckgo.com", "html.duckduckgo.com", "lite.duckduckgo.com",
                "search.daum.net", "m.search.daum.net", "search.zum.com",
                "search.naver.com", "m.search.naver.com", "help.naver.com", "m.help.naver.com",
                "google.com", "www.google.com", "google.co.kr", "bing.com", "www.bing.com",
                "policies.google.com", "accounts.google.com", "support.google.com",
        };
        private static final String[] BAD_PARTS = {
                "doubleclick", "googlesyndication", "googleadservices", "ader.naver", "adcr.naver",
                "criteo", "taboola", "outbrain", "partners.coupang", "link.coupang",
        };

        /** Daum 검색 주소는 SearchUrls.Pure.DAUM_FREE 한 곳 (1.0.97) */

        /**
         * 2.0.79 — Rust 사전 엔진에 넘길 표. 위 {@link #SITES} 하나가 원본이고,
         * 엔진(`VoiceData::parse`)이 이 줄들을 그대로 읽어 이름·별칭을 맞춘다 (표를 두 곳에 적지 않게).
         */
        static String engineSites() {
            StringBuilder b = new StringBuilder();
            for (String[] s : SITES) {
                b.append("SITE\t").append(s[0]).append('\t').append(s[1]);
                for (int i = 2; i < s.length; i++) b.append('\t').append(s[i]);
                b.append('\n');
            }
            b.append("TAILW\t").append(Engine.list(TAIL_WORDS)).append('\n');
            b.append("HEADW\t").append(Engine.list(HEAD_WORDS)).append('\n');
            b.append("VPART\t").append(Engine.list(PARTICLES)).append('\n');
            return b.toString();
        }

        // ---------------------------------------------------------------- 이름 다듬기

        /** 말한 문장에서 사이트 이름만 남김: "네이버 추가해 줘" → "네이버" */
        static String clean(String said) {
            if (said == null) return "";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < said.length(); i++) {
                char c = said.charAt(i);
                // 글자·숫자·공백·마침표(naver.com 같은 주소)만 남기고 따옴표·물음표 등은 공백으로
                sb.append(Character.isLetterOrDigit(c) || Character.isWhitespace(c) || c == '.' ? c : ' ');
            }
            String s = sb.toString().replaceAll("\\s+", " ").trim();
            while (s.endsWith(".")) s = s.substring(0, s.length() - 1).trim();
            s = stripHead(s);
            for (int guard = 0; guard < 12; guard++) {
                String cut = longestTail(s);
                if (cut == null) break;
                s = s.substring(0, s.length() - cut.length()).trim();
            }
            return isStopwordOnly(s) ? "" : s.trim();
        }

        private static String stripHead(String s) {
            String best = null;
            for (String w : HEAD_WORDS) {
                if (s.equals(w)) return "";
                if (s.startsWith(w + " ") && (best == null || w.length() > best.length())) best = w;
            }
            return best == null ? s : s.substring(best.length()).trim();
        }

        /** 끝에 붙은 군더더기 중 가장 긴 것 (뗀 뒤 이름이 남을 때만) */
        private static String longestTail(String s) {
            String best = null;
            for (String w : TAIL_WORDS) {
                if (!s.endsWith(w)) continue;
                int keep = s.length() - w.length();
                int need = w.length() >= 2 ? 1 : 2;   // '해'·'줘' 한 글자는 이름을 지우지 않게
                if (keep < need) continue;
                if (best == null || w.length() > best.length()) best = w;
            }
            return best;
        }

        private static boolean isStopwordOnly(String s) {
            String t = s.trim();
            if (t.isEmpty()) return true;
            for (String w : TAIL_WORDS) if (t.equals(w)) return true;
            for (String w : HEAD_WORDS) if (t.equals(w)) return true;
            return false;
        }

        /** 끝의 조사 하나만 뗀다 ("네이버를" → "네이버") — "네이버 지도"의 '도'는 건드리지 않음 */
        static String stripParticle(String s) {
            String t = s == null ? "" : s.trim();
            for (String p : PARTICLES) {
                if (t.length() - p.length() >= 2 && t.endsWith(p)) {
                    return t.substring(0, t.length() - p.length()).trim();
                }
            }
            return t;
        }

        /** 비교용으로 공백·문장부호를 없애고 소문자로 */
        static String squash(String s) {
            if (s == null) return "";
            String t = s.toLowerCase();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                if (Character.isLetterOrDigit(c)) sb.append(c);
            }
            return sb.toString();
        }

        // ---------------------------------------------------------------- 사전

        /** 말한 문장 → 사이트 (사전에 없으면 null) */
        static Site lookup(String said) {
            // 2.0.79 — Rust 사전 엔진이 있으면 그 결과 (같은 표·같은 판단 순서)
            String[] byEngine = Engine.lookup(said);
            if (byEngine != null) return byEngine.length < 2 ? null : new Site(byEngine[0], byEngine[1]);
            String core = clean(said);
            Site s = match(core);
            if (s != null) return s;
            String p = stripParticle(core);
            return p.equals(core) ? null : match(p);
        }

        /** 이름·별칭과 맞춰 보기: 정확히 같은 것 → 이름이 들어 있는 것(긴 별칭 먼저) */
        static Site match(String core) {
            String n = squash(core);
            if (n.isEmpty()) return null;
            for (String[] s : SITES) {
                if (squash(s[0]).equals(n)) return site(s);
                for (int i = 2; i < s.length; i++) if (squash(s[i]).equals(n)) return site(s);
            }
            if (n.length() < 2) return null;
            String best = null;
            String[] bestSite = null;
            for (String[] s : SITES) {
                for (int i = 2; i < s.length; i++) {
                    String alias = squash(s[i]);
                    if (alias.length() < 2) continue;
                    if (n.contains(alias) || alias.contains(n)) {
                        if (best == null || alias.length() > best.length()) {
                            best = alias;
                            bestSite = s;
                        }
                    }
                }
            }
            return bestSite == null ? null : site(bestSite);
        }

        private static Site site(String[] s) {
            return new Site(s[0], s[1]);
        }

        // ---------------------------------------------------------------- 검색 결과 읽기

        static String searchUrl(String query) {
            return SearchUrls.Pure.daumFree(query);
        }
        static Site parseDaum(String html, String query) {
            List<Site> list = parseDaumCandidates(html, query);
            return list.isEmpty() ? null : list.get(0);
        }
        /**
         * Daum 모바일 검색 결과에서 사이트를 하나 고른다.
         * 1) 공식 사이트 상자(<c-link slot="title" data-href="…">) — 가장 정확
         * 2) 일반 결과 중 글에 말한 이름이 들어 있는 첫 링크
         * 검색엔진·광고 링크는 건너뛴다. 없으면 null.
         */
        static List<Site> parseDaumCandidates(String html, String query) {
            List<Site> out = new ArrayList<>(); java.util.HashSet<String> seen = new java.util.HashSet<>();
            if (html == null || html.isEmpty()) return out;
            Matcher m = Pattern.compile("<c-link\\b([^>]*)>(.*?)</c-link>", Pattern.DOTALL).matcher(html);
            while (m.find()) {
                if (m.group(1).indexOf("slot=\"title\"") < 0) continue;   // 하위 메뉴 링크·다른 칸 제외
                Site s = make(stripTags(m.group(2)), attr(m.group(1), "data-href"));
                if (s != null && seen.add(hostKey(s.url))) { out.add(s); if (out.size() >= 5) return out; }
            }
            String want = squash(query);
            if (want.length() < 2) return out;
            Matcher a = Pattern.compile("<a\\b([^>]*)>(.*?)</a>", Pattern.DOTALL).matcher(html);
            while (a.find()) {
                String text = stripTags(a.group(2));
                if (!squash(text).contains(want)) continue;
                Site s = make(text, attr(a.group(1), "href"));
                if (s != null && seen.add(hostKey(s.url))) { out.add(s); if (out.size() >= 5) return out; }
            }
            return out;
        }
  private static String hostKey(String url) { if (url == null) return ""; String h = url.toLowerCase(java.util.Locale.ROOT); int p = h.indexOf("://"); if (p >= 0) h = h.substring(p + 3); int s = h.indexOf('/'); if (s >= 0) h = h.substring(0, s); if (h.startsWith("www.")) h = h.substring(4); else if (h.startsWith("m.")) h = h.substring(2); return h; }
        /** 제목 + 주소 → 사이트 (주소가 검색엔진·광고면 null) */
        static Site make(String title, String url) {
            String u = fixUrl(url);
            if (u.isEmpty() || !plausible(u)) return null;
            String name = tidy(title);
            if (name.isEmpty()) name = ShortcutFolderStore.Pure.host(u);
            return new Site(name, u);
        }

        /** 결과의 주소 (http/https 만 · //로 시작하는 것은 https) */
        static String fixUrl(String url) {
            String u = url == null ? "" : unescape(url).trim();
            while (u.startsWith("//")) u = "https:" + u;
            String low = u.toLowerCase();
            if (low.startsWith("http://") || low.startsWith("https://")) return u;
            return "";
        }

        /** 직접 입력한 주소 — http/https 가 없으면 https:// 를 붙인다 (도메인 꼴일 때만) */
        static String fullUrl(String url) {
            String u = url == null ? "" : url.trim();
            if (u.isEmpty()) return "";
            String low = u.toLowerCase();
            if (low.startsWith("http://") || low.startsWith("https://")) return u;
            if (u.indexOf('.') < 0 || u.indexOf(' ') >= 0) return "";
            return "https://" + u;
        }

        /** 바로가기로 삼을 만한 주소인지 (검색엔진·광고·추적 링크 제외) */
        static boolean plausible(String url) {
            String h = ShortcutFolderStore.Pure.host(url).toLowerCase();
            if (h.isEmpty() || h.indexOf('.') < 0) return false;
            for (String bad : BAD_HOSTS) if (h.equals(bad) || h.endsWith("." + bad)) return false;
            for (String bad : BAD_PARTS) if (h.contains(bad)) return false;
            return true;
        }

        /** 태그 없애기 (<b>강조</b> → 강조, 줄바꿈 태그만 공백으로) */
        static String stripTags(String html) {
            if (html == null) return "";
            String s = html.replaceAll("(?i)<br\\s*/?>|</(p|div|li|h[1-6])>", " ");
            return s.replaceAll("<[^>]*>", "").replaceAll("\\s+", " ").trim();
        }

        /**
         * HTML 글자 되돌리기 (&amp; &#39; &#x27; &nbsp; 등).
         * 이름에만 쓰므로 흔한 것과 숫자 참조(10진·16진)까지.
         */
        static String unescape(String s) {
            if (s == null || s.indexOf('&') < 0) return s == null ? "" : s;
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c != '&') {
                    out.append(c);
                    continue;
                }
                int end = s.indexOf(';', i);
                if (end < 0 || end - i > 10) {
                    out.append(c);
                    continue;
                }
                String body = s.substring(i + 1, end);
                String rep = entity(body);
                if (rep == null) {
                    out.append(c);
                } else {
                    out.append(rep);
                    i = end;
                }
            }
            return out.toString();
        }

        private static String entity(String body) {
            if (body.equals("amp")) return "&";
            if (body.equals("lt")) return "<";
            if (body.equals("gt")) return ">";
            if (body.equals("quot")) return "\"";
            if (body.equals("apos")) return "'";
            if (body.equals("nbsp")) return " ";
            if (body.startsWith("#x") || body.startsWith("#X")) {
                try {
                    return new String(Character.toChars(Integer.parseInt(body.substring(2), 16)));
                } catch (Exception e) {
                    return null;
                }
            }
            if (body.startsWith("#")) {
                try {
                    return new String(Character.toChars(Integer.parseInt(body.substring(1))));
                } catch (Exception e) {
                    return null;
                }
            }
            return null;
        }

        /** 제목 다듬기: 태그·글자 되돌리기·공백 정리, 40자까지 */
        static String tidy(String title) {
            String t = unescape(stripTags(title));
            t = t.replaceAll("\\s+", " ").trim();
            while (t.startsWith("-") || t.startsWith("|") || t.startsWith(":") || t.startsWith("·")) {
                t = t.substring(1).trim();
            }
            if (t.length() > 40) t = t.substring(0, 40).trim();
            return t;
        }

        private static String attr(String attrs, String name) {
            Matcher m = Pattern.compile("\\b" + name + "\\s*=\\s*\"([^\"]*)\"").matcher(attrs == null ? "" : attrs);
            return m.find() ? m.group(1) : "";
        }
    }
}
