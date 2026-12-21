package com.hsh.mybrowser;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Arrays;

/**
 * 더보기 버전 줄 [업데이트 확인](UpdateChecker.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class UpdateCheckerCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static String parts(String v) {
        return Arrays.toString(UpdateChecker.Pure.versionParts(v));
    }

    public static void main(String[] args) {
        System.out.println("더보기 [업데이트 확인] (UpdateChecker.Pure)");

        // ---- update-list 주소·키 (versions.json 의 실제 mybrowser-anti-adblock 항목 — 광고 차단판)
        eq("업데이트 목록 주소", "https://raw.githubusercontent.com/HSH88888/update-list/main/versions.json",
                UpdateChecker.URL);
        eq("update-list 앱 키 id = mybrowser-anti-adblock", "mybrowser-anti-adblock", UpdateChecker.APP_ID);
        eq("패키지 com.hsh.mybrowser.adblock", "com.hsh.mybrowser.adblock", UpdateChecker.PACKAGE);
        eq("연결 제한 5초", 5000, UpdateChecker.CONNECT_TIMEOUT_MS);
        eq("읽기 제한 6초", 6000, UpdateChecker.READ_TIMEOUT_MS);
        eq("APK MIME", "application/vnd.android.package-archive", UpdateChecker.APK_MIME);

        // ---- 칩·카드 문구
        eq("칩 문구", "업데이트 확인", UpdateChecker.Pure.UPDATE_LABEL);
        eq("새 버전 카드 제목", "새 버전이 있어요", UpdateChecker.Pure.NEWER_TITLE);
        eq("최신 토스트", "최신 버전입니다 (2.0.85-ag)", UpdateChecker.Pure.latestMessage("2.0.85-ag"));
        eq("새 버전 요약", "새 버전 2.0.86-ag 이 나왔어요\n지금 설치된 버전: 2.0.85-ag",
                UpdateChecker.Pure.newerSummary("2.0.86-ag", "2.0.85-ag"));

        // ---- 점으로 나뉜 숫자 견주기
        eq("버전 조각: 2.0.85-ag → [2, 0, 85]", "[2, 0, 85]", parts("2.0.85-ag"));
        eq("버전 조각: v2.0.86 → [2, 0, 86]", "[2, 0, 86]", parts("v2.0.86"));
        eq("버전 조각: 2.1 → [2, 1]", "[2, 1]", parts("2.1"));
        eq("버전 조각: 빈 문자열 → []", "[]", parts(""));
        eq("버전 조각: null → []", "[]", parts(null));
        eq("버전 조각: 숫자 없음 → []", "[]", parts("abc"));

        eq("견주기: 2.0.86-ag > 2.0.85-ag", 1, UpdateChecker.Pure.compareVersion("2.0.86-ag", "2.0.85-ag"));
        eq("견주기: 2.0.85-ag < 2.0.86-ag", -1, UpdateChecker.Pure.compareVersion("2.0.85-ag", "2.0.86-ag"));
        eq("견주기: 2.0.85-ag == 2.0.85-ag", 0, UpdateChecker.Pure.compareVersion("2.0.85-ag", "2.0.85-ag"));
        eq("견주기: 2.0.85-ag == 2.0.85 (-ag 무시)", 0, UpdateChecker.Pure.compareVersion("2.0.85-ag", "2.0.85"));
        eq("견주기: v2.1 > 2.0.85", 1, UpdateChecker.Pure.compareVersion("v2.1", "2.0.85"));
        eq("견주기: 2.0.9 < 2.0.10 (숫자로)", -1, UpdateChecker.Pure.compareVersion("2.0.9", "2.0.10"));
        eq("견주기: 2.0 == 2.0.0", 0, UpdateChecker.Pure.compareVersion("2.0", "2.0.0"));
        eq("견주기: null < 1", -1, UpdateChecker.Pure.compareVersion(null, "1"));
        eq("견주기: 1 > null", 1, UpdateChecker.Pure.compareVersion("1", null));
        eq("견주기: null == null", 0, UpdateChecker.Pure.compareVersion(null, null));

        // ---- 새 버전 판정: version_code 우선, 없거나 같으면 버전 문자열
        eq("isNewer: 코드 86 > 85 → 새 버전", true, UpdateChecker.Pure.isNewer(86, 85, "2.0.86-ag", "2.0.85-ag"));
        eq("isNewer: 코드 85 == 85, 버전도 같음 → 최신", false,
                UpdateChecker.Pure.isNewer(85, 85, "2.0.85-ag", "2.0.85-ag"));
        eq("isNewer: 코드 84 < 85 → 최신", false, UpdateChecker.Pure.isNewer(84, 85, "2.0.84-ag", "2.0.85-ag"));
        eq("isNewer: 코드가 옛것(80)이면 버전 문자열이 높아도 최신 (코드 우선)", false,
                UpdateChecker.Pure.isNewer(80, 85, "9.0.0", "2.0.85-ag"));
        eq("isNewer: 코드가 같으면 버전 문자열로 판정(새 버전)", true,
                UpdateChecker.Pure.isNewer(85, 85, "2.0.86-ag", "2.0.85-ag"));
        eq("isNewer: 원격 코드 없음(0) → 버전 문자열로 새 버전", true,
                UpdateChecker.Pure.isNewer(0, 85, "2.0.86-ag", "2.0.85-ag"));
        eq("isNewer: 원격 코드 없음(0), 버전도 같음 → 최신", false,
                UpdateChecker.Pure.isNewer(0, 85, "2.0.85-ag", "2.0.85-ag"));
        eq("isNewer: 원격 코드 없음(0), 버전이 옛것 → 최신", false,
                UpdateChecker.Pure.isNewer(0, 85, "2.0.84-ag", "2.0.85-ag"));
        eq("isNewer: 지금 코드를 못 읽음(0) → 버전 문자열로 새 버전", true,
                UpdateChecker.Pure.isNewer(86, 0, "2.0.86-ag", "2.0.85-ag"));
        eq("isNewer: 지금 코드를 못 읽음(0), 버전이 같음 → 최신", false,
                UpdateChecker.Pure.isNewer(85, 0, "2.0.85-ag", "2.0.85-ag"));

        // ---- 까닭 말 (오프라인·시간 초과·HTTP 오류·형식 오류)
        eq("까닭: 인터넷 없음", "인터넷에 연결되어 있지 않은 것 같아요",
                UpdateChecker.Pure.reason(new UnknownHostException("github")));
        eq("까닭: 시간 초과", "서버 응답이 늦어요 (시간 초과)",
                UpdateChecker.Pure.reason(new SocketTimeoutException("timeout")));
        eq("까닭: HTTP 503", "업데이트 목록을 받지 못했어요 (HTTP 503)",
                UpdateChecker.Pure.reason(new IOException("HTTP 503")));
        eq("까닭: 연결 끊김", "인터넷 연결을 확인해 주세요",
                UpdateChecker.Pure.reason(new IOException("Connection reset")));
        eq("까닭: 메시지 없는 IOException", "인터넷 연결을 확인해 주세요",
                UpdateChecker.Pure.reason(new IOException()));
        eq("까닭: JSONException 이름 → 형식", "업데이트 목록 형식이 달라요",
                UpdateChecker.Pure.reason(new JSONException("bad json")));
        eq("까닭: 빈 메시지", "알 수 없는 이유", UpdateChecker.Pure.reason(new RuntimeException("  ")));
        eq("까닭: null", "알 수 없는 이유", UpdateChecker.Pure.reason(null));
        eq("까닭: 일반 메시지", "boom", UpdateChecker.Pure.reason(new RuntimeException("boom")));
        String longMsg = "12345678901234567890123456789012345678901234567890123456789012345";
        eq("까닭: 긴 메시지는 60자로 자름", longMsg.substring(0, 60),
                UpdateChecker.Pure.reason(new RuntimeException(longMsg)));

        // ---- 내려받을 파일 이름
        String apk = "https://github.com/HSH88888/update-list/releases/download/mybrowser-anti-2.0.85/MyBrowser-Anti-2.0.85.apk";
        eq("파일 이름: apk_url 끝 이름", "MyBrowser-Anti-2.0.85.apk",
                UpdateChecker.Pure.fileNameFor(apk, "2.0.85-ag"));
        eq("파일 이름: ?쿼리 무시", "MyBrowser-Anti-2.0.85.apk",
                UpdateChecker.Pure.fileNameFor(apk + "?raw=1", "2.0.85-ag"));
        eq("파일 이름: 주소 없음 → 버전으로", "MyBrowser-Anti-AdBlock-2.0.86-ag.apk",
                UpdateChecker.Pure.fileNameFor(null, "2.0.86-ag"));
        eq("파일 이름: .apk가 아님(릴리스 페이지) → 버전으로", "MyBrowser-Anti-AdBlock-2.0.85-ag.apk",
                UpdateChecker.Pure.fileNameFor("https://github.com/HSH88888/update-list/releases/tag/mybrowser-anti-2.0.85", "2.0.85-ag"));
        eq("파일 이름: 빈 주소·버전 → new", "MyBrowser-Anti-AdBlock-new.apk",
                UpdateChecker.Pure.fileNameFor("", ""));
        eq("파일 이름: .. 들어간 이름은 버림", "MyBrowser-Anti-AdBlock-2.0.85-ag.apk",
                UpdateChecker.Pure.fileNameFor("https://x/a/..apk", "2.0.85-ag"));

        if (fail > 0) {
            System.out.println(fail + "개 실패");
            System.exit(1);
        }
        System.out.println(pass + "/" + pass + " 통과");
    }

    /** android.jar의 org.json.JSONException은 껍데기(stub)라 — 같은 이름의 예외로 reason()의 이름 판정을 확인한다 */
    static final class JSONException extends Exception {
        JSONException(String m) {
            super(m);
        }
    }
}
