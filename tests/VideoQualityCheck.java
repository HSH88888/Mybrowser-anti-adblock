package com.hsh.mybrowser;

/**
 * ⛶ 제어창 화질 알약의 순수 판단 확인 — 안드로이드 없이 돎.
 *
 * <p>1.0.124 (사용자 요청 스크린샷 45572): 제어창 2줄에 지금 영상의 해상도(`1080p`)를 보여 주고, 누르면
 * 유튜브에서 자동/해상도를 고를 수 있게 한다. 페이지 스크립트(`assets/js/video_quality.js`)가
 * `"유튜브여부|지금 화질|id:이름,id:이름"` 한 줄로 보고하면 {@link VideoQuality.Pure}가 알약 글자·목록·✓를 정한다.
 *
 * <p>실행: bash tools/check_compile.sh
 */
public class VideoQualityCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) {
            if (b.length() > 0) b.append(",");
            b.append(s);
        }
        return b.toString();
    }

    public static void main(String[] args) {
        System.out.println("⛶ 제어창 화질 알약 (1.0.124) — VideoQuality.Pure");

        // ---- 페이지 보고 읽기 (evaluateJavascript는 JS 문자열을 따옴표째 돌려준다)
        eq("JS 문자열의 앞뒤 따옴표를 벗김", "1|1080p60|hd1080:1080p",
                VideoQuality.Pure.report("\"1|1080p60|hd1080:1080p\""));
        eq("스크립트가 없어 null이 오면 빈 보고", "", VideoQuality.Pure.report("null"));
        eq("undefined도 빈 보고", "", VideoQuality.Pure.report("undefined"));
        eq("빈 값", "", VideoQuality.Pure.report(""));
        eq("null 입력", "", VideoQuality.Pure.report(null));
        eq("따옴표 안의 이스케이프를 풀어 놓음", "0|720p|", VideoQuality.Pure.report("\"0|720p|\""));
        eq("보고의 칸이 모자라도 터지지 않음", "", VideoQuality.Pure.field("1|1080p", 2));
        eq("보고가 비면 칸도 빔", "", VideoQuality.Pure.field("", 1));

        // ---- 유튜브인가 (화질을 고를 수 있는 곳인가)
        eq("유튜브 플레이어를 찾음 = 1", true, VideoQuality.Pure.isYouTube("1|1080p|hd1080:1080p"));
        eq("일반 사이트 영상 = 0", false, VideoQuality.Pure.isYouTube("0|720p|"));
        eq("보고 없음", false, VideoQuality.Pure.isYouTube(""));

        // ---- 해상도 글자 → 알약용 짧은 이름
        eq("1080p60 → 1080p", "1080p", VideoQuality.Pure.shortOf("1080p60"));
        eq("유튜브 자동 표시 'Auto (1080p)' → 1080p", "1080p", VideoQuality.Pure.shortOf("Auto (1080p)"));
        eq("레벨 hd1080 → 1080p", "1080p", VideoQuality.Pure.shortOf("hd1080"));
        eq("2160p60 → 2160p", "2160p", VideoQuality.Pure.shortOf("2160p60"));
        eq("720p 그대로", "720p", VideoQuality.Pure.shortOf("720p"));
        eq("자동", "자동", VideoQuality.Pure.shortOf("자동"));
        eq("Auto", "자동", VideoQuality.Pure.shortOf("Auto"));
        eq("빈 글자", "", VideoQuality.Pure.shortOf(""));
        eq("null", "", VideoQuality.Pure.shortOf(null));

        // ---- 알약 글자 = 지금 실제 해상도
        eq("지금 1080p60 → 알약 '1080p'", "1080p", VideoQuality.Pure.pillLabel("1|1080p60|hd1080:1080p"));
        eq("일반 사이트 720p → 알약 '720p'", "720p", VideoQuality.Pure.pillLabel("0|720p|"));
        eq("못 읽으면 '화질'", "화질", VideoQuality.Pure.pillLabel("0||"));
        eq("보고가 없어도 '화질'", "화질", VideoQuality.Pure.pillLabel(""));
        eq("알약은 5자 이하만 (폴드 전면 344dp 2줄에 들어가게)",
                true, VideoQuality.Pure.fits(VideoQuality.Pure.pillLabel("1|1080p60|hd1080:1080p"))
                        && VideoQuality.Pure.fits(VideoQuality.Pure.DEFAULT_PILL)
                        && !VideoQuality.Pure.fits("2160p60"));

        // ---- 레벨 id → 이름
        eq("highres → 4320p", "4320p", VideoQuality.Pure.nameOf("highres"));
        eq("hd2160 → 2160p", "2160p", VideoQuality.Pure.nameOf("hd2160"));
        eq("hd1440 → 1440p", "1440p", VideoQuality.Pure.nameOf("hd1440"));
        eq("hd720 → 720p", "720p", VideoQuality.Pure.nameOf("hd720"));
        eq("large → 480p", "480p", VideoQuality.Pure.nameOf("large"));
        eq("medium → 360p", "360p", VideoQuality.Pure.nameOf("medium"));
        eq("small → 240p", "240p", VideoQuality.Pure.nameOf("small"));
        eq("tiny → 144p", "144p", VideoQuality.Pure.nameOf("tiny"));
        eq("auto → 자동", "자동", VideoQuality.Pure.nameOf("auto"));
        eq("모르는 id는 그대로", "weird", VideoQuality.Pure.nameOf("weird"));

        // ---- 고를 수 있는 목록 (첫 칸은 늘 '자동')
        String yt = "1|1080p60|hd1080:1080p,hd720:720p,large:480p";
        eq("id 목록 = 자동 + 유튜브가 준 순서", "auto,hd1080,hd720,large", join(VideoQuality.Pure.optionIds(yt)));
        eq("이름 목록 = 자동,1080p,720p,480p", "자동,1080p,720p,480p", join(VideoQuality.Pure.optionNames(yt)));
        eq("같은 id가 두 번 와도 한 번만", "auto,hd1080,hd720",
                join(VideoQuality.Pure.optionIds("1|1080p|hd1080:1080p,hd1080:1080p,hd720:720p")));
        eq("망가진 쌍은 건너뜀", "auto,hd1080",
                join(VideoQuality.Pure.optionIds("1|1080p|hd1080:1080p,망가짐,:콜론만")));
        eq("목록이 비면 자동 하나", "auto", join(VideoQuality.Pure.optionIds("1|1080p|")));
        eq("보고가 없어도 자동 하나", "auto", join(VideoQuality.Pure.optionIds("")));

        // ---- ✓ 표시 (지금 해상도와 같은 항목)
        eq("1080p로 재생 중이면 hd1080에 ✓", "hd1080", VideoQuality.Pure.checkedId(yt));
        eq("720p로 재생 중이면 hd720에 ✓", "hd720", VideoQuality.Pure.checkedId("1|720p|hd1080:1080p,hd720:720p"));
        eq("Auto (1080p) 표시도 1080p로 읽어 ✓", "hd1080",
                VideoQuality.Pure.checkedId("1|Auto (1080p)|hd1080:1080p,hd720:720p"));
        eq("지금 해상도를 못 읽으면 ✓ 없음", "", VideoQuality.Pure.checkedId("1||hd1080:1080p"));
        eq("목록에 없는 해상도면 ✓ 없음", "", VideoQuality.Pure.checkedId("1|1080p|hd720:720p"));
        eq("일반 사이트는 ✓ 없음", "", VideoQuality.Pure.checkedId("0|720p|"));

        // ---- 유튜브가 아닌 사이트 안내
        eq("일반 사이트 안내 — 지금 해상도 + 유튜브만",
                "이 영상은 지금 720p 화질로 재생 중이에요.\n화질은 유튜브에서만 고를 수 있어요.",
                VideoQuality.Pure.genericHint("720p"));
        eq("영상을 못 찾았을 때 안내",
                "지금 재생 중인 영상을 찾지 못했어요.\n화질은 유튜브에서만 고를 수 있어요.",
                VideoQuality.Pure.genericHint(""));
        eq("카드 한 줄 글자가 비면 —", "—", VideoQuality.Pure.rowText(""));
        eq("카드 한 줄 글자", "1080p", VideoQuality.Pure.rowText("1080p"));

        System.out.println(pass + "개 통과, " + fail + "개 실패");
        if (fail > 0) System.exit(1);
    }
}
