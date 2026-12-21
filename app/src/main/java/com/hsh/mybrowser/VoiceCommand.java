package com.hsh.mybrowser;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 하단 🎤 마이크 — 말로 브라우저를 부린다 (1.0.88).
 *
 * <p>말하면 시스템 음성 인식 창이 뜨고, 인식된 문장을 세 갈래로 나눈다.
 * <ol>
 * <li><b>브라우저 명령</b> — "뒤로", "홈", "새로고침", "읽어줘", "번역해", "AI 질문", "자동 스크롤", "더보기".
 *     바로 실행한다 (되돌릴 수 있는 화면 이동뿐).</li>
 * <li><b>사이트 이름</b> — "구글", "네이버 메일", "지메일", "유튜브 열어줘". {@link VoiceShortcutAdd.Pure#SITES}
 *     사전(80여 곳)에서 찾아 <b>"구글로 이동하시겠습니까?"</b> 확인 창을 띄우고 [취소]·[이동]을 고르면 옮긴다.
 *     말한 것만으로 페이지를 옮기지 않는 이유: 인식이 한 글자 틀리면 엉뚱한 곳으로 가기 때문.</li>
 * <li><b>사전에 없음</b> — 다음(Daum) 무료 검색으로 공식 주소를 찾아 "○○로 이동하시겠습니까?",
 *     못 찾으면 "○○를 검색하시겠습니까?"(지금 검색엔진 주소)로 이어진다. AI 토큰 0.</li>
 * </ol>
 *
 * <p>1.0.95 — <b>현재 사이트에서 말로 검색·입력</b> (외부 AI 토큰 없이 자체 규칙만).
 * <ol start="4">
 * <li><b>사이트 지정 검색</b> — "유튜브에 아이유 검색해 줘", "쿠팡에서 생수 찾아줘", "네이버에 동탄 날씨 검색".
 *     구글로 빠지지 않고 그 사이트의 검색 주소({@link SearchUrls.Pure#SITE_URLS} — 주소 표는 그 한 곳)로 바로 간다.</li>
 * <li><b>지금 사이트에서 검색</b> — 사이트 이름 없이 "아이유 검색해 줘". 보고 있는 주소가 검색을 지원하는 사이트면
 *     그 사이트에서 검색하고({@link Pure#currentSiteSearch}), 일반 사이트면 그 페이지의 검색창에 넣고 제출한다
 *     (검색창이 없으면 지금 검색엔진으로).</li>
 * <li><b>글자만 입력</b> — "검색어 홍길동 입력해 줘", "여기에 아이유 입력해 줘", "홍길동 쳐줘".
 *     사이트를 옮기지 않고 지금 페이지의 입력칸에 넣기만 한다({@code assets/js/voice_fill.js}).</li>
 * </ol>
 *
 * <p>부르는 곳: {@code BrowserBars.build()}의 하단 칸 하나(`buildBottomItem`) 와
 * `MainActivity.onActivityResult` 한 줄(`onResult`). 인식 결과 알림은 Feature에 없으므로 그 한 줄이 전부다.
 *
 * <p>※ 기기 음성 인식기가 없으면 "이 폰에서는 음성 인식을 쓸 수 없어요"만 알린다 —
 *   RECORD_AUDIO 권한은 쓰지 않는다(시스템 인식 창이 처리). AndroidManifest의 {@code <queries>} 두 줄이 필요.
 * ※ 화면·이동은 MainActivity·BrowserBars가 맡고, 이 파일은 '말 → 무엇을 할지'와 확인 창만 한다.
 */
final class VoiceCommand implements Feature {

    /** 음성 인식 창 요청 번호 (MainActivity.REQ_FILE = 11, VoiceShortcutAdd.REQ_SPEECH = 12 와 겹치지 않게) */
    static final int REQ_VOICE = 13;

    final MainActivity a;

    private BrowserBars.BarItem barItem;
    /** 요청 순서 — 늦게 온 검색 결과가 다음 요청을 덮지 않게 */
    private int seq;
    private Dialog dialog;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    VoiceCommand(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 하단 칸

    /** 하단 바의 🎤 마이크 칸 (켜짐 표시가 없는 1탭 버튼) */
    View buildBottomItem() {
        // 2.0.30 — 8칸이 되며 '마이크' 글자는 뺐다 (아이콘만, 사용자 지시 "홈이랑 마이크는 한글을 없애 버리고")
        barItem = a.bars.barItem(R.drawable.ic_mic, "마이크", false, v -> start());
        barItem.view.setContentDescription("마이크 — 말로 이동·명령");
        return barItem.view;
    }

    // ------------------------------------------------------------------ 음성 인식

    /** 🎤 를 누르면 (또는 '더보기'에서 부르면) 인식 창을 연다 */
    void start() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "말해 보세요 (예: 구글로 이동, 뒤로, 홈)");
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, a.getPackageName());
        if (!canRecognize() || i.resolveActivity(a.getPackageManager()) == null) {
            a.toast("이 폰에서는 음성 인식을 쓸 수 없어요");
            return;
        }
        try {
            a.startActivityForResult(i, REQ_VOICE);
        } catch (ActivityNotFoundException | SecurityException e) {
            a.toast("음성 인식 창을 열지 못했어요");
        }
    }

    /** 기기에 음성 인식기가 있는지 (없으면 조용히 안내만) */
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

    /** 인식 결과 받기 — 처리했으면 true (MainActivity.onActivityResult의 한 줄) */
    boolean onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_VOICE) return false;
        if (resultCode != Activity.RESULT_OK) return true;   // 그냥 취소 — 조용히
        ArrayList<String> list = data == null
                ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        String said = list != null && !list.isEmpty() && list.get(0) != null ? list.get(0).trim() : "";
        if (said.isEmpty()) {
            a.toast("말을 듣지 못했어요");
            return true;
        }
        handle(said);
        return true;
    }

    // ------------------------------------------------------------------ 말 → 할 일

    /** 말한 문장을 명령·검색·입력·사이트로 나눠 실행 (명령은 바로, 페이지를 옮기는 일은 확인 뒤) */
    void handle(String said) {
        int cmd = Pure.command(said);
        if (cmd != Pure.NONE) {
            run(cmd);
            return;
        }
        // 1.0.95: "유튜브에 아이유 검색해 줘" — 사이트를 정해 말했으면 그 사이트에서 검색
        Pure.Search bySite = Pure.siteSearch(said);
        if (bySite != null) {
            askSiteSearch(bySite);
            return;
        }
        // 1.0.95: "아이유 검색해 줘"·"홍길동 쳐줘" — 지금 사이트에서 검색하거나 지금 페이지에 입력
        Pure.Fill fill = Pure.fill(said);
        if (fill != null) {
            doFill(fill);
            return;
        }
        final String query = Pure.siteQuery(said);
        if (query.isEmpty()) {
            a.toast("무슨 말인지 모르겠어요");
            return;
        }
        final String word = VoiceShortcutAdd.Pure.stripParticle(query);
        VoiceShortcutAdd.Pure.Site hit = VoiceShortcutAdd.Pure.lookup(query);
        if (hit != null) {
            ask(hit.name, hit.url, word, null, 0);   // 사전에서 찾음 — '다른 사이트'를 누르면 그때 웹에서 후보를 찾는다
            return;
        }
        final int my = ++seq;
        a.toast("'" + word + "'을(를) 찾아볼게요");
        io.execute(() -> {
            List<VoiceShortcutAdd.Pure.Site> found = a.voice.findAllOnWeb(word);   // 2.0.47 — 후보 최대 5개
            a.runOnUiThread(() -> {
                if (my != seq) return;   // 그사이 새로 말했으면 이 결과는 버림
                if (!found.isEmpty()) ask(found.get(0).name, found.get(0).url, word, found, 0);
                else askSearch(word);
            });
        });
    }

    /** 브라우저 명령 실행 (되돌릴 수 있는 화면 일만 — 이동·모드 켜고 끄기) */
    void run(int cmd) {
        switch (cmd) {
            case Pure.BACK:
                if (a.web.canGoBack()) {
                    a.web.goBack();
                } else {
                    a.toast("뒤로 갈 페이지가 없어요");
                }
                break;
            case Pure.FORWARD:
                if (a.web.canGoForward()) {
                    a.web.goForward();
                } else {
                    a.toast("앞으로 갈 페이지가 없어요");
                }
                break;
            case Pure.HOME:
                a.bars.goHome();
                break;
            case Pure.RELOAD:
                a.web.reload();
                break;
            case Pure.READ:
                a.reader.showReadMenu();
                break;
            case Pure.TRANSLATE:
                a.translator.toggle();
                break;
            case Pure.ASK:
                a.aiAsk.setOn(!a.aiAsk.on);
                break;
            case Pure.SCROLL:
                a.autoScroll.toggle();
                break;
            case Pure.MORE:
                a.menu.showMenu(a.moreBtn);
                break;
            case Pure.TABS:
                a.tabs.show();
                break;
            default:
                break;
        }
    }

    /**
     * 찾은 사이트로 갈지 묻기 — "구글로 이동하시겠습니까?" [취소] [이동] + [☆ 바로가기 추가 후 이동]
     * + 2.0.47 [검색] [다른 사이트] (사용자 요청 — "gtp"가 경기테크노파크로 나왔을 때 바로 고를 수 있게).
     * - 검색: 말한 낱말(word)을 지금 검색엔진(구글·네이버…)으로 검색
     * - 다른 사이트: 웹 후보(cands)의 다음 사이트. 사전에서 찾은 사이트(cands == null)면 그때 다음 검색으로 후보를 찾는다.
     */
    private void ask(final String name, final String url, final String word,
                     final List<VoiceShortcutAdd.Pure.Site> cands, final int idx) {
        dismiss();
        boolean saved = a.shortcuts.store.isSaved(url);
        final String q = word == null || word.isEmpty() ? name : word;
        dialog = SheetUi.confirmSite(a, name, url, Pure.siteQuestion(name), "이동",
                () -> a.bars.go(url),
                saved ? null : "☆ 바로가기 추가 후 이동",
                saved ? null : () -> {
                    if (a.shortcuts.store.add(ShortcutFolderStore.Pure.title(name, url), url, "")) {
                        a.shortcuts.refreshStar();
                        a.toast("'" + name + "' 바로가기에 추가했어요");
                    }
                    a.bars.go(url);
                },
                "검색", () -> a.bars.go(a.bars.searchUrl(q)),
                "다른 사이트", () -> otherSite(url, q, cands, idx));
        dialog.show();
    }

    /** [다른 사이트] — 다음 후보를 다시 묻는다. 후보가 없으면 검색 확인으로 (2.0.47) */
    private void otherSite(final String url, final String word,
                           final List<VoiceShortcutAdd.Pure.Site> cands, final int idx) {
        if (cands != null) {
            int next = Pure.nextOther(cands, idx, url);
            if (next >= 0) {
                VoiceShortcutAdd.Pure.Site s = cands.get(next);
                ask(s.name, s.url, word, cands, next);
            } else {
                a.toast("다른 사이트를 더 찾지 못했어요");
                askSearch(word);
            }
            return;
        }
        final int my = ++seq;
        a.toast("'" + word + "' 다른 사이트를 찾아볼게요");
        io.execute(() -> {
            List<VoiceShortcutAdd.Pure.Site> found = Pure.withoutHost(a.voice.findAllOnWeb(word), url);
            a.runOnUiThread(() -> {
                if (my != seq) return;
                if (!found.isEmpty()) {
                    ask(found.get(0).name, found.get(0).url, word, found, 0);
                } else {
                    a.toast("다른 사이트를 찾지 못했어요");
                    askSearch(word);
                }
            });
        });
    }

    /** 사이트 지정 검색 — "유튜브에서 '아이유' 검색할까요?" [취소] [검색] (1.0.95) */
    private void askSiteSearch(final Pure.Search s) {
        dismiss();
        dialog = SheetUi.confirmSite(a, s.site, s.url, Pure.siteSearchAsk(s.site, s.query), "검색",
                () -> a.bars.go(s.url));
        dialog.show();
    }

    /** "아이유 검색해 줘"·"홍길동 입력해 줘" — 지금 사이트면 그 사이트 검색, 아니면 지금 페이지 입력칸 (1.0.95) */
    private void doFill(Pure.Fill f) {
        boolean home = a.currentUrl == null || a.currentUrl.isEmpty() || MainActivity.isHome(a.currentUrl);
        if (home) {
            if (f.submit) askSearch(f.query);   // 홈에는 검색창이 없다 — 지금 검색엔진으로 검색 확인
            else a.toast("지금은 입력할 화면이 없어요. 사이트를 연 뒤에 다시 말해 주세요");
            return;
        }
        if (f.submit) {
            Pure.Search here = Pure.currentSiteSearch(a.currentUrl, f.query);
            if (here != null) {
                askSiteSearch(here);   // 지금 보고 있는 사이트에서 바로 검색 (구글로 빠지지 않음)
                return;
            }
        }
        askFill(f);
    }

    /** 현재 페이지 입력칸에 넣기 — "현재 화면에 '아이유' 입력할까요?" [취소] [입력] (1.0.95) */
    private void askFill(final Pure.Fill f) {
        dismiss();
        String ask = f.submit ? Pure.fillSearchAsk(f.query) : Pure.fillAsk(f.query);
        dialog = SheetUi.confirmSite(a, "현재 화면", a.currentUrl, ask, f.submit ? "검색" : "입력",
                () -> fillPage(f));
        dialog.show();
    }

    /** 페이지의 입력칸에 글자를 넣는다 — 칸을 못 찾으면 검색은 지금 검색엔진으로 넘어간다 (1.0.95) */
    private void fillPage(final Pure.Fill f) {
        a.web.evaluateJavascript(Js.VOICE_FILL + "__mybFill(" + Pure.jsQuote(f.query) + ","
                + (f.submit ? "true" : "false") + ")", v -> {
            if (v != null && v.contains("ok")) {
                a.toast(f.submit ? "'" + f.query + "' 검색할게요" : "'" + f.query + "' 입력했어요");
                return;
            }
            if (f.submit) {
                a.toast("화면에 검색창이 없어 검색으로 넘어갈게요");
                a.bars.go(a.bars.searchUrl(f.query));
            } else {
                a.toast("화면에서 입력칸을 찾지 못했어요");
            }
        });
    }

    /** 사이트를 못 찾았을 때 — "경기도청을 검색하시겠습니까?" [취소] [검색] */
    private void askSearch(final String query) {
        dismiss();
        dialog = SheetUi.confirmSite(a, query, "", Pure.searchQuestion(query), "검색",
                () -> a.bars.go(a.bars.searchUrl(query)));
        dialog.show();
    }

    private void dismiss() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    @Override
    public boolean onBack() {
        if (dialog == null || !dialog.isShowing()) return false;
        dismiss();
        return true;
    }

    @Override
    public void onDestroy() {
        seq++;
        io.shutdownNow();
        dismiss();
    }

    // ================================================================== 순수 로직

    /** 안드로이드 없이 도는 부분 (tests/VoiceCommandCheck.java가 JDK로 확인 — 여기엔 안드로이드 import 금지) */
    static final class Pure {
        private Pure() {
        }

        static final int NONE = 0, BACK = 1, FORWARD = 2, HOME = 3, RELOAD = 4, READ = 5,
                TRANSLATE = 6, ASK = 7, SCROLL = 8, MORE = 9, TABS = 10;

        /** 브라우저 명령 낱말 (번호 순서 = 위 상수 − 1). 공백·문장부호는 떼고 비교한다 */
        private static final String[][] WORDS = {
                {"뒤로", "뒤로가기", "뒤로가", "이전", "이전페이지", "이전화면", "back", "goback"},
                {"앞으로", "앞으로가기", "앞으로가", "다음페이지", "다음화면", "forward"},
                {"홈", "홈으로", "홈화면", "처음", "처음으로", "home", "gohome"},
                {"새로고침", "다시불러오기", "다시읽기", "리로드", "reload", "refresh"},
                {"읽어", "읽어줘", "읽어주기", "읽기", "낭독", "읽어라", "페이지읽어", "read"},
                {"번역", "번역해", "번역하기", "번역모드", "translate"},
                {"ai", "ai질문", "에이아이", "에이아이질문", "인공지능", "인공지능질문"},
                {"자동스크롤", "스크롤", "오토스크롤", "autoscroll"},
                {"더보기", "메뉴", "메뉴열어", "설정메뉴"},
                {"창목록", "창목록열어", "창목록보여", "열린창", "탭목록", "탭열어", "탭", "창", "tabs"},
        };

        /** 명령 끝에 붙는 공손한 꼬리 (긴 것부터 뗀다) */
        private static final String[] POLITE = {
                "해주세요", "해주세여", "해줘요", "해주라", "주세요", "줘요", "주라",
                "가줘", "해줘", "해", "줘", "요", "please", "좀",
        };

        /** 사이트 이름 뒤에 붙는 '이동' 꼬리 (긴 것부터 뗀다 — 뗀 뒤 두 글자 이상 남을 때만) */
        private static final String[] MOVE_TAILS = {
                "으로 이동해주세요", "로 이동해주세요", "으로 이동해줘", "로 이동해줘",
                "으로 이동", "로 이동", "이동해주세요", "이동해줘", "이동",
                "으로 가줘", "로 가줘", "으로 가", "로 가", "으로가", "로가",
                "으로", "로", "페이지로", "사이트로", "접속해줘", "접속", "가기",
        };

        /** 비교용 형태: 소문자로 만들고 글자·숫자만 남긴다 ("뒤로 가줘" → "뒤로가줘") */
        static String norm(String s) {
            if (s == null) return "";
            String t = s.toLowerCase();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                if (Character.isLetterOrDigit(c)) b.append(c);
            }
            return b.toString();
        }

        /**
         * 2.0.79 — Rust 매칭 엔진에 넘길 표. 위 배열들이 원본이고, 엔진(`VoiceData::parse`)이
         * 이 줄들을 그대로 읽어 같은 순서로 판단한다 (규칙을 두 곳에 적지 않게).
         */
        static String engineRules() {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < WORDS.length; i++) {
                b.append("WORD\t").append(i).append('\t').append(Engine.list(WORDS[i])).append('\n');
            }
            b.append("POLITE\t").append(Engine.list(POLITE)).append('\n');
            b.append("MTAIL\t").append(Engine.list(MOVE_TAILS)).append('\n');
            b.append("SPEECH\t").append(Engine.list(SPEECH_TAILS)).append('\n');
            b.append("PEND\t").append(Engine.list(POLITE_ENDINGS)).append('\n');
            b.append("SVERB\t").append(Engine.list(SEARCH_VERBS)).append('\n');
            b.append("IVERB\t").append(Engine.list(INPUT_VERBS)).append('\n');
            b.append("QHEAD\t").append(Engine.list(QUERY_HEADS)).append('\n');
            b.append("SHEAD\t").append(Engine.list(SENTENCE_HEADS)).append('\n');
            b.append("QTAIL\t").append(Engine.list(QUERY_TAILS)).append('\n');
            b.append("PART\t").append(Engine.list(SITE_PARTICLES)).append('\n');
            return b.toString();
        }

        /** 말한 문장이 브라우저 명령이면 번호, 아니면 NONE */
        static int command(String said) {
            // 2.0.79 — Rust 매칭 엔진이 있으면 그 결과 (같은 낱말 표·떼기 순서)
            int byEngine = Engine.command(said);
            if (byEngine >= 0) return byEngine;
            String n = norm(said);
            if (n.isEmpty()) return NONE;
            for (int guard = 0; guard < 4; guard++) {
                String cut = null;
                for (String w : POLITE) {
                    if (n.endsWith(w) && n.length() - w.length() >= 1
                            && (cut == null || w.length() > cut.length())) cut = w;
                }
                if (cut == null) break;
                n = n.substring(0, n.length() - cut.length());
            }
            for (int i = 0; i < WORDS.length; i++) {
                for (String w : WORDS[i]) if (n.equals(w)) return i + 1;
            }
            return NONE;
        }

        /**
         * 사이트 이름만 남긴다 — 군더더기(추가해 줘·열어줘·사이트 …)를 떼고(VoiceShortcutAdd.Pure.clean),
         * '~로 이동'·'~으로 가줘' 같은 꼬리를 뗀다. "구글로 이동" → "구글", "유튜브 열어줘" → "유튜브".
         */
        static String siteQuery(String said) {
            // 2.0.79 — Rust 매칭 엔진이 있으면 그 결과
            String byEngine = Engine.siteQuery(said);
            if (byEngine != null) return byEngine;
            String s = VoiceShortcutAdd.Pure.clean(said);
            for (String w : MOVE_TAILS) if (s.equals(w)) return "";   // '이동'·'로 가'만 말햬으면 사이트가 아님
            for (int guard = 0; guard < 8; guard++) {
                String cut = null;
                for (String w : MOVE_TAILS) {
                    if (!s.endsWith(w)) continue;
                    if (s.length() - w.length() < 2) continue;   // 이름을 다 먹지 않게
                    if (cut == null || w.length() > cut.length()) cut = w;
                }
                if (cut == null) break;
                s = s.substring(0, s.length() - cut.length()).trim();
            }
            return s;
        }

        // ---------------------------------------------------------------- 사이트 지정 검색·입력 (1.0.95)

        /** 지금 보고 있는 주소 → 사이트 이름 (검색을 지원하는 곳만 · 호스트 끝부분 일치 · 좁은 곳을 먼저) */
        static final String[][] SITE_HOSTS = {
                {"music.youtube.com", "유튜브 뮤직"},
                {"youtube.com", "유튜브"},
                {"map.naver.com", "네이버 지도"},
                {"namu.wiki", "나무위키"},
                {"coupang.com", "쿠팡"},
                {"naver.com", "네이버"},
                {"map.kakao.com", "카카오맵"},
                {"daum.net", "다음"},
                {"google.co.kr", "구글"},
                {"google.com", "구글"},
                {"instagram.com", "인스타그램"},
        };

        /** 사이트 이름 뒤에 붙는 조사 (긴 것부터) */
        private static final String[] SITE_PARTICLES = {
                "에서", "으로", "에게", "한테", "쪽에", "에는", "에다", "에", "로",
        };

        /** 말끝의 공손한 꼬리 — 동사는 남기고 이것만 뗀다 (긴 것부터) */
        private static final String[] SPEECH_TAILS = {
                "해 줄 수 있나요", "해 줄 수 있어요", "해 줄 수 있어", "해 줄 수 있니",
                "해 주시겠어요", "해 주실래요", "좀 해 주세요", "해 주세요", "해 주세여",
                "해 주지", "해 줄래요", "해 줄래", "해 줘요", "좀 해 줘", "해 줘",
                "부탁드립니다", "부탁드려요", "부탁해요", "부탁해", "하고 싶어",
                "해 봐", "주세요", "주세여", "줄래요", "줄래", "줘요", "해줘", "해", "줘", "봐", "하자", "하세요", "좀",
        };

        /**
         * 검색·입력 동사 뒤에 붙는 공손·청유·의문 꼬리 — **실제로 쓰는 완전한 형태만** 적는다.
         *
         * <p>예전에는 `isPoliteEnding`이 "24자 이내 + 허용 글자 집합"만 보았기 때문에, `"서울시 검색어"`의 `어`처럼
         * 명사 끝 한 글자도 어미로 인정됐다(검색어·검색창·검색을 …). 그래서 일반 명사 속 `"검색"`을 명령 동사로
         * 잘못 집고 검색어를 `"서울시"`로 잘랐다. 지금은 아래 목록에 있는 형태만 어미로 본다 —
         * 목록에 없는 새 말투는 **여기에 한 줄 추가**한다(글자 집합을 다시 넓히지 말 것).
         * 뒤에 `-요`만 더 붙은 형태("줄래요"·"할까요")와 앞의 `좀`은 목록의 기본형으로 본다(`isPoliteEnding`).
         */
        private static final String[] POLITE_ENDINGS = {
                "줘", "줘라", "주라", "주세", "주시겠어", "주시겠습니까", "주시겠습", "주실래",
                "주실수있나", "주실수있어", "주실수있을까",
                "줄래", "줄까", "줄수있어", "줄수있나", "줄수있니", "줄수있겠니", "줄수있을까",
                "봐", "볼래", "볼까", "볼수있어",
                "부탁해", "부탁드려", "부탁드립니다", "부탁드릴게",
                "하세", "하십시오", "하시겠어", "하시겠습니까", "하시겠습", "하실래",
                "하실수있나", "하실수있어", "하지", "하죠", "하자", "할래", "할까", "할수있어",
                "해", "해주세", "해주시겠어", "해주시겠습니까", "해주시겠습", "해주실래",
                "해줄래", "해줄수있어", "해줄수있니", "해줄수있겠니", "해볼래", "해볼까",
                "요", "좀",
        };

        /** 검색 동사 — 문장 끝에 붙어 있으면 그 앞이 검색어 (긴 것부터) */
        private static final String[] SEARCH_VERBS = {
                "검색해서", "검색하기", "검색해", "검색", "찾아보기", "찾아봐", "찾아줘", "찾기", "찾아", "찾",
                "서치해", "서치", "써치", "틀어줘", "틀어", "재생해", "재생",
        };

        /** 입력 동사 — 페이지를 옮기지 않고 지금 칸에 글자만 넣는다 (긴 것부터) */
        private static final String[] INPUT_VERBS = {
                "입력해", "입력", "쳐줘", "쳐", "타이핑해", "타이핑", "넣어줘", "넣어", "적어줘", "적어", "써줘", "써",
        };

        /** 검색어 앞에 붙는 말 ('여기'·'검색어'·'이동해서' 따위) — 검색어가 아니다 */
        private static final String[] QUERY_HEADS = {
                "여기에서", "여기에", "여기다", "여기",
                "이 화면에서", "이 화면에", "이 페이지에서", "이 페이지에",
                "현재 화면에서", "현재 화면에", "현재 페이지에서", "현재 페이지에",
                "지금 화면에서", "지금 화면에", "이 사이트에서", "이 사이트에",
                "검색창에서", "검색창에", "입력창에서", "입력창에",
                "이 칸에서", "이 칸에", "검색어로", "검색어",
                "이동해서", "이동해", "들어가서", "들어가", "접속해서", "열어서", "열고", "가서", "가지고",
        };

        /** 문장 맨 앞에 습관적으로 붙는 말 — 사이트 이름 앞이면 떼고 해석한다 */
        private static final String[] SENTENCE_HEADS = {
                "저기", "지금", "잠깐", "내가", "혹시", "좀", "그", "음", "어",
        };

        /** 검색어 뒤에 붙는 자연어 인용·조사 꼬리 ("아일릿이란 말을" → "아일릿") */
        private static final String[] QUERY_TAILS = {
                "이라는 검색어", "이란 검색어", "이라는 단어", "이란 단어",
                "이라는 글자", "이란 글자", "이라는 말", "이란 말",
                "라는 단어", "란 단어", "라는 말", "란 말",
                "이라고요", "이라고", "이라는", "이란", "라고", "을", "를",
        };

        /** 사이트 지정 검색 — 정한 사이트 이름·검색어·검색 주소 */
        static final class Search {
            final String site, query, url;

            Search(String site, String query, String url) {
                this.site = site == null ? "" : site;
                this.query = query == null ? "" : query;
                this.url = url == null ? "" : url;
            }
        }

        /** 지금 페이지에 넣을 글자 (submit = 넣고 검색까지) */
        static final class Fill {
            final String query;
            final boolean submit;

            Fill(String query, boolean submit) {
                this.query = query == null ? "" : query;
                this.submit = submit;
            }
        }

        /** 문장 앞의 사이트 이름 + 조사 */
        private static final class Head {
            final String name;
            final String rest;

            Head(String name, String rest) {
                this.name = name;
                this.rest = rest == null ? "" : rest;
            }
        }

        /**
         * "유튜브에 아이유 검색해 줘" → 유튜브에서 '아이유'를 검색. 사이트를 정해 말한 검색이 아니면 null.
         * 사이트 이름은 {@link VoiceShortcutAdd.Pure#SITES} 사전(이름·별칭 80여 곳)에서 찾고,
         * 그 중 검색 주소를 아는 곳({@link SearchUrls.Pure#SITE_URLS})만 받는다 — 모르면 원래 가던 길로 흘려보낸다.
         */
        static Search siteSearch(String said) {
            // 2.0.79 — Rust 매칭 엔진이 있으면 사이트 이름·검색어만 받고, 주소는 여기서 만든다
            //   (검색 주소 표는 SearchUrls.Pure 한 곳 그대로 — 엔진에 주소 표를 또 두지 않는다)
            String[] byEngine = Engine.siteSearch(said);
            if (byEngine != null) {
                if (byEngine.length < 2) return null;
                String url = SearchUrls.Pure.siteSearch(byEngine[0], byEngine[1]);
                return url.isEmpty() ? null : new Search(byEngine[0], byEngine[1], url);
            }
            String t = stripHeads(trimTail(tidy(said)), SENTENCE_HEADS);
            if (t.isEmpty()) return null;
            Head h = headSite(t);
            if (h == null) return null;
            String q = before(h.rest, SEARCH_VERBS);
            // 1.0.130: 뒤쪽 검색어가 사이트 이름이어도(사이트 이름+조사를 앞에서 이미 떼어냈다) 그대로 검색어로 쓴다.
            // 예전에는 `isOnlySite(q)`로 막아 "유튜브에서 넷플릭스 검색해 줘"가 사이트 지정 검색이 아니게 되고,
            // 지금 사이트(유튜브)에서 '유튜브에서 넷플릭스'를 검색하는 확인 창이 떴다(사용자 제보).
            if (q == null || q.isEmpty()) return null;
            String url = SearchUrls.Pure.siteSearch(h.name, q);
            return url.isEmpty() ? null : new Search(h.name, q, url);
        }

        /**
         * "아이유 검색해 줘"·"홍길동 쳐줘" → 지금 페이지에서 할 일. 검색·입력이 아니면 null.
         * (사이트를 정해 말한 검색은 {@link #siteSearch}가 먼저 가져간다.)
         */
        static Fill fill(String said) {
            // 2.0.79 — Rust 매칭 엔진이 있으면 그 결과
            String[] byEngine = Engine.fill(said);
            if (byEngine != null) {
                return byEngine.length < 2 ? null : new Fill(byEngine[0], "1".equals(byEngine[1]));
            }
            String t = trimTail(tidy(said));
            if (t.isEmpty()) return null;
            String q = before(t, INPUT_VERBS);
            if (q != null) return q.isEmpty() || isOnlySite(q) ? null : new Fill(q, false);
            q = before(t, SEARCH_VERBS);
            if (q == null || q.isEmpty() || isOnlySite(q)) return null;
            return new Fill(q, true);
        }

        /** 지금 보고 있는 사이트에서 이 검색어로 검색 — 지원 사이트가 아니면 null */
        static Search currentSiteSearch(String url, String query) {
            String site = siteForUrl(url);
            if (site.isEmpty()) return null;
            String u = SearchUrls.Pure.siteSearch(site, query);
            return u.isEmpty() ? null : new Search(site, query, u);
        }

        /** 주소의 호스트 → 사이트 이름 (검색을 지원하는 곳만). 모르면 "" */
        static String siteForUrl(String url) {
            String host = hostOf(url);
            if (host.isEmpty()) return "";
            for (String[] h : SITE_HOSTS) {
                if (host.equals(h[0]) || host.endsWith("." + h[0])) return h[1];
            }
            return "";
        }

        /** 주소의 호스트만 소문자로 ("https://m.youtube.com/results?…" → "m.youtube.com") */
        static String hostOf(String url) {
            if (url == null) return "";
            String s = url.trim().toLowerCase();
            int at = s.indexOf("://");
            if (at < 0) return "";
            s = s.substring(at + 3);
            int end = s.length();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '/' || c == '?' || c == '#' || c == ':') {
                    end = i;
                    break;
                }
            }
            s = s.substring(0, end);
            return s.startsWith("www.") ? s.substring(4) : s;
        }

        // 검색 주소 만들기(사이트 표·인코딩)는 SearchUrls.Pure 한 곳 (1.0.97)

        /** "유튜브에서 '아이유' 검색할까요?" */
        static String siteSearchAsk(String site, String query) {
            return site + "에서 '" + query + "' 검색할까요?";
        }

        /** "현재 화면에 '아이유' 입력할까요?" */
        static String fillAsk(String query) {
            return "현재 화면에 '" + query + "' 입력할까요?";
        }

        /** "현재 화면에서 '아이유' 검색할까요?" */
        static String fillSearchAsk(String query) {
            return "현재 화면에서 '" + query + "' 검색할까요?";
        }

        /** JS 문자열 하나로 감싸기 (따옴표·역슬래시·줄바꿈·태그 꺾쇠·U+2028/9) */
        static String jsQuote(String s) {
            String t = s == null ? "" : s;
            StringBuilder b = new StringBuilder("'");
            for (int i = 0; i < t.length(); i++) {
                char c = t.charAt(i);
                switch (c) {
                    case '\\': b.append("\\\\"); break;
                    case '\'': b.append("\\'"); break;
                    case '"': b.append("\\\""); break;
                    case '\n': b.append("\\n"); break;
                    case '\r': b.append("\\r"); break;
                    case '\t': b.append("\\t"); break;
                    case '<': b.append("\\u003c"); break;
                    case '>': b.append("\\u003e"); break;
                    case '\u2028': b.append("\\u2028"); break;
                    case '\u2029': b.append("\\u2029"); break;
                    default: b.append(c);
                }
            }
            return b.append('\'').toString();
        }

        // ---------------------------------------------------------------- 말 다듬기 (1.0.95)

        /** 문장부호를 공백으로 바꾸고 공백을 하나로 ("유튜브에 '아이유' 검색해 줘?" → "유튜브에 아이유 검색해 줘") */
        private static String tidy(String said) {
            if (said == null) return "";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < said.length(); i++) {
                char c = said.charAt(i);
                b.append(Character.isLetterOrDigit(c) || Character.isWhitespace(c) || c == '.' ? c : ' ');
            }
            String s = b.toString().replaceAll("\\s+", " ").trim();
            while (s.endsWith(".")) s = s.substring(0, s.length() - 1).trim();
            return s;
        }

        /** 말끝의 공손한 꼬리("해 줘"·"줘"·"봐")를 뗀다 — 동사는 남긴다 */
        private static String trimTail(String s) {
            String t = s.trim();
            for (int guard = 0; guard < 4; guard++) {
                String cut = null;
                for (String w : SPEECH_TAILS) {
                    if (!t.endsWith(w)) continue;
                    if (t.length() - w.length() < 2) continue;   // 검색어를 다 먹지 않게
                    if (cut == null || w.length() > cut.length()) cut = w;
                }
                if (cut == null) break;
                t = t.substring(0, t.length() - cut.length()).trim();
            }
            return t;
        }

        /** 끝에 붙은 동사(목록 중 가장 긴 것) 앞까지의 검색어 — 동사 뒤에 긴 한국어 공손 어미가 붙어도 인식 */
        private static String before(String t, String[] verbs) {
            int at = -1, len = 0;
            for (String v : verbs) {
                if (!t.endsWith(v)) continue;
                int i = t.length() - v.length();
                if (i < 1) continue;            // 동사만 말했으면 검색어가 없다
                if (v.length() > len) {
                    at = i;
                    len = v.length();
                }
            }
            if (at >= 0) return cleanQuery(t.substring(0, at));
            // 일반 한국어 공손·청유 어미 폴백 ("검색해 줄 수 있겠니", "검색해 주시겠습니까", "검색해 볼래" 등)
            for (String v : verbs) {
                if (v.length() < 2) continue;
                int idx = t.lastIndexOf(v);
                if (idx < 1) continue;
                String tail = t.substring(idx + v.length()).trim();
                if (!tail.isEmpty() && isPoliteEnding(tail) && (idx > at || (idx == at && v.length() > len))) {
                    at = idx;
                    len = v.length();
                }
            }
            if (at < 0) return null;
            return cleanQuery(t.substring(0, at));
        }

        /**
         * 동사 뒤에 붙는 한국어 공손·청유·의문 어미인지 — {@link #POLITE_ENDINGS} 목록에 있는 형태만.
         * 공백·문장부호는 떼고 보고, 앞의 `좀`과 뒤의 `-요`는 기본형으로 되돌려 본다.
         * "어"(검색어)·"창"(검색창)·"을"(검색을) 같은 명사 끝은 어미가 아니다.
         */
        private static boolean isPoliteEnding(String tail) {
            String t = norm(tail);
            if (t.isEmpty() || t.length() > 24) return false;
            if (t.startsWith("좀") && t.length() > 1) t = t.substring(1);
            String base = t.endsWith("요") && t.length() > 1 ? t.substring(0, t.length() - 1) : t;
            for (String e : POLITE_ENDINGS) {
                if (t.equals(e) || base.equals(e)) return true;
            }
            return false;
        }

        /** 공백으로 구분된 앞쪽 군더더기 목록을 반복 제거한다 */
        private static String stripHeads(String s, String[] heads) {
            String t = s;
            for (int guard = 0; guard < 4; guard++) {
                String cut = null;
                for (String h : heads) {
                    if (!t.startsWith(h)) continue;
                    if (t.length() - h.length() < 2) continue;
                    char next = t.charAt(h.length());
                    if (!Character.isWhitespace(next)) continue;   // '여기저기' 같은 검색어를 망치지 않게
                    if (cut == null || h.length() > cut.length()) cut = h;
                }
                if (cut == null) break;
                t = t.substring(cut.length()).trim();
            }
            return t;
        }

        /** 검색어 다듬기 — '여기에'·'검색어'·'이동해서' 떼기, 앞뒤 따옴표·인용 꼬리('이란 말'·'이라고'·'을/를') 떼기 */
        static String cleanQuery(String s) {
            String t = stripHeads(tidy(s), QUERY_HEADS);
            while (t.length() > 1 && (t.charAt(0) == '\'' || t.charAt(0) == '"')) t = t.substring(1).trim();
            while (t.length() > 1 && (t.endsWith("'") || t.endsWith("\""))) t = t.substring(0, t.length() - 1).trim();
            for (int guard = 0; guard < 3; guard++) {
                String cut = null;
                for (String p : QUERY_TAILS) {
                    if (t.length() - p.length() < 2 || !t.endsWith(p)) continue;
                    if (cut == null || p.length() > cut.length()) cut = p;
                }
                if (cut == null) break;
                t = t.substring(0, t.length() - cut.length()).trim();
            }
            return t;
        }

        /** 문장 앞의 사이트 이름 + 조사 — 없으면 null (조사를 붙여 말해야 사이트로 본다) */
        private static Head headSite(String t) {
            Head best = null;
            int bestLen = 0;
            for (String[] site : VoiceShortcutAdd.Pure.SITES) {
                int[] ends = keyEnds(t, site);            // 이 사이트의 이름·별칭이 t 앞에서 끝나는 위치들
                for (int end : ends) {
                    if (end <= 0 || end >= t.length()) continue;
                    String rest = t.substring(end).trim();
                    // (1) "유튜브에서 아이유 검색" — 이름 + 조사
                    // 1.0.130: 검색어가 다른 사이트 이름(예: 넷플릭스)이어도 여기서는 막지 않는다 — 앞에서 이름+조사를
                    // 떼어낸 뒤라 `q`는 사용자가 검색하려는 말이다. 막는 것은 검색어가 빈 경우뿐이다.
                    String q = before(rest, SEARCH_VERBS);
                    if (q != null && !q.isEmpty() && end > bestLen) {
                        best = new Head(site[0], rest);
                        bestLen = end;
                    }
                }
            }
            return best;
        }

        /**
         * 이 사이트의 이름·별칭이 t 앞에서 (띄어쓰기를 무시하고) 끝나는 위치들.
         * 조사 후보까지 매칭한 곳만 돌려준다 ("유튜브에서" → 3).
         */
        private static int[] keyEnds(String t, String[] site) {
            java.util.List<Integer> out = new ArrayList<>();
            for (int k = 0; k < site.length; k++) {
                if (k == 1) continue;            // 주소 칸
                String key = site[k];
                if (key == null || key.isEmpty()) continue;
                int end = matchHead(t, key);
                if (end < 0) continue;
                for (String p : SITE_PARTICLES) {
                    int pe = matchHead(t.substring(end), p);
                    if (pe < 0) continue;
                    out.add(end + pe);
                    break;                   // 긴 조사부터라 하나만
                }
            }
            return toArray(out);
        }

        private static int[] toArray(java.util.List<Integer> list) {
            int[] a = new int[list.size()];
            for (int i = 0; i < a.length; i++) a[i] = list.get(i);
            return a;
        }

        /** t가 key로 시작하는가 (띄어쓰기 무시) — 맞으면 key가 끝나는 t에서의 위치, 아니면 -1 */
        private static int matchHead(String t, String key) {
            int i = 0;
            for (int k = 0; k < key.length(); k++) {
                char c = key.charAt(k);
                if (Character.isWhitespace(c)) continue;
                while (i < t.length() && Character.isWhitespace(t.charAt(i))) i++;
                if (i >= t.length()) return -1;
                if (Character.toLowerCase(t.charAt(i)) != Character.toLowerCase(c)) return -1;
                i++;
            }
            return i;
        }

        /** 검색어가 사이트 이름뿐인지 ("네이버에서 검색해 줘" → 검색어 없음) */
        static boolean isOnlySite(String q) {
            String t = q == null ? "" : q.trim();
            for (String p : SITE_PARTICLES) {
                if (t.length() - p.length() >= 2 && t.endsWith(p)) {
                    t = t.substring(0, t.length() - p.length()).trim();
                    break;
                }
            }
            String n = norm(t);
            if (n.isEmpty()) return true;
            for (String[] site : VoiceShortcutAdd.Pure.SITES) {
                for (int i = 0; i < site.length; i++) {
                    if (i == 1) continue;
                    if (norm(site[i]).equals(n)) return true;
                }
            }
            return false;
        }

        /**
         * 한글 받침에 맞는 조사 — '로' / '으로' (구글**로**, 다음**으로**; ㄹ 받침은 '로').
         * 한글이 아니면 '로'.
         */
        static String ro(String name) {
            if (name == null || name.isEmpty()) return "로";
            char c = name.charAt(name.length() - 1);
            if (c < 0xAC00 || c > 0xD7A3) return "로";
            int jong = (c - 0xAC00) % 28;
            return jong == 0 || jong == 8 ? "로" : "으로";
        }

        /** '를' / '을' (받침이 있으면 '을') */
        static String eul(String word) {
            if (word == null || word.isEmpty()) return "를";
            char c = word.charAt(word.length() - 1);
            if (c < 0xAC00 || c > 0xD7A3) return "를";
            return (c - 0xAC00) % 28 == 0 ? "를" : "을";
        }

        /** "구글로 이동하시겠습니까?" */
        // ------------------------------------------------------------ [다른 사이트] 후보 고르기 (2.0.47)

        /** 주소의 사이트 이름(소문자, www.·m. 뗌) — 같은 사이트를 다시 권하지 않으려고 비교 */
        static String hostKey(String url) {
            if (url == null) return "";
            String u = url.trim().toLowerCase(java.util.Locale.ROOT);
            int s = u.indexOf("://");
            if (s >= 0) u = u.substring(s + 3);
            int cut = u.length();
            for (char c : new char[]{'/', '?', '#', ':'}) {
                int i = u.indexOf(c);
                if (i >= 0 && i < cut) cut = i;
            }
            u = u.substring(0, cut);
            for (String p : new String[]{"www.", "m.", "mobile."}) if (u.startsWith(p)) u = u.substring(p.length());
            return u;
        }

        /** idx 다음 후보 중 지금 사이트(currentUrl)와 다른 첫 후보의 번호, 없으면 -1 */
        static int nextOther(List<VoiceShortcutAdd.Pure.Site> cands, int idx, String currentUrl) {
            if (cands == null) return -1;
            String cur = hostKey(currentUrl);
            for (int i = Math.max(0, idx + 1); i < cands.size(); i++) {
                VoiceShortcutAdd.Pure.Site s = cands.get(i);
                if (s != null && !hostKey(s.url).equals(cur)) return i;
            }
            return -1;
        }

        /** 후보에서 지금 사이트와 같은 곳을 뺀 목록 (null이면 빈 목록) */
        static List<VoiceShortcutAdd.Pure.Site> withoutHost(List<VoiceShortcutAdd.Pure.Site> cands, String url) {
            List<VoiceShortcutAdd.Pure.Site> out = new ArrayList<>();
            if (cands == null) return out;
            String cur = hostKey(url);
            for (VoiceShortcutAdd.Pure.Site s : cands) {
                if (s != null && !hostKey(s.url).equals(cur)) out.add(s);
            }
            return out;
        }

        static String siteQuestion(String name) {
            return name + ro(name) + " 이동하시겠습니까?";
        }

        /** "경기도청을 검색하시겠습니까?" */
        static String searchQuestion(String query) {
            return query + eul(query) + " 검색하시겠습니까?";
        }
    }
}
