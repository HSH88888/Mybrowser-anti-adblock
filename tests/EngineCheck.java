package com.hsh.mybrowser;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 2.0.79 — Rust 두뇌(`Engine`, `libmybengine.so`) 확인. 안드로이드 없이 돈다.
 *
 * <p>코퍼스(말 문장·사이트 이름·검색어·자막 낱말·광고 호스트)를 두 가지로 돌려 결과가 같은지 본다.
 * <ol>
 * <li><b>자바 모드</b> — `.so`가 없을 때 (데스크톱 `tools/check_compile.sh`). 엔진 부름이 `-1`/`null`이라
 *     원래 자바 코드(`VoiceCommand.Pure` 등)가 답한다.</li>
 * <li><b>엔진 모드</b> — `-Djava.library.path`로 `.so`를 붙였을 때. `Engine`이 답한다.</li>
 * </ol>
 * `--dump`로 두 번 돌려 나온 줄을 `diff`하면 그것이 동등성 확인이다(빌드 도구가 한다).
 * 인자 없이 돌면 대표 값 몇 개만 기대값으로 확인한다(회귀).
 *
 * <p>실행: `bash tools/check_compile.sh` · `java -Djava.library.path=… -cp … com.hsh.mybrowser.EngineCheck --dump`
 */
public class EngineCheck {
    static int pass, fail;
    static boolean dump;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void line(String kind, String key, String value) {
        System.out.println(kind + "\t" + key + "\t" + (value == null ? "-" : value));
    }

    /** 실제로 말할 만한 문장 — 군더더기·공손한 꼬리·오타·영문·빈 문자열까지 */
    static final String[] SAID = {
            "뒤로", "뒤로 가줘", "뒤로가기", "이전 페이지로", "앞으로 가", "앞으로", "홈", "홈으로 가줘",
            "처음으로", "새로고침 해줘", "다시 불러오기", "리로드", "읽어줘", "읽어 주세요", "번역해",
            "번역 모드", "AI 질문", "에이아이", "자동 스크롤", "스크롤", "더보기", "메뉴 열어",
            "창 목록", "탭 열어줘", "back", "go back", "home please", "reload",
            "구글", "구글로 이동", "구글 로 이동해줘", "구글로 가줘", "유튜브", "유튜브 열어줘",
            "유튜브로 이동", "네이버", "네이버를", "네이버 메일", "네이버메일 열어줘", "지메일",
            "지메일 열어줘", "다음 메일", "쿠팡", "쿠팡에서 생수 찾아줘", "당근마켓", "당근 마켓으로 이동",
            "카카오맵", "네이버 지도", "네이버지도 열어줘", "나무위키", "깃허브", "깃 허브 열어줘",
            "유튜브에 아이유 검색해 줘", "네이버에 동탄 날씨 검색", "쿠팡에서 생수 검색해줘",
            "유튜브에서 넷플릭스 검색해 줘", "네이버에서 검색해 줘", "아이유 검색해 줘",
            "홍길동 쳐줘", "여기에 아이유 입력해 줘", "검색어 홍길동 입력해", "이 페이지에서 검색해 줘",
            "서울시 검색어", "검색창에 홍길동", "아일릿이란 말을 검색해 줘", "아이유 검색해 줄 수 있겠니",
            "아이유 검색해 주시겠습니까", "아이유 찾아봐", "아이유 볼래", "뉴스 검색",
            "저기 지금 유튜브에 아이유 검색해 줘", "음 구글", "어 네이버", "카톡", "카카오톡 열어줘",
            "야후", "네이버 지도에서 강남역 찾아줘", "구글 번역", "넷플릭스 틀어줘",
            "", " ", "   ", "...", "?", "가", "네", "뒤", "뒤로.',", "유튜브!!", "'유튜브'",
            "타이핑해", "입력", "쳐", "검색", "찾아", "넣어줘", "적어줘", "써줘",
            "Hello YouTube", "youtube.com", "NAVER", "Google", "git hub",
    };

    /** 자막 낱말 — 문장부호·따옴표·한글·빈 문자열 */
    static final String[] TOKENS = {
            "Hello", "hello", "“Hello,”", "...word!", "(안녕)", "don't", "", "?!?", "  hi  ",
            "hello-world", "HELLO", "World.", "안녕!", "café", "🙂hi🙂", "a", "'", "''", "Hello'",
    };

    /** 단어장에 담아 둘 키 (실제 저장 형식 그대로 — `Engine.vocabLoad`가 읽는 모양) */
    static final String VOCAB_JSON = "[\"hello\",\"world\",\"안녕\",\"don't\"]";

    /** 같은 단어를 단어장 저장 형식(항목 객체)으로 — 자바 쪽 `Pure.has`와 견주기 위해 */
    static final String VOCAB_ITEMS = "[{\"word\":\"hello\",\"key\":\"hello\"},"
            + "{\"word\":\"world\",\"key\":\"world\"},{\"word\":\"안녕\",\"key\":\"안녕\"},"
            + "{\"word\":\"don't\",\"key\":\"don't\"}]";

    /** 광고 차단 판정을 견줄 호스트 */
    static final String[] HOSTS = {
            "doubleclick.net", "ad.doubleclick.net", "stats.g.doubleclick.net", "DOUBLECLICK.NET",
            "googlesyndication.com", "pagead2.googlesyndication.com", "google-analytics.com",
            "adnxs.com", "example.com", "notdoubleclick.net", "doubleclick.net.evil.com",
            "", "net", "com", ".", "m.naver.com", "www.google.com", "criteo.com", "criteo.net",
    };

