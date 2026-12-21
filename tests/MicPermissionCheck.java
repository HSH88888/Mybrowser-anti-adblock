package com.hsh.mybrowser;

/**
 * 웹페이지 마이크 권한(MicPermission.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh
 *
 * <p>1.0.129 (코드 감사): ① 사이트 이름 정규화(`www.`·`m.`·`mobile.`)는 그대로 ② 자동 허용(구글·네이버)과
 * 기억한 사이트는 **https** 일 때만 ③ 허용 목록에 더하는 규칙. 앱 마이크 권한까지 허용된 뒤에만 저장하는
 * 시점은 `MicPermission.handle`·`onAppPermissionResult`가 맡고(정적 검사 `check_mic_129`가 본다),
 * 여기서는 그 판단에 쓰는 순수 규칙을 본다.
 */
public class MicPermissionCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("웹페이지 마이크 권한 (MicPermission.Pure · 1.0.129)");

        // ---------------------------------------------------------------- 사이트 이름 (예전 UX 정규화 그대로)
        eq("www. 를 뗌", "naver.com", MicPermission.Pure.site("www.naver.com"));
        eq("m. 를 뗌", "youtube.com", MicPermission.Pure.site("m.youtube.com"));
        eq("mobile. 를 뗌", "google.com", MicPermission.Pure.site("mobile.google.com"));
        eq("대문자는 소문자로", "naver.com", MicPermission.Pure.site("WWW.NAVER.COM"));
        eq("host가 null", "", MicPermission.Pure.site(null));
        eq("host가 빈 값", "", MicPermission.Pure.site(""));
        eq("www3. 는 www.가 아님", "www3.naver.com", MicPermission.Pure.site("www3.naver.com"));
        eq("그대로인 주소", "naver.com", MicPermission.Pure.site("naver.com"));

        // ---------------------------------------------------------------- 스킴
        eq("스킴 소문자로", "https", MicPermission.Pure.scheme("HTTPS"));
        eq("스킴 앞뒤 공백", "http", MicPermission.Pure.scheme(" http "));
        eq("스킴 null", "", MicPermission.Pure.scheme(null));

        // ---------------------------------------------------------------- 자동 허용 (구글·네이버, https만)
        eq("https google.com", true, MicPermission.Pure.trusted("https", "google.com"));
        eq("https www.google.com (www. 정규화 뒤)", true, MicPermission.Pure.trusted("https", "www.google.com"));
        eq("https google.co.kr", true, MicPermission.Pure.trusted("https", "google.co.kr"));
        eq("https m.google.co.kr", true, MicPermission.Pure.trusted("https", "m.google.co.kr"));
        eq("https google.co.uk", true, MicPermission.Pure.trusted("https", "google.co.uk"));
        eq("https naver.com", true, MicPermission.Pure.trusted("https", "naver.com"));
        eq("https map.naver.com", true, MicPermission.Pure.trusted("https", "map.naver.com"));
        eq("http google.com 은 자동 허용 아님 (1.0.129)", false, MicPermission.Pure.trusted("http", "google.com"));
        eq("http naver.com 은 자동 허용 아님 (1.0.129)", false, MicPermission.Pure.trusted("http", "naver.com"));
        eq("스킴이 비면 자동 허용 아님", false, MicPermission.Pure.trusted("", "google.com"));
        eq("google.com.가짜.com 은 아님", false, MicPermission.Pure.trusted("https", "google.com.evil.com"));
        eq("evilgoogle.com 은 아님", false, MicPermission.Pure.trusted("https", "evilgoogle.com"));
        eq("naver.com.evil.com 은 아님", false, MicPermission.Pure.trusted("https", "naver.com.evil.com"));
        eq("빈 사이트", false, MicPermission.Pure.trusted("https", ""));

        // ---------------------------------------------------------------- 기억한 사이트 (https만)
        eq("기억한 사이트 = 자동 허용", true, MicPermission.Pure.remembered("naver.com,map.naver.com", "map.naver.com", "https"));
        eq("목록에 없음", false, MicPermission.Pure.remembered("naver.com", "map.naver.com", "https"));
        eq("http 로 내려간 같은 사이트는 자동 허용 아님 (1.0.129)", false,
                MicPermission.Pure.remembered("naver.com", "naver.com", "http"));
        eq("부분 이름은 다른 사이트 (map.naver.com ≠ naver.com)", false,
                MicPermission.Pure.remembered("map.naver.com", "naver.com", "https"));
        eq("앞 사이트 목록에 겹쳐도 정확히", true, MicPermission.Pure.remembered("a.com,b.com", "b.com", "https"));
        eq("목록이 null", false, MicPermission.Pure.remembered(null, "a.com", "https"));
        eq("빈 사이트는 기억하지 않음", false, MicPermission.Pure.remembered("a.com", "", "https"));

        // ---------------------------------------------------------------- 허용 목록에 더하기
        eq("빈 목록이면 사이트 하나", "a.com", MicPermission.Pure.remember("", "a.com", "https"));
        eq("목록이 null이어도", "a.com", MicPermission.Pure.remember(null, "a.com", "https"));
        eq("뒤에 더함", "a.com,b.com", MicPermission.Pure.remember("a.com", "b.com", "https"));
        eq("이미 있으면 그대로", "a.com", MicPermission.Pure.remember("a.com", "a.com", "https"));
        eq("http 는 저장하지 않음 (1.0.129)", "a.com", MicPermission.Pure.remember("a.com", "b.com", "http"));
        eq("빈 사이트는 그대로", "a.com", MicPermission.Pure.remember("a.com", "", "https"));
        eq("정규화해서 저장 (www. 를 뗌)", "naver.com", MicPermission.Pure.remember("", "www.naver.com", "https"));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
