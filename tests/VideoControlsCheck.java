package com.hsh.mybrowser;

/**
 * VideoControls의 순수 판단 확인 — 안드로이드 없이 돎.
 *
 * <p>1.0.116 (사용자 제보 45552): ⛶ 전체 페이지로 유튜브 홈 피드·검색 결과를 볼 때, 예전에 고른 비율·확대가
 * 자동으로 걸려 피드에서 자동 재생되는 가로 영상이 화면 전체 높이로 강제 확대됐다. 기억해 둔 값을 저절로
 * 거는 곳은 진짜 전체화면 영상·영상 확대·유튜브 **영상 페이지**(`/watch?v=…`·`/shorts/…`)뿐이어야 한다.
 *
 * <p>1.0.117 (사용자 요청): 제어창(비율·위치·회전·배속·나가기 ✕)은 진입할 때 저절로 뜨지 않고
 * **영상 화면의 위쪽 띠를 눌렀을 때만** 뜬다 — `Pure.touchShowsControls`.
 *
 * <p>1.0.122 (사용자 제보 45578): 그 위쪽 띠가 100dp라 가로 모드·폴드 펼친 화면에서 위쪽을 눌러도
 * 제어창이 안 떴다 → **150dp**로 넓혔다(`Pure.TOUCH_TOP_DP`). 경계(449px 뜸 / 450px 안 뜸)를 확인한다.
 *
 * <p>1.0.126 (사용자 요청): 제어창 `나가기 ✕`이 진짜 전체화면(`customView != null`)에서도 보이고, 누르면
 * 그 전체화면으로 빠져나가야 한다 — 보임 판단은 `Pure.showExit(fullscreen, immersive)`로 확인한다.
 * (누를 때 타는 길은 `VideoControls.onBack()`이고, 그 순서는 `static_checks.check_exit_button_126`이 본다.)
 *
 * <p>1.0.128 (사용자 요청 — 녹화 45612): 전체화면에 들어갈 때 저장해 둔 비율(`꽉 채우기` 등)을 저절로 걸지 않고
 * **맞춤(0)** 에서 시작한다 — 진입은 화면만 크게 만들고 영상은 덮지 않는다. 그 값은 `Pure.ENTRY_ASPECT`
 * 한 곳이고, 진입 때 영상에 스크립트를 보내지 않는지는 `static_checks.check_aspect_entry_128`이 본다.
 * (1.0.116의 자동 적용 판단 `Pure.autoAspectOk`는 자동으로 거는 곳이 없어져 함께 없앴다.)
 *
 * <p>실행: bash tools/check_compile.sh
 */
