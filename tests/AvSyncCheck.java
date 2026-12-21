package com.hsh.mybrowser;

import java.util.Map;

/**
 * 🎧 싱크 조절(AvSync.Pure)의 출력 판단·키·맵 저장/읽기·기본값·안내 문구 확인 — 안드로이드 없이 돎.
 * 1.0.91: -500ms ~ +500ms 1ms 단위, 블루투스 기본 -300ms.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class AvSyncCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) {
        System.out.println("🎧 싱크 조절 (AvSync.Pure, -800 ~ +500ms 1ms 단위)");
        int A2DP = AvSync.Pure.A2DP, SPK = AvSync.Pure.SPEAKER;
        eq("범위 -800 ~ +500 (2.0.76 왼쪽만 넓힘)", "-800/500", AvSync.Pure.MIN + "/" + AvSync.Pure.MAX);
        eq("1ms 단위", 1, AvSync.Pure.STEP);
        eq("블루투스 기본값 -300", -300, AvSync.Pure.DEFAULT_BT);

        eq("A2DP는 블루투스", true, AvSync.Pure.isBluetooth(A2DP));
        eq("BLE 헤드셋은 블루투스", true, AvSync.Pure.isBluetooth(AvSync.Pure.BLE_HEADSET));
        eq("스피커는 블루투스 아님", false, AvSync.Pure.isBluetooth(SPK));
        eq("유선은 블루투스 아님", false, AvSync.Pure.isBluetooth(AvSync.Pure.WIRED_HEADPHONES));
        eq("블루투스 키 = 종류+이름 (기기마다)", "bt:8:Galaxy Buds3 Pro", AvSync.Pure.key(A2DP, " Galaxy Buds3 Pro "));
        eq("이름 없는 블루투스", "bt:8:?", AvSync.Pure.key(A2DP, null));
        eq("스피커 키", "speaker", AvSync.Pure.key(SPK, "SM-F966N"));
        eq("유선 이어폰·헤드폰은 같은 키", AvSync.Pure.key(AvSync.Pure.WIRED_HEADSET, "a"), AvSync.Pure.key(AvSync.Pure.WIRED_HEADPHONES, "b"));
        eq("bt: 키 판단", true, AvSync.Pure.isBtKey(AvSync.Pure.key(A2DP, "x")));
        eq("speaker는 bt: 키 아님", false, AvSync.Pure.isBtKey("speaker"));
        eq("보이는 이름 (블루투스)", "Galaxy Buds3 Pro (블루투스)", AvSync.Pure.label(A2DP, "Galaxy Buds3 Pro"));
        eq("보이는 이름 (스피커)", "폰 스피커", AvSync.Pure.label(SPK, ""));

        // 1ms 단위 그대로 (반올림 없음)
        eq("1ms 그대로", 1, AvSync.Pure.clamp(1));
        eq("307ms도 그대로 (10ms 반올림 없음)", 307, AvSync.Pure.clamp(307));
        eq("음수도 그대로", -300, AvSync.Pure.clamp(-300));
        eq("-500 그대로 (예전 끝값)", -500, AvSync.Pure.clamp(-500));
        eq("-800 그대로 (새 끝값)", -800, AvSync.Pure.clamp(-800));
        eq("최소보다 작으면 -800", -800, AvSync.Pure.clamp(-801));
        eq("최대 500", 500, AvSync.Pure.clamp(5000));
        eq("0은 0", 0, AvSync.Pure.clamp(0));

        String buds = AvSync.Pure.key(A2DP, "Galaxy Buds3 Pro"), car = AvSync.Pure.key(A2DP, "Car Kit");
        Map<String, Integer> m = AvSync.Pure.parse(null);
        eq("저장 안 했으면 스피커는 0", 0, AvSync.Pure.valueFor(m, "speaker"));
        eq("저장 안 했으면 유선은 0", 0, AvSync.Pure.valueFor(m, "wired"));
        eq("저장 안 했으면 USB는 0", 0, AvSync.Pure.valueFor(m, "usb"));
        eq("저장 안 했으면 처음 보는 블루투스는 기본 -300", -300, AvSync.Pure.valueFor(m, buds));
        eq("key가 null이면 0", 0, AvSync.Pure.valueFor(m, null));

        m = AvSync.Pure.withValue(m, buds, 300);
        eq("이어폰 값 저장", 300, AvSync.Pure.valueFor(m, buds));
        eq("이어폰 값을 바꿔도 스피커는 0 그대로", 0, AvSync.Pure.valueFor(m, "speaker"));
        eq("처음 보는 블루투스 기기(차량)는 기본 -300", -300, AvSync.Pure.valueFor(m, car));
        eq("마지막 블루투스 값은 참고로 기억", 300, m.get(AvSync.Pure.LAST_BT));
        m = AvSync.Pure.withValue(m, "speaker", 40);
        eq("스피커 값을 바꿔도 이어폰 값 그대로", 300, AvSync.Pure.valueFor(m, buds));
        eq("스피커 값은 마지막 블루투스 값에 안 들어감", 300, m.get(AvSync.Pure.LAST_BT));

        // 음수 저장·복원 (1.0.91)
        Map<String, Integer> neg = AvSync.Pure.withValue(m, buds, -300);
        eq("음수 값 저장 (소리 앞당기기)", -300, AvSync.Pure.valueFor(neg, buds));
        eq("음수도 마지막 블루투스 값에", -300, neg.get(AvSync.Pure.LAST_BT));
        eq("음수 저장 글 → 다시 읽기", -300, AvSync.Pure.valueFor(AvSync.Pure.parse(AvSync.Pure.format(neg)), buds));
        eq("음수 그대로 저장 글", -300, AvSync.Pure.parse("{\"bt:8:Buds\":-300}").get("bt:8:Buds"));
        eq("음수 소수 저장 글도 범위 안 정수", -250, AvSync.Pure.parse("{\"speaker\":-250}").get("speaker"));
        eq("-1ms도 저장·복원", -1, AvSync.Pure.valueFor(AvSync.Pure.parse(AvSync.Pure.format(
                AvSync.Pure.withValue(m, "wired", -1))), "wired"));
        eq("+1ms도 저장·복원", 1, AvSync.Pure.valueFor(AvSync.Pure.parse(AvSync.Pure.format(
                AvSync.Pure.withValue(m, "wired", 1))), "wired"));

        // 사용자가 직접 저장한 값(0 포함)이 기본값보다 우선
        Map<String, Integer> savedZero = AvSync.Pure.withValue(AvSync.Pure.parse(null), buds, 0);
        eq("블루투스에 0을 저장하면 0 (기본 -300 아님)", 0, AvSync.Pure.valueFor(savedZero, buds));
        eq("0을 저장하면 키가 있음", true, savedZero.containsKey(buds));
        eq("0을 저장해도 다른 블루투스 기기는 기본 -300", -300, AvSync.Pure.valueFor(savedZero, car));
        eq("블루투스에 -120 저장하면 -120", -120, AvSync.Pure.valueFor(
                AvSync.Pure.withValue(AvSync.Pure.parse(null), buds, -120), buds));
        eq("스피커는 저장 전에도 저장 뒤에도 0", 0, AvSync.Pure.valueFor(
                AvSync.Pure.withValue(AvSync.Pure.parse(null), "speaker", 0), "speaker"));

        String s = AvSync.Pure.format(m);
        Map<String, Integer> back = AvSync.Pure.parse(s);
        eq("저장 글 → 다시 읽기 (이어폰)", 300, AvSync.Pure.valueFor(back, buds));
        eq("저장 글 → 다시 읽기 (스피커)", 40, AvSync.Pure.valueFor(back, "speaker"));
        Map<String, Integer> q = AvSync.Pure.parse(AvSync.Pure.format(AvSync.Pure.withValue(back, AvSync.Pure.key(A2DP, "My \"Buds\" \\ 2"), 120)));
        eq("이름에 따옴표·역슬래시가 있어도", 120, AvSync.Pure.valueFor(q, AvSync.Pure.key(A2DP, "My \"Buds\" \\ 2")));
        eq("망가진 저장값 → 빈 맵(모두 0/-300)", 0, AvSync.Pure.parse("{\"speaker\":abc}").size());
        eq("JSON 아님 → 빈 맵", 0, AvSync.Pure.parse("hello").size());
        eq("범위 밖 저장값은 잘라 읽음 (위)", 500, AvSync.Pure.valueFor(AvSync.Pure.parse("{\"speaker\":9999}"), "speaker"));
        eq("범위 밖 저장값은 잘라 읽음 (아래)", -800, AvSync.Pure.valueFor(AvSync.Pure.parse("{\"speaker\":-9999}"), "speaker"));
        eq("옛 1.0.90 값(800·310)도 읽힘", "500/310", AvSync.Pure.valueFor(
                AvSync.Pure.parse("{\"speaker\":800}"), "speaker") + "/"
                + AvSync.Pure.valueFor(AvSync.Pure.parse("{\"speaker\":310}"), "speaker"));

        // 방향 안내 문구 (UI와 같은 글 — 2.0.81 부호 대신 방향 말로)
        eq("안내: 음성 앞서게", "영상보다 음성을 300ms 앞서게", AvSync.Pure.describe(-300));
        eq("안내: 그대로", "영상과 음성 그대로 (0ms)", AvSync.Pure.describe(0));
        eq("안내: 음성 뒤로", "영상보다 음성을 120ms 뒤로", AvSync.Pure.describe(120));
        eq("안내: 1ms 뒤로", "영상보다 음성을 1ms 뒤로", AvSync.Pure.describe(1));
        eq("안내: 1ms 앞서게", "영상보다 음성을 1ms 앞서게", AvSync.Pure.describe(-1));
        eq("저장 알림 문구 (음성 앞섬)", "음성 300ms 앞섬", AvSync.Pure.summary(-300));
        eq("저장 알림 문구 (음성 뒤로)", "음성 120ms 뒤로", AvSync.Pure.summary(120));
        eq("저장 알림 문구 (보정 안 함)", "보정 안 함", AvSync.Pure.summary(0));
        eq("칸 아래 작은 글씨 (음성 앞섬)", "300ms 앞섬", AvSync.Pure.shortLabel(-300));
        eq("칸 아래 작은 글씨 (음성 뒤로)", "120ms 뒤로", AvSync.Pure.shortLabel(120));
        eq("칸 아래 작은 글씨 (보정 안 함)", "보정 안 함", AvSync.Pure.shortLabel(0));
        eq("화면 문구에 부호 없음", true,
                AvSync.Pure.describe(-300).indexOf('-') < 0 && AvSync.Pure.describe(120).indexOf('+') < 0
                        && AvSync.Pure.summary(-300).indexOf('-') < 0 && AvSync.Pure.summary(120).indexOf('+') < 0
                        && AvSync.Pure.shortLabel(-300).indexOf('-') < 0 && AvSync.Pure.shortLabel(120).indexOf('+') < 0);

        // 싱크 보정 사용 ON/OFF (기본 꺼짐)
        eq("싱크 보정 기본값은 꺼짐", false, AvSync.Pure.ON_BY_DEFAULT);
        eq("꺼져 있으면 블루투스 기본 -300도 안 넣음", 0, AvSync.Pure.applied(false, -300));
        eq("꺼져 있으면 저장값(120)도 안 넣음", 0, AvSync.Pure.applied(false, 120));
        eq("켜면 음수 값 그대로", -300, AvSync.Pure.applied(true, -300));
        eq("켜면 양수 값 그대로", 120, AvSync.Pure.applied(true, 120));
        eq("켜져 있어도 0은 0 (아무것도 안 함)", 0, AvSync.Pure.applied(true, 0));
        eq("켜면 범위로 자름", 500, AvSync.Pure.applied(true, 9999));
        eq("켜면 범위로 자름 (아래)", -800, AvSync.Pure.applied(true, -9999));
        eq("메뉴 제목: 꺼짐", "🎧 싱크 조절 (꺼짐)",
                AvSync.Pure.menuTitle(false, "Galaxy Buds3 Pro (블루투스)", 0));
        eq("메뉴 제목: 켜짐 (블루투스 300ms 앞섬)", "🎧 싱크 조절 (Galaxy Buds3 Pro (블루투스): 음성 300ms 앞섬)",
                AvSync.Pure.menuTitle(true, "Galaxy Buds3 Pro (블루투스)", -300));
        eq("메뉴 제목: 켜짐 (음성 120ms 뒤로)", "🎧 싱크 조절 (폰 스피커: 음성 120ms 뒤로)",
                AvSync.Pure.menuTitle(true, "폰 스피커", 120));
        eq("메뉴 제목: 켜짐 (폰 스피커 0 = 보정 안 함)", "🎧 싱크 조절 (폰 스피커: 보정 안 함)",
                AvSync.Pure.menuTitle(true, "폰 스피커", 0));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