    public static void main(String[] args) {
        dump = args.length > 0 && "--dump".equals(args[0]);
        boolean rust = Engine.ready();
        if (!dump) System.out.println("두뇌 엔진 (2.0.79) — 이번 실행: " + (rust ? "Rust .so" : "자바(원래 코드)"));

        // ---- 1) 말 매칭·사이트 사전 (앱과 같은 길: 이름만 남기고 → 사전에서 찾기)
        for (String said : SAID) {
            int cmd = Engine.command(said);
            int cmdAny = cmd >= 0 ? cmd : VoiceCommand.Pure.command(said);
            if (dump) line("CMD", said, String.valueOf(cmdAny));

            String sq = Engine.siteQuery(said);
            String query = sq != null ? sq : VoiceCommand.Pure.siteQuery(said);
            if (dump) line("SQ", said, query);

            String[] hit = Engine.lookup(query);
            String found;
            if (hit == null) {
                VoiceShortcutAdd.Pure.Site s = VoiceShortcutAdd.Pure.lookup(query);
                found = s == null ? "-" : s.name + "|" + s.url;
            } else {
                found = hit.length < 2 ? "-" : hit[0] + "|" + hit[1];
            }
            if (dump) line("LOOKUP", said, found);

            String[] ss = Engine.siteSearch(said);
            String search;
            if (ss == null) {
                VoiceCommand.Pure.Search s = VoiceCommand.Pure.siteSearch(said);
                search = s == null ? "-" : s.site + "|" + s.query + "|" + s.url;
            } else {
                search = ss.length < 2 ? "-" : ss[0] + "|" + ss[1] + "|" + SearchUrls.Pure.siteSearch(ss[0], ss[1]);
            }
            if (dump) line("SEARCH", said, search);

            String[] fl = Engine.fill(said);
            String fill;
            if (fl == null) {
                VoiceCommand.Pure.Fill f = VoiceCommand.Pure.fill(said);
                fill = f == null ? "-" : f.query + "|" + (f.submit ? "1" : "0");
            } else {
                fill = fl.length < 2 ? "-" : fl[0] + "|" + fl[1];
            }
            if (dump) line("FILL", said, fill);
        }

        // ---- 2) 자막 낱말 다듬기·단어장
        Engine.vocabLoad(VOCAB_JSON);
        for (String t : TOKENS) {
            String c = Engine.vocabClean(t);
            String clean = c != null ? c : YtVocabStore.Pure.clean(t);
            String k = Engine.vocabKey(t);
            String key = k != null ? k : YtVocabStore.Pure.key(t);
            int has = Engine.vocabHas(t);
            boolean javaHas = YtVocabStore.Pure.has(YtVocabStore.Pure.parse(VOCAB_ITEMS),
                    YtVocabStore.Pure.clean(t));
            if (dump) {
                line("CLEAN", t, clean);
                line("KEY", t, key);
                line("HAS", t, String.valueOf(has < 0 ? javaHas : has == 1));
            } else {
                eq("문장부호 " + t, YtVocabStore.Pure.clean(t), clean);
                eq("단어장 " + t, javaHas, has < 0 ? javaHas : has == 1);
            }
        }

        // ---- 3) 광고 차단: 같은 목록을 엔진과 자바 양쪽에 넣고 판정을 견준다
        Set<String> hosts = loadAdRules();
        Engine.adBlockLoad(rawRules());
        for (String h : HOSTS) {
            boolean java = AdBlock.Pure.blocked(hosts, h);
            int e = Engine.adBlocked(h);
            if (dump) line("AD", h, String.valueOf(e < 0 ? java : e == 1));
            else eq("광고 " + h, java, e < 0 ? java : e == 1);
        }

        if (dump) return;

        // ---- 4) 대표 값 (회귀) — 자바 모드·엔진 모드 모두 같아야 한다
        eq("뒤로", VoiceCommand.Pure.BACK, VoiceCommand.Pure.command("뒤로 가줘"));
        eq("구글로 이동", "구글", VoiceCommand.Pure.siteQuery("구글로 이동"));
        eq("구글 주소", "https://www.google.com",
                VoiceShortcutAdd.Pure.lookup(VoiceCommand.Pure.siteQuery("구글로 이동")).url);
        eq("유튜브에서 검색", "아이유", VoiceCommand.Pure.siteSearch("유튜브에 아이유 검색해 줘").query);
        eq("입력은 검색이 아님", Boolean.FALSE, VoiceCommand.Pure.fill("홍길동 쳐줘").submit);
        eq("아이유 검색은 검색", Boolean.TRUE, VoiceCommand.Pure.fill("아이유 검색해 줘").submit);
        eq("자막 낱말", "Hello", YtVocabStore.Pure.clean("“Hello,”"));
        eq("광고 도메인", Boolean.TRUE, AdBlock.Pure.blocked(hosts, "ad.doubleclick.net"));
        eq("관계없는 도메인", Boolean.FALSE, AdBlock.Pure.blocked(hosts, "example.com"));

        System.out.println(fail == 0 ? "  전부 통과 (" + pass + ")" : "  실패 " + fail + " / 통과 " + pass);
        if (fail > 0) System.exit(1);
    }

    static String rawRules() {
        try (BufferedReader r = new BufferedReader(new FileReader("app/src/main/assets/adblock.txt"))) {
            StringBuilder b = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) b.append(line).append('\n');
            return b.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static Set<String> loadAdRules() {
        Set<String> hosts = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new FileReader("app/src/main/assets/adblock.txt"))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (!line.isEmpty() && !line.startsWith("#")) hosts.add(line);
            }
        } catch (Exception ignored) {
        }
        return hosts;
    }
}