public class VideoControlsCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    /**
     * 제어창을 띄우는 터치 범위 (1.0.123) — 폰 밀도 3배 기준.
     * 위쪽 160dp = 480px, 폴드 전면 폭(360dp) = 1080px → 가로 18%(약 194px) ~ 78%(약 842px).
     */
    static final int TOP = 480, W = 1080;
    /** 가로 가운데 */
    static final float MID_X = W / 2f;

    static boolean touch(boolean active, boolean hasVideo, float y) {
        return touch(active, hasVideo, MID_X, y);
    }

    static boolean touch(boolean active, boolean hasVideo, float x, float y) {
        return VideoControls.Pure.touchShowsControls(active, hasVideo, x, y, W, TOP);
    }

    public static void main(String[] args) {
        // ---- 1.0.128 전체화면 진입은 늘 맞춤(0)에서 시작한다 (사용자 요청 — 녹화 45612)
        System.out.println("전체화면 진입은 맞춤(0)에서 시작 — VideoControls.Pure.ENTRY_ASPECT (1.0.128)");
        eq("진입 비율 = 맞춤(0)", 0, VideoControls.Pure.ENTRY_ASPECT);
        // 비율 이름표(ASPECT_SHORT[i])와의 짜임새는 안드로이드 클래스를 읽지 않는
        // static_checks.check_aspect_entry_128이 소스 글자로 본다 — 여기서 바깥 클래스를 읽으면
        // 안드로이드 stub jar에서 ClassFormatError가 난다(실기기와 무관한 환경 문제).

        // ---- 유튜브 영상 페이지 판단은 AdBlock 한 곳 (광고 자동 새로고침 · 1.0.116에서 순수 자바로 옮긴 규칙)
        //     1.0.128: 비율 자동 적용은 없어졌지만 이 주소 규칙은 광고 자동 새로고침이 그대로 쓴다.
        System.out.println("\n유튜브 영상 페이지 판단 — AdBlock.Pure.ytVideoPage");
        eq("영상 페이지 /watch?v=abc = 맞음", true, AdBlock.Pure.ytVideoPage("https://m.youtube.com/watch?v=abc"));
        eq("영상 페이지 /watch?v=abc&t=30 = 맞음", true, AdBlock.Pure.ytVideoPage("https://m.youtube.com/watch?v=abc&t=30"));
        eq("쇼츠 /shorts/xyz = 맞음", true, AdBlock.Pure.ytVideoPage("https://m.youtube.com/shorts/xyz"));
        eq("유튜브 홈 m.youtube.com/ = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/"));
        eq("유튜브 검색 결과 = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/results?search_query=a"));
        eq("유튜브 채널 = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/@somechannel"));
        eq("유튜브 재생목록 = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/playlist?list=PL123"));
        eq("유튜브 /watch에 v가 없음 = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/watch"));
        eq("유튜브 /shorts/ 뒤가 비어 있음 = 아님", false, AdBlock.Pure.ytVideoPage("https://m.youtube.com/shorts/"));
        eq("인스타그램 = 아님", false, AdBlock.Pure.ytVideoPage("https://www.instagram.com/"));
        eq("유튜브처럼 보이는 다른 호스트 = 아님", false, AdBlock.Pure.ytVideoPage("https://notyoutube.com/watch?v=abc"));
        eq("주소 없음(null) = 아님", false, AdBlock.Pure.ytVideoPage(null));

        // ---- 1.0.123 상단 160dp · 가로 18~78% (Pure.TOUCH_TOP_DP·TOUCH_MID_FROM·TOUCH_MID_TO)
        System.out.println("\n제어창을 띄우는 터치 범위 (1.0.123 — 위쪽 160dp · 가로 18~78%) — VideoControls.Pure.touchShowsControls");
        eq("터치 범위 상수 = 160dp (1.0.117은 100dp · 1.0.122는 150dp)", 160, VideoControls.Pure.TOUCH_TOP_DP);
        eq("가로 범위 시작 = 폭의 18%", 0.18f, VideoControls.Pure.TOUCH_MID_FROM);
        eq("가로 범위 끝 = 폭의 78%", 0.78f, VideoControls.Pure.TOUCH_MID_TO);
        // 진짜 전체화면 (customView != null → active·hasVideo 둘 다 true)
        eq("진짜 전체화면: 맨 위 가운데(y=0) = 뜸", true, touch(true, true, 0f));
        eq("진짜 전체화면: y=159dp 바로 안쪽(477px) = 뜸", true, touch(true, true, 477f));
        eq("진짜 전체화면: 160dp 경계(480px) = 안 뜸 (y < 160dp)", false, touch(true, true, 480f));
        eq("진짜 전체화면: 예전 150dp 경계(450px) = 뜸 (1.0.123에서 세로도 넓힘)", true, touch(true, true, 450f));
        eq("진짜 전체화면: 영상 아래쪽(800px) = 안 뜸", false, touch(true, true, 800f));
        // 가로 — 유튜브 상단의 왼쪽 `YouTube` 로고·오른쪽 검색 아이콘 오터치 방지 (1.0.123, 사용자 스크린샷 45583·45586·45589)
        eq("가로 가운데(540px) = 뜸", true, touch(true, true, 540f, 40f));
        eq("왼쪽 경계 안쪽(195px ≈ 18%) = 뜸", true, touch(true, true, 195f, 40f));
        eq("18% 바로 바깥(193px) = 안 뜸", false, touch(true, true, 193f, 40f));
        eq("오른쪽 경계 안쪽(841px ≈ 78%) = 뜸", true, touch(true, true, 841f, 40f));
        eq("78% 바로 바깥(843px) = 안 뜸", false, touch(true, true, 843f, 40f));
        eq("왼쪽 YouTube 로고 자리(100px) = 안 뜸", false, touch(true, true, 100f, 40f));
        eq("오른쪽 검색 아이콘 자리(980px) = 안 뜸", false, touch(true, true, 980f, 40f));
        eq("맨 왼쪽 끝(0px) = 안 뜸", false, touch(true, true, 0f, 40f));
        eq("맨 오른쪽 끝(1080px) = 안 뜸", false, touch(true, true, 1080f, 40f));
        eq("폴드 펼친 2열 화면: 왼쪽에 치우친 영상 자리(300px) = 뜸", true, touch(true, true, 300f, 40f));
        eq("폭을 아직 못 쟀으면(0) 가로 제한 없음", true,
                VideoControls.Pure.touchShowsControls(true, true, 0f, 40f, 0, TOP));
        // 영상 확대(lifted)도 같은 규칙
        eq("영상 확대: 위쪽 가운데 60px = 뜸", true, touch(true, true, 60f));
        eq("영상 확대: 가운데(600px) = 안 뜸", false, touch(true, true, 600f));
        eq("영상 확대: 위쪽이라도 오른쪽 끝(1000px) = 안 뜸", false, touch(true, true, 1000f, 60f));
        // ⛶ 전체 페이지 — 영상이 재생 중일 때만 위쪽 터치로 뜬다 (글 페이지는 안 뜸)
        eq("⛶ 전체 페이지 + 영상 재생 중: 위쪽 가운데 80px = 뜸", true, touch(true, true, 80f));
        eq("⛶ 전체 페이지 + 영상 재생 중: 아래쪽 700px = 안 뜸", false, touch(true, true, 700f));
        eq("⛶ 전체 페이지 + 영상 없음: 위쪽 가운데 80px = 안 뜸", false, touch(true, false, 80f));
        eq("⛶ 전체 페이지 + 영상 없음: 맨 위 0 = 안 뜸", false, touch(true, false, 0f));
        // 영상 화면이 아닐 때(일반 화면·홈)는 맨 위를 눌러도 안 뜸
        eq("일반 화면: 위쪽 10px = 안 뜸", false, touch(false, true, 10f));
        eq("일반 화면 + 영상 없음: 위쪽 10px = 안 뜸", false, touch(false, false, 10f));
        eq("위쪽 범위가 0이면 맨 위 1px 안쪽만 뜸 (Math.max(1, …) — 0으로 나눈 빈 범위 방지)",
                true, VideoControls.Pure.touchShowsControls(true, true, MID_X, 0f, W, 0));

        // ---- 1.0.126 제어창 '나가기 ✕' 보임 판단 (Pure.showExit)
        // 진짜 전체화면(customView != null)에서도 보여야 한다 — 1.0.125까지는 immersive만 봐서 숨었다.
        System.out.println("\n제어창 '나가기 ✕' 보임 판단 (1.0.126) — VideoControls.Pure.showExit");
        eq("진짜 전체화면(immersive 아님) = 보임 (1.0.125까지는 숨김)", true, VideoControls.Pure.showExit(true, false));
        eq("⛶ 전체 페이지(진짜 전체화면 아님) = 보임", true, VideoControls.Pure.showExit(false, true));
        eq("진짜 전체화면 + ⛶(⛶에서 올라간 전체화면) = 보임", true, VideoControls.Pure.showExit(true, true));
        eq("영상 화면이 아님(일반 화면) = 숨김", false, VideoControls.Pure.showExit(false, false));

        // ---- 1.0.130 뒤로 가기 한 번에 무엇을 할지 (Pure.backStep) — 열린 목록 → 전체화면 → ⛶
        System.out.println("\n뒤로 가기 순서 (1.0.130) — VideoControls.Pure.backStep");
        eq("목록이 열려 있으면 목록부터 (전체화면·⛶는 그대로)",
                VideoControls.Pure.BACK_LIST, VideoControls.Pure.backStep(true, true, true));
        eq("목록이 열려 있으면 ⛶도 안 꺼진다",
                VideoControls.Pure.BACK_LIST, VideoControls.Pure.backStep(true, false, true));
        eq("목록 닫힌 진짜 전체화면 = 전체화면을 닫음",
                VideoControls.Pure.BACK_FULLSCREEN, VideoControls.Pure.backStep(false, true, false));
        eq("목록 닫힌 진짜 전체화면 + ⛶(⛶에서 올라온) = 전체화면 먼저",
                VideoControls.Pure.BACK_FULLSCREEN, VideoControls.Pure.backStep(false, true, true));
        eq("목록 닫힌 ⛶ 전체 페이지 = ⛶를 나감",
                VideoControls.Pure.BACK_IMMERSIVE, VideoControls.Pure.backStep(false, false, true));
        eq("아무것도 없으면 웹 뒤로 가기·종료로 (처리 안 함)",
                VideoControls.Pure.BACK_NONE, VideoControls.Pure.backStep(false, false, false));
        eq("결과 번호가 서로 다름 (BACK_NONE < BACK_LIST < BACK_FULLSCREEN < BACK_IMMERSIVE)", true,
                VideoControls.Pure.BACK_NONE < VideoControls.Pure.BACK_LIST
                        && VideoControls.Pure.BACK_LIST < VideoControls.Pure.BACK_FULLSCREEN
                        && VideoControls.Pure.BACK_FULLSCREEN < VideoControls.Pure.BACK_IMMERSIVE);

        System.out.println("유튜브 첫 영상 새로고침 자리 · 광고 감지 알림 글 (2.0.48)");
        eq("일반 영상 /watch → 첫 새로고침 자리", true, AdBlock.Pure.ytWatchPage("https://m.youtube.com/watch?v=abc"));
        eq("www도", true, AdBlock.Pure.ytWatchPage("https://www.youtube.com/watch?v=abc&t=3"));
        eq("쇼츠는 아님", false, AdBlock.Pure.ytWatchPage("https://m.youtube.com/shorts/abc"));
        eq("유튜브 홈은 아님", false, AdBlock.Pure.ytWatchPage("https://m.youtube.com/"));
        eq("다른 사이트의 /watch는 아님", false, AdBlock.Pure.ytWatchPage("https://example.com/watch?v=abc"));
        eq("null", false, AdBlock.Pure.ytWatchPage(null));
        eq("새로고침 알림", "광고 감지 → 새로고침 (1/5)", AdBlock.Pure.adNotice("reload", 1));
        eq("새로고침 알림 (한도 끔 = 무제한 · 2.0.80)", "광고 감지 → 새로고침 (7번째)",
                AdBlock.Pure.adNotice("reload", 7, false));
        eq("한도 알림", "광고 감지 · 이 영상은 새로고침 5번을 다 써서 그대로 둬요", AdBlock.Pure.adNotice("limit", 2));
        eq("모르는 종류는 빈 글", "", AdBlock.Pure.adNotice("x", 0));
        eq("전체화면 넘김 알림 (2.0.52)", "광고 감지 → 전체화면이라 새로고침 대신 그 자리에서 넘겨요", AdBlock.Pure.adNotice("skip", 0));

        // ---- 2.0.78 싱크(영상 늦추기) 중에는 위치 조절을 막고, 켜질 때 위치를 원래대로 (사용자 요청)
        System.out.println("싱크 영상 늦추기 중 위치 조절 막기 — VideoControls.Pure.posBlocked (2.0.78)");
        eq("영상 늦추기(-500)면 막음", true, VideoControls.Pure.posBlocked(-500));
        eq("-1도 막음 (캔버스가 뜸)", true, VideoControls.Pure.posBlocked(-1));
        eq("싱크 꺼짐(0)이면 그대로", false, VideoControls.Pure.posBlocked(0));
        eq("소리 늦추기(+300)는 그대로 (화면에 아무것도 안 올림)", false, VideoControls.Pure.posBlocked(300));
        eq("가운데·1배 = 기본 (되돌릴 것 없음)", true, VideoControls.Pure.posDefault(50f, 50f, 1f));
        eq("옮겨 둔 위치는 기본 아님 (되돌림)", false, VideoControls.Pure.posDefault(40f, 50f, 1f));
        eq("확대만 한 것도 기본 아님 (되돌림)", false, VideoControls.Pure.posDefault(50f, 50f, 1.5f));
        eq("안내 문구", "싱크 조절 중에는 위치 조절을 할 수 없어요", VideoControls.Pure.POS_BLOCKED_MSG);

        System.out.println(pass + "개 통과, " + fail + "개 실패");
        if (fail > 0) System.exit(1);
    }
}
