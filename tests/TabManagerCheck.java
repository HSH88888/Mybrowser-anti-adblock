package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;

/**
 * 단일 WebView 자동 누적 탭 목록 순수 로직 확인 (안드로이드 없이 실행).
 * 실행: bash tools/check_compile.sh
 */
public class TabManagerCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean good, String detail) {
        if (good) pass++;
        else fail++;
        System.out.println((good ? "  PASS " : "  FAIL ") + name + (good ? "" : "  → " + detail));
    }

    public static void main(String[] args) {
        System.out.println("자동 누적 창 목록 (TabManager.Pure)");

        eq("호스트 추출", "m.naver.com", TabManager.Pure.hostOf("https://m.naver.com/search?q=a"));
        eq("www 제거", "youtube.com", TabManager.Pure.hostOf("https://www.youtube.com/watch?v=1"));
        eq("홈 주소 호스트 비움", "", TabManager.Pure.hostOf(HomeUrl.HOME));

        // 사이트 묶음 키
        eq("유튜브 모바일/단축 통합", "youtube.com", TabManager.Pure.siteKey("https://m.youtube.com/watch?v=1"));
        eq("youtu.be 통합", "youtube.com", TabManager.Pure.siteKey("https://youtu.be/abc"));
        eq("인스타그램 통합", "instagram.com", TabManager.Pure.siteKey("https://www.instagram.com/reels/1"));
        eq("네이버 서브도메인 통합", "naver.com", TabManager.Pure.siteKey("https://m.search.naver.com/search.naver?query=hi"));
        eq("한국 2단계 도메인 유지", "etnews.co.kr", TabManager.Pure.siteKey("https://m.etnews.co.kr/news"));

        // 방문 사이트 자동 누적
        List<TabManager.Pure.Tab> visits = new ArrayList<>();
        int id1 = TabManager.Pure.recordVisit(visits, "https://m.youtube.com/watch?v=1", 1);
        eq("첫 방문 유튜브 추가", 1, visits.size());
        eq("홈으로 가도 유튜브 탭 보존", 0, TabManager.Pure.recordVisit(visits, HomeUrl.HOME, 2));
        eq("홈 이동 후에도 유튜브 유지", 1, visits.size());

        int id2 = TabManager.Pure.recordVisit(visits, "https://www.instagram.com/reels/1", 2);
        eq("인스타 방문 시 2개로 자동 누적", 2, visits.size());
        eq("최근 방문 인스타가 맨 앞", id2, visits.get(0).id);

        int id3 = TabManager.Pure.recordVisit(visits, "https://m.youtube.com/watch?v=2", 3);
        eq("유튜브 재방문 시 중복 추가 안 함", 2, visits.size());
        eq("기존 유튜브 탭 id 재사용", id1, id3);
        eq("유튜브 주소 최신화 + 맨 앞 이동", "https://m.youtube.com/watch?v=2", visits.get(0).url);

        eq("로그인 중간 페이지 제외", false, TabManager.Pure.isTrackableUrl("https://accounts.google.com/signin"));

        TabManager.Pure.Tab homeTab = new TabManager.Pure.Tab(1, "", HomeUrl.HOME, 0);
        eq("홈 탭 표시 이름", "홈 화면", TabManager.Pure.displayTitle(homeTab));
        TabManager.Pure.Tab siteTab = new TabManager.Pure.Tab(2, "네이버", "https://m.naver.com", 320);
        eq("제목 있는 탭 표시 이름", "네이버", TabManager.Pure.displayTitle(siteTab));

        // 최대 개수 제한 (가장 오래된 비활성 탭부터 정리)
        List<TabManager.Pure.Tab> list = new ArrayList<>();
        for (int i = 1; i <= 18; i++) {
            list.add(new TabManager.Pure.Tab(i, "T" + i, "https://site" + i + ".com", 0));
        }
        TabManager.Pure.trimOldest(list, 1);
        eq("최대 15개 유지", TabManager.Pure.MAX_TABS, list.size());
        eq("활성 탭 보존", true, TabManager.Pure.indexOfId(list, 1) >= 0);

        // 탭 닫기 후 다음 활성 탭 선택
        List<TabManager.Pure.Tab> two = new ArrayList<>();
        two.add(new TabManager.Pure.Tab(10, "A", "https://a.com", 0));
        two.add(new TabManager.Pure.Tab(20, "B", "https://b.com", 0));
        two.remove(0);
        eq("활성 탭 닫으면 다음 탭으로", 20, TabManager.Pure.nextActiveAfterClose(two, 0, 10, 10));
        two.remove(0);
        eq("마지막 탭 닫으면 0", 0, TabManager.Pure.nextActiveAfterClose(two, 0, 20, 20));

        // 화면 폭별 그리드 열 수
        eq("폴드 전면 344dp = 2열", 2, TabManager.Pure.gridCols(344));
        eq("폴드 펼친 세로 750dp = 3열", 3, TabManager.Pure.gridCols(750));
        eq("폴드 펼친 가로 860dp = 4열", 4, TabManager.Pure.gridCols(860));

        // ---- 탭 전환 스크롤 복원 — 탭 id + 전체 주소(쿼리·프래그먼트 포함)가 모두 같을 때만
        String naverA = "https://m.naver.com/search.naver?query=hi#top";
        TabManager.Pure.ScrollRestore same = new TabManager.Pure.ScrollRestore();
        same.request(7, naverA, 420);
        eq("복원 요청을 기억한다", true, same.pending());
        int runSame = same.schedule(7, naverA);
        ok("① 같은 탭·같은 전체 주소 → 예약된다", runSame > 0, "" + runSame);
        eq("① 220ms 뒤 저장한 위치로 복원", 420, same.apply(runSame, 7, naverA));
        eq("복원은 한 번만 — 같은 번호를 다시 쓰지 않는다", -1, same.apply(runSame, 7, naverA));

        TabManager.Pure.ScrollRestore redirect = new TabManager.Pure.ScrollRestore();
        redirect.request(3, "https://m.naver.com/search.naver?query=hi", 300);
        eq("② 같은 사이트의 다른 URL(쿼리 다름)로 리다이렉트 → 예약 안 함", 0,
                redirect.schedule(3, "https://m.naver.com/search.naver?query=bye"));
        eq("② 리다이렉트면 요청도 버린다", false, redirect.pending());

        TabManager.Pure.ScrollRestore frag = new TabManager.Pure.ScrollRestore();
        frag.request(4, "https://a.com/x#one", 100);
        eq("② 같은 경로·다른 프래그먼트도 복원 안 함", 0, frag.schedule(4, "https://a.com/x#two"));

        TabManager.Pure.ScrollRestore otherTab = new TabManager.Pure.ScrollRestore();
        otherTab.request(5, "https://b.com/y", 100);
        eq("② 다른 탭 id로는 복원 안 함", 0, otherTab.schedule(6, "https://b.com/y"));

        TabManager.Pure.ScrollRestore moved = new TabManager.Pure.ScrollRestore();
        moved.request(8, "https://e.com/p", 150);
        int runMoved = moved.schedule(8, "https://e.com/p");
        eq("② 지연 사이 같은 사이트의 다른 주소로 이동 → 적용 안 함", -1,
                moved.apply(runMoved, 8, "https://e.com/q"));

        TabManager.Pure.ScrollRestore switching = new TabManager.Pure.ScrollRestore();
        switching.request(11, "https://a.com/x", 500);
        int runA = switching.schedule(11, "https://a.com/x");
        switching.request(12, "https://b.com/y", 90);   // 220ms 안에 B 탭으로 전환
        eq("③ 그 사이 탭을 바꾸면 옛 A 콜백은 스크롤하지 않는다", -1,
                switching.apply(runA, 12, "https://b.com/y"));
        eq("③ A로 돌아와도 옛 콜백은 죽어 있다", -1, switching.apply(runA, 11, "https://a.com/x"));

        TabManager.Pure.ScrollRestore closing = new TabManager.Pure.ScrollRestore();
        closing.request(21, "https://c.com/", 700);
        int runC = closing.schedule(21, "https://c.com/");
        eq("닫을 탭에 걸린 예약을 찾아낸다", true, closing.targets(21));
        eq("다른 탭에는 걸려 있지 않다", false, closing.targets(22));
        closing.cancel();
        eq("③ 그 사이 탭을 닫으면 스크롤하지 않는다", -1, closing.apply(runC, 21, "https://c.com/"));

        // A→B→A: 첫 번째 A의 늦은 콜백은 죽고, 두 번째 A의 예약만 살아 있다
        TabManager.Pure.ScrollRestore back = new TabManager.Pure.ScrollRestore();
        back.request(31, "https://a.com/x", 111);
        int firstA = back.schedule(31, "https://a.com/x");
        back.request(32, "https://b.com/y", 222);
        back.schedule(32, "https://b.com/y");
        back.request(31, "https://a.com/x", 111);
        int secondA = back.schedule(31, "https://a.com/x");
        ok("A→B→A 두 번째 A는 새 번호", secondA > 0 && secondA != firstA, firstA + "/" + secondA);
        eq("A→B→A 첫 번째 A 콜백은 무시", -1, back.apply(firstA, 31, "https://a.com/x"));
        eq("A→B→A 두 번째 A만 복원", 111, back.apply(secondA, 31, "https://a.com/x"));

        // 요청이 없거나 y가 0이면 복원하지 않는다 (맨 위에서 시작)
        TabManager.Pure.ScrollRestore zero = new TabManager.Pure.ScrollRestore();
        zero.request(41, "https://d.com/", 0);
        eq("저장 위치 0이면 복원 요청 없음", 0, zero.schedule(41, "https://d.com/"));
        eq("요청 없이 부르면 아무것도 안 함", -1, zero.apply(1, 41, "https://d.com/"));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
