package com.hsh.mybrowser;

/**
 * 웹 지도 위치 권한(GeoPermission) 확인 — 안드로이드 없이 돎.
 * 안내 문구(어느 사이트인지·사이트 전달·앱 미수집)와 권한 결과 판단(정확·대략 중 하나만 허용해도 허용),
 * 그리고 1.0.129의 요청 번호(늦게 도착한 답이 다른 요청에 가지 않게)를 본다.
 * 실행: bash tools/check_compile.sh
 */
public class GeoPermissionCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("웹 지도 위치 권한 (1.0.94 · 1.0.129 요청 번호 · GeoPermission.Pure)");

        // ---------------------------------------------------------------- 호스트
        eq("보통 주소", "map.naver.com", GeoPermission.Pure.hostLabel("https://map.naver.com"));
        eq("경로·물음표·해시는 뺌", "www.google.com",
                GeoPermission.Pure.hostLabel("https://www.google.com/maps/place/x?q=1#z"));
        eq("포트는 뺌", "map.naver.com", GeoPermission.Pure.hostLabel("https://map.naver.com:443/a"));
        eq("대문자는 소문자로", "map.naver.com", GeoPermission.Pure.hostLabel("https://MAP.Naver.COM/x"));
        eq("아이디·비밀번호는 뺌", "example.com", GeoPermission.Pure.hostLabel("http://id:pw@example.com/"));
        eq("http도 됨", "map.daum.net", GeoPermission.Pure.hostLabel("http://map.daum.net"));
        eq("주소에 스킴이 없어도 호스트", "map.naver.com", GeoPermission.Pure.hostLabel("map.naver.com/path"));
        eq("앞뒤 공백은 무시", "naver.com", GeoPermission.Pure.hostLabel("  https://naver.com  "));
        eq("null", "", GeoPermission.Pure.hostLabel(null));
        eq("빈 값", "", GeoPermission.Pure.hostLabel(""));
        eq("웹뷰가 주는 'null'", "", GeoPermission.Pure.hostLabel("null"));
        eq("홈(assets)은 사이트 이름이 없음", "", GeoPermission.Pure.hostLabel("file:///android_asset/home.html"));
        eq("about:blank", "", GeoPermission.Pure.hostLabel("about:blank"));

        // ---------------------------------------------------------------- 안내 문구 (1.0.129 — 사이트 전달 / 앱 미수집)
        String body = GeoPermission.Pure.bodyText("https://map.naver.com/mylocation");
        eq("본문 첫 줄에 호스트", "map.naver.com에서 현재 위치를 요청합니다.", body.split("\n")[0]);
        eq("본문에 빈 줄 뒤 안내 (사이트 전달 + 앱 미수집 두 문장)",
                "허용하면 이 사이트에 현재 위치가 전달됩니다. 브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다.",
                body.substring(body.indexOf("\n\n") + 2));
        eq("사이트에 전달된다는 것을 밝힘", true, body.contains("허용하면 이 사이트에 현재 위치가 전달됩니다."));
        eq("앱은 별도로 수집·저장하지 않는다고 밝힘", true,
                body.contains("브라우저 앱은 위치 정보를 별도로 수집·저장하지 않습니다."));
        eq("예전의 '이 기기 안에서만' 문구는 쓰지 않음 (사이트가 받는다는 사실을 흐림)", false,
                body.contains("이 기기 안에서만"));
        eq("요청한 사이트가 분명함", true, body.contains("map.naver.com"));
        eq("호스트를 모르면 '이 사이트'", "이 사이트에서 현재 위치를 요청합니다.", GeoPermission.Pure.bodyText(null).split("\n")[0]);
        eq("제목", "📍 위치 정보 사용", GeoPermission.Pure.TITLE);
        eq("본문이 두 줄 뭉치 (한 줄로 붙지 않음)", true, body.contains("\n\n"));

        // ---------------------------------------------------------------- 권한 결과
        eq("정확한 위치만 허용", true, GeoPermission.Pure.hasAnyLocationGrant(new int[]{0, -1}));
        eq("대략 위치만 허용", true, GeoPermission.Pure.hasAnyLocationGrant(new int[]{-1, 0}));
        eq("둘 다 허용", true, GeoPermission.Pure.hasAnyLocationGrant(new int[]{0, 0}));
        eq("둘 다 거부", false, GeoPermission.Pure.hasAnyLocationGrant(new int[]{-1, -1}));
        eq("결과가 비었음", false, GeoPermission.Pure.hasAnyLocationGrant(new int[]{}));
        eq("결과가 null", false, GeoPermission.Pure.hasAnyLocationGrant(null));

        // ---------------------------------------------------------------- 요청 번호 (1.0.129)
        // 안드로이드 권한 창·카드 닫힘이 "지금 유효한 같은 요청"에만 답하게 한다
        eq("같은 번호 = 지금 요청 (답한다)", true, GeoPermission.Pure.sameScope(3, 3));
        eq("옛 번호 = 늦게 온 옛 요청의 답 (버린다)", false, GeoPermission.Pure.sameScope(2, 3));
        eq("답한 뒤 비운 번호(0) = 받지 않음", false, GeoPermission.Pure.sameScope(3, 0));
        eq("기다리는 요청 없음(0, 0) = 받지 않음", false, GeoPermission.Pure.sameScope(0, 0));
        eq("새 요청이 와 번호가 늘면 옛 결과는 버림", false, GeoPermission.Pure.sameScope(1, 2));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
