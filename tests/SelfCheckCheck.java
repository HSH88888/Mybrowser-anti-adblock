package com.hsh.mybrowser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 앱 안 자가 점검(1.0.127)의 순수 판단 확인 — 안드로이드 없이 돎. 실행: bash tools/check_compile.sh
 *
 * <p>`SelfCheck.Pure`는 폰에서 도는 점검의 판단 부분이다. 여기서는
 * ① 요약·항목 글자 ② 핵심 스크립트 목록(파일이 실제로 있고 `Js.java`가 같은 순서로 읽는지)
 * ③ 가드 이름 모으기·겹침 찾기(1.0.125 사고의 회귀 감시 — 진짜 `assets/js` 전체를 읽어 확인)
 * ④ 웹뷰 점검 응답 해석 ⑤ 임시 토글 원복 ⑥ 전체화면·홈 복원 규칙이 지금 코드에서 성립하는지
 * 를 확인한다.
 */
public class SelfCheckCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void yes(String name, boolean ok) {
        eq(name, true, ok);
    }

    static String read(String path) {
        try {
            return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    public static void main(String[] args) {
        System.out.println("앱 내 자가 점검 (1.0.127) — SelfCheck.Pure");

        // ---- 항목·요약
        eq("항목은 여덟 가지", 8, SelfCheck.Pure.ITEM_COUNT);
        eq("이름 목록도 여덟", 8, SelfCheck.Pure.NAMES.length);
        eq("첫 항목 = 홈 바로가기 · Bridge", "홈 바로가기 · Bridge", SelfCheck.Pure.NAMES[0]);
        eq("둘째 항목 = 핵심 JS 자산 · 웹뷰 실행", "핵심 JS 자산 · 웹뷰 실행", SelfCheck.Pure.NAMES[1]);
        eq("셋째 항목 = 테마 · 웹 다크 모드 연동", "테마 · 웹 다크 모드 연동", SelfCheck.Pure.NAMES[2]);
        eq("넷째 항목 = 전체화면 ⛶ 제어 · 복구", "전체화면 ⛶ 제어 · 복구", SelfCheck.Pure.NAMES[3]);
        eq("다섯째 항목 = JS 가드 충돌 점검", "JS 가드 충돌 점검", SelfCheck.Pure.NAMES[4]);
        eq("여섯째 항목 = 화면 레이아웃 맞춤", "화면 레이아웃 맞춤", SelfCheck.Pure.NAMES[5]);
        eq("일곱째 항목 = 열린 탭 · 확장 허브", "열린 탭 · 확장 허브", SelfCheck.Pure.NAMES[6]);
        eq("여덟째 항목 = 현재 페이지 실시간 진단", "현재 페이지 실시간 진단", SelfCheck.Pure.NAMES[7]);

        eq("다 통과 = 8/8 통과", "8/8 통과", SelfCheck.Pure.summary(8, 8, 8));
        eq("둘 실패 = 6/8 통과 — 2가지 실패", "6/8 통과 — 2가지 실패", SelfCheck.Pure.summary(6, 8, 8));
        yes("확인 중이면 그 사실을 먼저 알린다", SelfCheck.Pure.summary(1, 2, 8).contains("확인하는 중")
                && SelfCheck.Pure.summary(1, 2, 8).contains("1/8"));
        eq("항목이 없으면 점검 항목 없음", "점검 항목 없음", SelfCheck.Pure.summary(0, 0, 0));

        SelfCheck.Pure.Item[] items = new SelfCheck.Pure.Item[SelfCheck.Pure.ITEM_COUNT];
        eq("아직 아무것도 없으면 통과 0", 0, SelfCheck.Pure.passed(items));
        items[0] = new SelfCheck.Pure.Item(SelfCheck.Pure.NAMES[0], true, "좋아요");
        items[3] = new SelfCheck.Pure.Item(SelfCheck.Pure.NAMES[3], false, "막대 없음");
        eq("통과 1 · 결과 정해진 것 2", "1/2", SelfCheck.Pure.passed(items) + "/" + SelfCheck.Pure.settled(items));
        eq("✓ 표시", "✓", SelfCheck.Pure.mark(true));
        eq("✕ 표시", "✕", SelfCheck.Pure.mark(false));
        yes("통과 줄은 ✓ + 이름 + 확인한 것", items[0].text().startsWith("✓ ")
                && items[0].text().contains("홈 바로가기 · Bridge") && items[0].text().contains("좋아요"));
        yes("실패 줄은 ✕ + 사유", items[3].text().startsWith("✕ ") && items[3].text().contains("막대 없음"));
        eq("사유가 비면 기본 문구", "확인 실패",
                new SelfCheck.Pure.Item("x", false, "  ").why());

        // ---- 핵심 스크립트: 목록·실제 파일·Js.java가 같은 순서로 읽는지
        String[] core = SelfCheck.Pure.CORE_JS;
        eq("핵심 스크립트 5개 (1.0.130: yt_bar.js 제거)", 5, core.length);
        eq("첫째 = web_dark.js", "web_dark.js", core[0]);
        eq("둘째 = video_quality.js", "video_quality.js", core[1]);
        eq("셋째 = yt_unmute.js", "yt_unmute.js", core[2]);
        eq("넷째 = translate_pick.js", "translate_pick.js", core[3]);
        eq("다섯째 = video_speed.js", "video_speed.js", core[4]);
        yes("목록에 yt_bar.js가 없다 (1.0.130에서 페이지에서도 자바에서도 제거)",
                !String.join(" ", core).contains("yt_bar"));
        String js = read("app/src/main/java/com/hsh/mybrowser/Js.java");
        for (String f : core) {
            yes("assets/js/" + f + " 가 실제로 있음", new File("app/src/main/assets/js/" + f).isFile());
            yes("Js.java가 " + f + "를 읽음", js.indexOf("read(c, \"" + f + "\")") >= 0);
        }
        // SelfCheck.loaded()가 CORE_JS와 같은 순서로 Js 필드를 늘어놓는지 (하나라도 어긋나면 엉뚱한 스크립트를 검사한다)
        String self = read("app/src/main/java/com/hsh/mybrowser/SelfCheck.java")
                .replaceAll("\\s+", " ");
        int li = self.indexOf("static String[] loaded()");
        String loadedBody = li < 0 ? "" : self.substring(li, Math.min(self.length(), li + 260));
        yes("loaded()가 CORE_JS와 같은 순서로 Js 필드를 읽음", loadedBody.contains(
                "return new String[]{Js.WEB_DARK, Js.VIDEO_QUALITY, Js.YT_UNMUTE, Js.TRANSLATE, Js.VIDEO_SPEED}"));
        eq("목록 순서 그대로", "web_dark.js video_quality.js yt_unmute.js translate_pick.js video_speed.js",
                String.join(" ", core));

        // ---- 자산 목록 대조
        String[] present = {"web_dark.js", "video_quality.js", "ad_hide.js"};
        eq("없는 파일 없음", "", SelfCheck.Pure.missing(new String[]{"a.js", "b.js"},
                new String[]{"b.js", "a.js"}));
        eq("없는 파일 하나", "b.js", SelfCheck.Pure.missing(new String[]{"a.js", "b.js"}, new String[]{"a.js"}));
        eq("없는 파일 둘", "a.js, c.js",
                SelfCheck.Pure.missing(new String[]{"a.js", "b.js", "c.js"}, new String[]{"b.js"}));
        eq("목록을 못 읽으면 전부 없음", "a.js, b.js", SelfCheck.Pure.missing(new String[]{"a.js", "b.js"}, new String[]{}));
        eq("핵심 2개 중 2개 다 있음", "", SelfCheck.Pure.missing(new String[]{"web_dark.js", "video_quality.js"},
                present));
        eq("앱이 읽어 둔 글자가 다 있으면 빈 글자", "",
                SelfCheck.Pure.emptyLoaded(new String[]{"a.js", "b.js"}, new String[]{"var a;", "var b;"}));
        eq("앱이 못 읽은 스크립트를 짚음", "b.js",
                SelfCheck.Pure.emptyLoaded(new String[]{"a.js", "b.js"}, new String[]{"var a;", "  "}));

        // ---- 가드 이름: 주석은 건너뛰고 `if (window.__mybX) return;`만
        eq("가드 하나", "[__mybYtBar]",
                SelfCheck.Pure.guardNames("(function(){\n  if (window.__mybYtBar) return;\n  window.__mybYtBar=1;\n})();").toString());
        eq("중괄호 꼴도 가드", "[__mybSpeed]",
                SelfCheck.Pure.guardNames("if (window.__mybSpeed) { return; }").toString());
        eq("덧붙은 조건(||)이 있어도 가드", "[__mybQi]",
                SelfCheck.Pure.guardNames("  if (window.__mybQi || location.hostname < 0) return;").toString());
        eq("주석 줄의 가드는 안 셈", "[]",
                SelfCheck.Pure.guardNames("// if (window.__mybQi) return;\n * if (window.__mybQi) return;\n").toString());
        eq("가드가 없는 파일", "[]", SelfCheck.Pure.guardNames("var a = 1;\n").toString());
        eq("같은 파일에서 두 번 나와도 하나", "[__mybA]",
                SelfCheck.Pure.guardNames("if (window.__mybA) return;\nif (window.__mybA) return;").toString());

        Map<String, String> files = new LinkedHashMap<>();
        files.put("a.js", "if (window.__mybA) return;");
        files.put("b.js", "if (window.__mybA) return;");
        eq("두 파일이 같은 가드를 쓰면 겹침", "[__mybA]", SelfCheck.Pure.duplicateGuards(files).toString());
        files.put("b.js", "if (window.__mybB) return;");
        eq("이름이 다르면 겹침 없음", "[]", SelfCheck.Pure.duplicateGuards(files).toString());

        // 진짜 assets/js 전체 — 1.0.125 사고(yt_quality.js의 __mybQi ↔ video_quality.js)의 회귀 감시
        File dir = new File("app/src/main/assets/js");
        File[] all = dir.listFiles();
        Map<String, String> real = new LinkedHashMap<>();
        if (all != null) {
            for (File f : all) {
                if (f.getName().endsWith(".js")) real.put(f.getName(), read(f.getPath()));
            }
        }
        yes("진짜 assets/js를 읽음 (20개 이상)", real.size() >= 20);
        eq("진짜 assets/js에서 가드 이름이 겹치지 않음", "[]",
                SelfCheck.Pure.duplicateGuards(real).toString());
        eq("video_quality.js의 가드는 __mybVqi 하나", "[__mybVqi]",
                SelfCheck.Pure.guardNames(real.get("video_quality.js")).toString());
        eq("yt_quality.js의 가드는 __mybQi 하나", "[__mybQi]",
                SelfCheck.Pure.guardNames(real.get("yt_quality.js")).toString());
        yes("핵심 스크립트 모두 가드를 하나씩 가짐", allCoreHaveGuard(real));

        // ---- 웹뷰 점검 응답 해석
        eq("따옴표를 뗀다", "myb2|1||37", SelfCheck.Pure.stripped("\"myb2|1||37\""));
        eq("null 응답은 빈 글자", "", SelfCheck.Pure.stripped("null"));
        eq("undefined 응답은 빈 글자", "", SelfCheck.Pure.stripped("undefined"));
        eq("응답 없음(null)은 살아 있지 않음", false, SelfCheck.Pure.probeAlive(null));
        eq("myb2로 시작하면 살아 있음", true, SelfCheck.Pure.probeAlive("\"myb2|0||0\""));
        eq("다른 응답은 살아 있지 않음", false, SelfCheck.Pure.probeAlive("\"myb3|0||0\""));
        eq("가드 보고만 떼어 냄", "2||35", SelfCheck.Pure.probeGuard("\"myb2|2||35\""));
        eq("응답이 없으면 가드 보고도 없음", "", SelfCheck.Pure.probeGuard("null"));

        eq("세운 가드가 모두 제 함수를 남김 = 통과", true, SelfCheck.Pure.pageGuardOk("2||35"));
        eq("이 페이지에 스크립트가 없어도 통과", true, SelfCheck.Pure.pageGuardOk("0||0"));
        eq("가드만 세우고 함수가 없으면 실패", false, SelfCheck.Pure.pageGuardOk("1|__mybVqi|20"));
        eq("응답이 없으면 실패", false, SelfCheck.Pure.pageGuardOk(""));
        eq("설명 = 이 페이지 스크립트 수", "이 페이지 스크립트 2개", SelfCheck.Pure.guardPageDetail("2||35"));
        yes("실패 설명에 깨진 가드 이름", SelfCheck.Pure.guardPageDetail("1|__mybVqi|20").contains("__mybVqi"));

        // ---- 임시 토글 → 즉시 원복
        eq("뒤집혔다가 원래대로 = 통과", true, SelfCheck.Pure.toggleRestored(true, false, true));
        eq("안 뒤집히면 실패", false, SelfCheck.Pure.toggleRestored(true, true, true));
        eq("안 되돌아오면 실패 (뒤집힌 채로 남음)", false, SelfCheck.Pure.toggleRestored(false, true, true));

        // ---- 웹 다크 방식 (지금 테마·안드로이드 버전에 따른 안내)
        eq("꺼져 있으면 꺼짐", "꺼짐", SelfCheck.Pure.webDarkMode(false, true, true));
        eq("켬 · 다크 · 33+ = 알고리즘 다크", "알고리즘 다크", SelfCheck.Pure.webDarkMode(true, true, true));
        eq("켬 · 화이트 = CSS 필터", "CSS 필터", SelfCheck.Pure.webDarkMode(true, false, true));
        eq("켬 · 다크 · 옛 웹뷰 = CSS 필터", "CSS 필터", SelfCheck.Pure.webDarkMode(true, true, false));

        // ---- 화면 레이아웃 맞춤 (폴드8 전면·펼친 세로·펼친 가로)
        eq("344×882 = 전면(좁은 화면)", "전면(좁은 화면)", SelfCheck.Pure.screenKind(344, 882));
        eq("882×344 = 전면 가로 (접은 채 돌림)", "전면 가로", SelfCheck.Pure.screenKind(882, 344));
        eq("673×829 = 펼친 세로", "펼친 세로", SelfCheck.Pure.screenKind(673, 829));
        eq("882×690 = 펼친 가로", "펼친 가로", SelfCheck.Pure.screenKind(882, 690));
        eq("600dp 경계 = 펼친 세로", "펼친 세로", SelfCheck.Pure.screenKind(600, 800));
        eq("599dp = 아직 전면", "전면(좁은 화면)", SelfCheck.Pure.screenKind(599, 800));
        eq("폭을 못 재면 알 수 없음", "알 수 없음", SelfCheck.Pure.screenKind(0, 0));

        eq("카드 폭 = 폭−32dp (전면 344 → 312)", 312, SelfCheck.Pure.sheetWidthDp(344));
        eq("카드 폭은 380dp에서 멈춤 (펼친 673)", 380, SelfCheck.Pure.sheetWidthDp(673));
        eq("아주 넓어도 380dp", 380, SelfCheck.Pure.sheetWidthDp(1200));
        eq("폭이 없으면 0", 0, SelfCheck.Pure.sheetWidthDp(0));
        eq("카드 규칙이 SheetUi와 같은 값", 380f, SheetUi.CARD_MAX_DP);
        eq("Pure의 카드 최대 폭도 380dp", 380, SelfCheck.Pure.CARD_MAX_DP);
        yes("전면 344dp에서도 카드가 폭 안에 (312+20 ≤ 344)", SelfCheck.Pure.sheetFits(344));
        yes("같은 폭에서 상단 ☆·↻·⇊·⛶·→·🌙까지 들어감 (쇼츠 칩 포함)", SelfCheck.Pure.topBarFits(344));
        // 2.0.25: 방패 칸(34dp)이 빠져 304dp면 들어간다 — 320dp도 이제 들어간다 (예전엔 338dp가 필요했다)
        yes("320dp도 상단이 들어감 (2.0.25: 방패 칸 제거)", SelfCheck.Pure.topBarFits(320));
        eq("300dp는 아직 넘침 (설계상 344dp가 최소)", false, SelfCheck.Pure.topBarFits(300));
        yes("가장 좁은 344dp에서도 상단·카드 모두 들어감", SelfCheck.Pure.narrowestFits());
        eq("가장 좁은 폭 = TopBarFit 기준 344dp", 344, SelfCheck.Pure.NARROW_DP);

        // ---- 전체화면·홈 복원·Antigravity 규칙·실시간 페이지 진단·리포트 포맷
        eq("전체화면 판별 규칙 모두 성립", "", SelfCheck.Pure.fullscreenRules());
        eq("홈 복원 규칙 성립", true, SelfCheck.Pure.homeRestoreRules());
        eq("열린 탭·확장 허브 규칙 성립", "", SelfCheck.Pure.antigravityRules());

        SelfCheck.Pure.Item okDiag = SelfCheck.Pure.interpretPageDiag("\"diag1|0|0|ok|0|1\"", true);
        yes("실시간 진단 정상 통과 + 핀치 허용 + 영상 1개", okDiag.ok
                && okDiag.detail.contains("핀치 허용") && okDiag.detail.contains("영상 1개"));
        SelfCheck.Pure.Item loopDiag = SelfCheck.Pure.interpretPageDiag("\"diag1|9|0|ok|0|0\"", true);
        eq("viewport 6회 이상 변이 = 실패(충돌 감지)", false, loopDiag.ok);
        SelfCheck.Pure.Item lockDiag = SelfCheck.Pure.interpretPageDiag("\"diag1|0|1|ok|0|0\"", true);
        eq("확대 잠금 미해제 = 실패", false, lockDiag.ok);
        SelfCheck.Pure.Item taDiag = SelfCheck.Pure.interpretPageDiag("\"diag1|0|0|pan-y|40|0\"", false);
        yes("핀치 주의·가로 넘침 표시", taDiag.ok && taDiag.detail.contains("pan-y") && taDiag.detail.contains("+40px"));

        String rep = SelfCheck.Pure.formatReport(items, "펼친 세로 750×829dp", "instagram.com");
        yes("리포트 헤더·화면·호스트 포함", rep.contains("[마이브라우저 안티 자가 점검]")
                && rep.contains("750×829dp") && rep.contains("instagram.com"));

        eq("목록 잇기", "a, b", SelfCheck.Pure.join(java.util.Arrays.asList("a", "b")));
        eq("빈 목록 잇기", "", SelfCheck.Pure.join(new ArrayList<>()));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }

    /** 핵심 스크립트마다 가드가 정확히 하나인지 (같은 파일 안에서 두 번 세어도 하나) */
    static boolean allCoreHaveGuard(Map<String, String> real) {
        for (String f : SelfCheck.Pure.CORE_JS) {
            if (SelfCheck.Pure.guardNames(real.get(f)).size() != 1) return false;
        }
        return true;
    }
}
