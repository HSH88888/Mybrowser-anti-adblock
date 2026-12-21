package com.hsh.mybrowser;

import android.view.View;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ⛶ 제어창의 <b>화질 알약</b> — 지금 영상이 몇 p로 재생되는지 보여 주고, 누르면 유튜브에서 자동/해상도를
 * 고를 수 있게 한다 (1.0.124, 사용자 요청 스크린샷 45572).
 *
 * <p>기능 파일 하나 = 이 파일 하나. `MainActivity` 변경 0줄 — {@link VideoControls}가 만들어 자기 제어창
 * 두 번째 줄(`row2`)에 넣고, 제어창이 뜰 때마다({@code showControls}) {@link #refresh()}로 글자를 맞춘다.
 * 화면 쪽 일은 전부 `assets/js/video_quality.js`가 한다(현재 해상도 읽기 `__mybQuality`, 고르기 `__mybQualitySet`).
 *
 * <p>동작:
 * <ul>
 *   <li>알약 글자 = 지금 실제 해상도(`1080p`·`720p`…, 모르면 `화질`) — `#movie_player.getPlaybackQualityLabel()`
 *       또는 `<video>.videoHeight`를 읽는다.</li>
 *   <li>누르면 **자동** + 유튜브가 알려 준 해상도 목록(`getAvailableQualityLevels()`)을 {@link PillMenu} 카드로
 *       띄우고, 고르면 `setPlaybackQualityRange`로 바꾼다 — 1.0.130부터 비율·배속 목록과 **같은 카드 하나**를 쓴다
 *       (3초 자동 숨김 멈춤·높이 제한·뒤로 가기 처리도그 곳 하나).</li>
 *   <li>유튜브가 아닌 사이트 영상은 바꿀 방법이 없으므로 <b>지금 해상도 안내만</b> 보여 준다.</li>
 * </ul>
 *
 * <p><b>앱의 '유튜브 화질' 자동 적용과 부딪히지 않게:</b> `yt_quality.js`는 `window.__mybQ`를 3초마다 다시 걸어
 * 고른 화질을 되돌린다 → `__mybQualitySet`이 `window.__mybQ = 0`으로 그 반복만 끈다(앱 설정 값은 그대로).
 */
final class VideoQuality {
    final MainActivity a;
    final VideoControls vc;

    VideoQuality(MainActivity a, VideoControls vc) {
        this.a = a;
        this.vc = vc;
    }

    /** 제어창 2줄의 화질 알약 (영상 있을 때만 보임 — `VideoControls.videoOnlyButtons`) */
    TextView pill;

    /** 마지막으로 읽은 화질 보고 ("유튜브여부|지금|id:이름,…") — 누를 때 카드를 바로 그리려고 */
    private String last = "";

    /** 제어창을 만들 때 한 번 — `VideoControls.pill()`과 같은 알약 모양을 쓴다(화면 전체가 같은 톤) */
    TextView build() {
        if (pill == null) {
            pill = vc.pill(Pure.DEFAULT_PILL);
            pill.setContentDescription("영상 화질");
            pill.setOnClickListener(v -> openPicker());
        }
        return pill;
    }

    /** 제어창이 뜰 때 지금 해상도를 알약 글자에 (showControls → 여기) */
    void refresh() {
        if (pill == null) return;
        a.web.evaluateJavascript(Js.VIDEO_QUALITY + "__mybQuality()", v -> {
            last = Pure.report(v);
            if (pill != null) pill.setText(Pure.pillLabel(last));
        });
    }

    /** 알약을 눌렀을 때 — 화질을 새로 읽고(지금 값이 맞게) 카드를 띄운다 */
    void openPicker() {
        if (pill == null) return;
        a.web.evaluateJavascript(Js.VIDEO_QUALITY + "__mybQuality()", v -> {
            last = Pure.report(v);
            if (pill != null) pill.setText(Pure.pillLabel(last));
            showChoices(last);
        });
    }

    private void showChoices(String report) {
        String now = Pure.currentLabel(report);
        String caption = now.isEmpty() ? "지금 화질을 읽지 못했어요" : "지금 " + now;
        if (Pure.isYouTube(report)) {
            // 유튜브 — 자동 + 지금 볼 수 있는 해상도들 (고르면 바로 바뀐다)
            final String[] ids = Pure.optionIds(report);
            final String[] names = Pure.optionNames(report);
            String checked = Pure.checkedId(report);
            int at = 0;
            for (int i = 0; i < ids.length; i++) if (ids[i].equals(checked)) at = i;
            vc.list.show("영상 화질", caption, names, at, i -> pick(ids[i], names[i]));
        } else {
            // 유튜브가 아닌 사이트 — 알려 주기만 (바꾸는 방법이 없다)
            vc.list.showInfo("영상 화질", caption, Pure.genericHint(now));
        }
    }

    /** 해상도를 골랐을 때 — 페이지 스크립트에 바꾸게 하고 알약 글자를 다시 읽는다 */
    private void pick(String id, String name) {
        a.web.evaluateJavascript(Js.VIDEO_QUALITY + "__mybQualitySet('" + id + "')", v -> {
            if ("true".equals(v)) a.toast("화질: " + name);
            else a.toast("이 영상은 화질을 바꿀 수 없어요 (유튜브 앱 화면에서만)");
            refresh();
        });
        vc.showControls();   // 고르는 동안 사라졌어도 3초 더 보이게
    }

    // ------------------------------------------------------------------ 안드로이드 없이 도는 판단

    /**
     * 화질 보고 해석·알약 글자 (tests/VideoQualityCheck.java가 일반 자바로 돌림).
     * ※ 안드로이드 클래스를 넣지 말 것 (CLAUDE.md 함정: ClassFormatError)
     */
    static final class Pure {
        private Pure() {
        }

        /** 화질을 못 읽었을 때 알약 글자 */
        static final String DEFAULT_PILL = "화질";
        /** 유튜브 목록 첫 줄 */
        static final String AUTO = "자동";

        /**
         * 유튜브 플레이어 API의 화질 레벨 id → 화면에 쓰는 이름.
         * (API 문서의 9단계 그대로: highres 4320p · hd2160 2160p … tiny 144p)
         */
        static final String[][] LEVELS = {
                {"highres", "4320p"}, {"hd2160", "2160p"}, {"hd1440", "1440p"}, {"hd1080", "1080p"},
                {"hd720", "720p"}, {"large", "480p"}, {"medium", "360p"}, {"small", "240p"}, {"tiny", "144p"}
        };

        private static final Pattern HEIGHT = Pattern.compile("(\\d{3,4})");

        /**
         * evaluateJavascript의 결과를 보고 문자열로. JS가 문자열을 돌려주면 앞뒤에 따옴표가 붙어 오고
         * (예: {@code "\"1|1080p60|hd1080:1080p\""}), 스크립트가 없거나 실패하면 {@code null}/빈 값이 온다.
         */
        static String report(String raw) {
            if (raw == null) return "";
            String s = raw.trim();
            if (s.isEmpty() || "null".equals(s) || "undefined".equals(s)) return "";
            if (s.length() >= 2 && s.charAt(0) == '"' && s.charAt(s.length() - 1) == '"') {
                s = s.substring(1, s.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
            }
            return s;
        }

        /** 보고의 한 칸 (0 = 유튜브 여부, 1 = 지금 화질, 2 = 목록 "id:이름,id:이름") */
        static String field(String report, int i) {
            if (report == null) return "";
            String[] p = report.split("\\|", -1);
            return i < p.length ? p[i].trim() : "";
        }

        /** 유튜브 플레이어를 찾았는가 ("1|…") — 화질을 고를 수 있는 곳 */
        static boolean isYouTube(String report) {
            return "1".equals(field(report, 0));
        }

        /**
         * 해상도 글자를 알약용 짧은 이름으로: {@code "1080p60"}·{@code "Auto (1080p)"}·{@code "hd1080"} → {@code "1080p"},
         * 숫자가 없고 자동이면 {@code "자동"}, 그 밖에는 빈 값.
         */
        static String shortOf(String label) {
            if (label == null) return "";
            String s = label.trim();
            if (s.isEmpty()) return "";
            Matcher m = HEIGHT.matcher(s);
            if (m.find()) return m.group(1) + "p";
            String low = s.toLowerCase(Locale.ROOT);
            if (low.contains("auto") || low.contains("자동")) return AUTO;
            return "";
        }

        /** 지금 재생 중인 해상도 ("1080p") — 못 읽었으면 빈 값 */
        static String currentLabel(String report) {
            return shortOf(field(report, 1));
        }

        /** 알약 글자 — 지금 해상도, 모르면 "화질" */
        static String pillLabel(String report) {
            String now = currentLabel(report);
            return now.isEmpty() ? DEFAULT_PILL : now;
        }

        /** 레벨 id → 이름 ("hd1080" → "1080p", "auto" → "자동", 모르는 id는 그대로) */
        static String nameOf(String id) {
            if (id == null) return "";
            if ("auto".equals(id)) return AUTO;
            for (String[] lv : LEVELS) if (lv[0].equals(id)) return lv[1];
            return id;
        }

        /** 고를 수 있는 항목의 id — 첫 칸은 언제나 "자동" */
        static String[] optionIds(String report) {
            List<String> ids = new ArrayList<>();
            ids.add("auto");
            for (String pair : field(report, 2).split(",")) {
                int c = pair.indexOf(':');
                if (c <= 0) continue;
                String id = pair.substring(0, c).trim();
                if (!id.isEmpty() && !ids.contains(id)) ids.add(id);
            }
            return ids.toArray(new String[0]);
        }

        /** 고를 수 있는 항목의 이름 — optionIds와 같은 순서 */
        static String[] optionNames(String report) {
            String[] ids = optionIds(report);
            String[] names = new String[ids.length];
            for (int i = 0; i < ids.length; i++) names[i] = nameOf(ids[i]);
            return names;
        }

        /**
         * 지금 화질과 같은 항목의 id (✓ 표시용). 지금 해상도를 못 읽었으면 빈 값 —
         * 자동인지 아닌지는 플레이어 API가 알려 주지 않으므로 "자동"에는 표시하지 않는다.
         */
        static String checkedId(String report) {
            String now = currentLabel(report);
            if (now.isEmpty() || AUTO.equals(now)) return "";
            for (String id : optionIds(report)) {
                if (now.equals(nameOf(id))) return id;
            }
            return "";
        }

        /** 유튜브가 아닌 사이트의 안내 글 */
        static String genericHint(String now) {
            String head = now == null || now.isEmpty()
                    ? "지금 재생 중인 영상을 찾지 못했어요."
                    : "이 영상은 지금 " + now + " 화질로 재생 중이에요.";
            return head + "\n화질은 유튜브에서만 고를 수 있어요.";
        }

        /** 카드 목록 글자 한 줄 (이름이 비면 id 그대로) — 지금은 이름을 그대로 쓴다 */
        static String rowText(String name) {
            return name == null || name.isEmpty() ? "—" : name;
        }

        /** 알약에 넣어도 폴드 전면(344dp) 2줄을 넘치지 않는 길이인지 ("1080p"·"자동"은 5자 이하) */
        static boolean fits(String text) {
            return text != null && !text.isEmpty() && text.length() <= 5;
        }
    }
}
