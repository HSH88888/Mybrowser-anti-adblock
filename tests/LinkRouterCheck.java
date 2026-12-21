package com.hsh.mybrowser;

/**
 * 다른 앱 열기 판단(LinkRouter.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 */
public class LinkRouterCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("다른 앱 열기 — 웹 화면을 만진 직후만 (LinkRouter.Pure)");
        long now = 1_000_000L;
        eq("한 번도 안 만짐 → 아님", false, LinkRouter.Pure.recentTouch(0, now));
        eq("방금 만짐 → 누른 것", true, LinkRouter.Pure.recentTouch(now - 300, now));
        eq("10초 딱 → 누른 것", true, LinkRouter.Pure.recentTouch(now - 10_000, now));
        eq("10초 넘음 → 아님", false, LinkRouter.Pure.recentTouch(now - 10_001, now));
        eq("시계가 거꾸로(미래 시각) → 아님", false, LinkRouter.Pure.recentTouch(now + 5, now));

        System.out.println("SNS 앱 자동 연결 막기 — 틱톡·인스타·스레드 (1.0.90)");
        eq("틱톡 앱 스킴 snssdk1233", true, LinkRouter.Pure.isSnsAppLink("snssdk1233://aweme/detail/123"));
        eq("틱톡 앱 스킴 tiktok://", true, LinkRouter.Pure.isSnsAppLink("tiktok://user?sec_uid=abc"));
        eq("틱톡 옛 스킴 musically", true, LinkRouter.Pure.isSnsAppLink("musically://user/123"));
        eq("인스타그램 앱 스킴", true, LinkRouter.Pure.isSnsAppLink("instagram://user?username=tiktok"));
        eq("스레드 앱 스킴 barcelona", true, LinkRouter.Pure.isSnsAppLink("barcelona://post/123"));
        eq("스레드 앱 스킴 threads", true, LinkRouter.Pure.isSnsAppLink("threads://post/123"));
        eq("intent://…scheme=snssdk1233",
                true, LinkRouter.Pure.isSnsAppLink("intent://aweme/detail/1#Intent;scheme=snssdk1233;"
                        + "package=com.zhiliaoapp.musically;end"));
        eq("intent://…package만 틱톡",
                true, LinkRouter.Pure.isSnsAppLink("intent://open#Intent;package=com.zhiliaoapp.musically;end"));
        eq("intent://…package만 인스타",
                true, LinkRouter.Pure.isSnsAppLink("intent://profile#Intent;package=com.instagram.android;end"));
        eq("대문자로 와도 앎", true, LinkRouter.Pure.isSnsAppLink("SNSSDK1233://aweme/detail/1"));
        eq("틱톡 웹 주소는 아님 (페이지 이동은 그대로)", false,
                LinkRouter.Pure.isSnsAppLink("https://www.tiktok.com/@user/video/123"));
        eq("카카오톡 결제·로그인은 아님 (지금 규칙 그대로)", false, LinkRouter.Pure.isSnsAppLink("kakaotalk://kakaopay"));
        eq("인스타 웹 주소는 아님", false, LinkRouter.Pure.isSnsAppLink("https://www.instagram.com/reel/1/"));
        eq("일반 앱 스킴(coupang)은 아님", false, LinkRouter.Pure.isSnsAppLink("coupang://home"));
        eq("tel:·mailto:는 아님", false, LinkRouter.Pure.isSnsAppLink("tel:01012345678"));
        eq("빈 값", false, LinkRouter.Pure.isSnsAppLink(""));
        eq("null", false, LinkRouter.Pure.isSnsAppLink(null));
        eq("스킴 뽑기: snssdk1233", "snssdk1233", LinkRouter.Pure.schemeOf("snssdk1233://x"));
        eq("스킴 뽑기: intent의 scheme=", "tiktok", LinkRouter.Pure.schemeOf(
                "intent://x#Intent;scheme=tiktok;package=com.zhiliaoapp.musically;end"));
        eq("스킴 뽑기: https", "https", LinkRouter.Pure.schemeOf("https://tiktok.com"));

        System.out.println("다운로드 확인 카드 (2.0.44)");
        eq("이름이 .apk → 앱 파일", true, LinkRouter.Pure.isApk("game.apk", null));
        eq("대문자 .APK도 앱 파일", true, LinkRouter.Pure.isApk("GAME.APK", "application/octet-stream"));
        eq("분할 APK(.apks·.xapk)도 앱 파일", true,
                LinkRouter.Pure.isApk("a.apks", null) && LinkRouter.Pure.isApk("b.xapk", null));
        eq("이름이 달라도 APK MIME이면 앱 파일", true,
                LinkRouter.Pure.isApk("download.bin", "application/vnd.android.package-archive"));
        eq("PDF는 앱 파일 아님", false, LinkRouter.Pure.isApk("report.pdf", "application/pdf"));
        eq("이름 가운데 apk는 아님", false, LinkRouter.Pure.isApk("apk-guide.pdf", null));
        eq("null → 아님", false, LinkRouter.Pure.isApk(null, null));
        eq("크기 모름(-1)", "알 수 없음", LinkRouter.Pure.sizeText(-1));
        eq("크기 0", "알 수 없음", LinkRouter.Pure.sizeText(0));
        eq("500바이트", "500바이트", LinkRouter.Pure.sizeText(500));
        eq("1500바이트 → 1KB", "1KB", LinkRouter.Pure.sizeText(1500));
        eq("274141바이트 → 268KB", "268KB", LinkRouter.Pure.sizeText(274_141));
        eq("5.5MB", "5.5MB", LinkRouter.Pure.sizeText(5_767_168));
        eq("2.0GB", "2.0GB", LinkRouter.Pure.sizeText(2L * 1024 * 1024 * 1024));
        eq("제목: 일반 파일", "파일을 받을까요?", LinkRouter.Pure.dlTitle(false));
        eq("제목: 앱 파일", "앱 설치 파일을 받을까요?", LinkRouter.Pure.dlTitle(true));
        String m = LinkRouter.Pure.dlMessage("a.pdf", "example.com", 1500, false);
        eq("본문에 이름·크기·보낸 곳", true,
                m.contains("파일: a.pdf") && m.contains("크기: 1KB") && m.contains("보낸 곳: example.com"));
        eq("일반 파일엔 경고 없음", false, m.contains("⚠"));
        eq("APK엔 경고", true, LinkRouter.Pure.dlMessage("x.apk", "evil.example", -1, true).contains("⚠"));
        eq("보낸 곳을 모르면(data:·blob:) '이 페이지'", true,
                LinkRouter.Pure.dlMessage("x.bin", null, 0, false).contains("보낸 곳: 이 페이지"));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
