package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;

/**
 * 주소창 즐겨찾기 드롭다운(AddressShortcutDrop.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class AddressShortcutDropCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static ShortcutFolderStore.Pure.Item site(String name, String url, String folder) {
        return new ShortcutFolderStore.Pure.Item(name, url, folder, false);
    }

    static ShortcutFolderStore.Pure.Item dir(String name) {
        return new ShortcutFolderStore.Pure.Item(name, "", "", true);
    }

    static List<ShortcutFolderStore.Pure.Item> list(ShortcutFolderStore.Pure.Item... items) {
        List<ShortcutFolderStore.Pure.Item> out = new ArrayList<>();
        for (ShortcutFolderStore.Pure.Item i : items) out.add(i);
        return out;
    }

    static String names(List<ShortcutFolderStore.Pure.Item> items) {
        StringBuilder sb = new StringBuilder();
        for (ShortcutFolderStore.Pure.Item i : items) {
            if (sb.length() > 0) sb.append(',');
            sb.append(i.dir ? "[" + i.name + "]" : i.name);
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        System.out.println("주소창 즐겨찾기 드롭다운 (AddressShortcutDrop.Pure)");

        // ---- 열 수: 폰 세로 4~5열, 넓은 화면(600dp 이상) 6~8열
        eq("열: 320dp(좁은 폰) 4열", 4, AddressShortcutDrop.Pure.columns(320));
        eq("열: 344dp(폴드 커버) 4열", 4, AddressShortcutDrop.Pure.columns(344));
        eq("열: 360dp 5열", 5, AddressShortcutDrop.Pure.columns(360));
        eq("열: 411dp(폰 세로) 5열", 5, AddressShortcutDrop.Pure.columns(411));
        eq("열: 599dp 5열", 5, AddressShortcutDrop.Pure.columns(599));
        eq("열: 600dp(넓은 화면) 6열", 6, AddressShortcutDrop.Pure.columns(600));
        eq("열: 779dp 6열", 6, AddressShortcutDrop.Pure.columns(779));
        eq("열: 780dp 7열", 7, AddressShortcutDrop.Pure.columns(780));
        eq("열: 959dp 7열", 7, AddressShortcutDrop.Pure.columns(959));
        eq("열: 960dp 8열", 8, AddressShortcutDrop.Pure.columns(960));
        eq("열: 1200dp(폴드 펼침 가로) 8열", 8, AddressShortcutDrop.Pure.columns(1200));
        for (int w = 240; w <= 1400; w += 7) {
            int c = AddressShortcutDrop.Pure.columns(w);
            boolean ok = w >= 600 ? (c >= 6 && c <= 8) : (c == 4 || c == 5);
            if (!ok) {
                eq("열 범위(폭 " + w + "dp)", "4~5 또는 6~8", c);
                break;
            }
        }
        eq("열 범위: 모든 폭에서 4~5(폰)·6~8(넓은 화면)", true, true);

        // ---- 높이 제한: 화면 가용 높이의 62~70% (66%)
        int r1 = AddressShortcutDrop.Pure.maxPanelHeight(2000);
        eq("최대 높이: 2000px → 1320px(66%)", 1320, r1);
        float ratio = AddressShortcutDrop.Pure.MAX_PANEL_FRACTION;
        eq("최대 높이 비율이 62~70% 안", true, ratio >= 0.62f && ratio <= 0.70f);
        eq("최대 높이: 0 이하면 0", 0, AddressShortcutDrop.Pure.maxPanelHeight(0));
        eq("최대 높이: 음수도 0", 0, AddressShortcutDrop.Pure.maxPanelHeight(-50));

        // ---- 격자 높이: 내용만큼, 최대를 넘으면 최대로 (그 안에서 스크롤) — 2.0.83: 위아래 패딩 포함
        eq("격자 높이: 0개 → 0", 0, AddressShortcutDrop.Pure.gridHeight(0, 5, 100, 4, 2, 800));
        eq("격자 높이: 1개(5열) → 1줄 + 위아래 패딩", 104, AddressShortcutDrop.Pure.gridHeight(1, 5, 100, 4, 2, 800));
        eq("격자 높이: 10개(5열) → 2줄 + 줄 사이 간격 + 위아래 패딩", 208,
                AddressShortcutDrop.Pure.gridHeight(10, 5, 100, 4, 2, 800));
        eq("격자 높이: 11개(5열) → 3줄", 312, AddressShortcutDrop.Pure.gridHeight(11, 5, 100, 4, 2, 800));
        eq("격자 높이: 1,000개(5열) → 최대에서 멈춤(스크롤)", 800,
                AddressShortcutDrop.Pure.gridHeight(1000, 5, 100, 4, 2, 800));
        eq("격자 높이: 열이 0이어도 1열로 계산", 104, AddressShortcutDrop.Pure.gridHeight(1, 0, 100, 4, 2, 800));
        eq("격자 높이: 넓은 화면 8열이면 줄이 적다", 208,
                AddressShortcutDrop.Pure.gridHeight(16, 8, 100, 4, 2, 800));

        // ---- 2.0.83: 즐겨찾기 15개(5열×3줄) 마지막 줄 두 줄 제목이 잘리지 않게
        eq("2.0.83: 칸 높이 104dp 이상", true, AddressShortcutDrop.ROW_H_DP >= 104);
        eq("2.0.83: 칸 내용(위 8 + 아이콘 46 + 간격 5 + 이름 32 + 아래 4)이 칸 높이 안에", true,
                8 + AddressShortcutDrop.ICON_DP + 5 + AddressShortcutDrop.NAME_H_DP + 4
                        <= AddressShortcutDrop.ROW_H_DP);
        eq("2.0.83: 15개(5열) 3줄 높이 = 세 줄 + 간격 2개 + 위아래 패딩",
                3 * 104 + 2 * 4 + 2 * 2,
                AddressShortcutDrop.Pure.gridHeight(15, 5, 104, 4, 2, 2000));
        eq("2.0.83: 격자 높이는 마지막 칸 아래 패딩까지 넣어 여유가 있다", true,
                AddressShortcutDrop.Pure.gridHeight(15, 5, 104, 4, 2, 2000)
                        >= 3 * 104 + 2 * 4 + 2 * 2);

        // ---- 2.0.83: 격자 그대로 편집 모드 — 제목·버튼 글자
        eq("편집: 평소 제목", "즐겨찾기", AddressShortcutDrop.Pure.titleText(false, false, "", false));
        eq("편집: 편집 중 제목", "즐겨찾기 편집", AddressShortcutDrop.Pure.titleText(false, false, "", true));
        eq("편집: 폴더 안 편집 중 제목", "읽을거리 · 편집",
                AddressShortcutDrop.Pure.titleText(false, true, "읽을거리", true));
        eq("편집: 폴더 안 평소 제목", "읽을거리", AddressShortcutDrop.Pure.titleText(false, true, "읽을거리", false));
        eq("편집: 검색 중 제목은 그대로", "검색 결과",
                AddressShortcutDrop.Pure.titleText(true, false, "", true));
        eq("편집: 평소 버튼 글자", "편집", AddressShortcutDrop.Pure.editLabel(false));
        eq("편집: 편집 중 버튼 글자", "완료", AddressShortcutDrop.Pure.editLabel(true));

        // ---- 검색어 판단: 포커스 직후 원래 글자 그대로면 전체(URL 전체 선택)
        eq("검색어: 원래 URL 그대로 → 전체", "", AddressShortcutDrop.Pure.queryFor("https://naver.com", "https://naver.com"));
        eq("검색어: 바뀌면 그 글자", "네이버", AddressShortcutDrop.Pure.queryFor("https://naver.com", "네이버"));
        eq("검색어: 홈(빈 글자)에서 입력", "유", AddressShortcutDrop.Pure.queryFor("", "유"));
        eq("검색어: 홈에서 지우면 전체", "", AddressShortcutDrop.Pure.queryFor("", ""));
        eq("검색어: 앞뒤 공백 무시", "쿠팡", AddressShortcutDrop.Pure.queryFor("", "  쿠팡  "));
        eq("검색어: null 안전", "", AddressShortcutDrop.Pure.queryFor(null, null));

        // ---- 필터 매칭
        ShortcutFolderStore.Pure.Item naver = site("네이버", "https://m.naver.com", "");
        eq("매칭: 이름(한글)", true, AddressShortcutDrop.Pure.matches(naver, "네이"));
        eq("매칭: 호스트", true, AddressShortcutDrop.Pure.matches(naver, "NAVER"));
        eq("매칭: 주소 전체", true, AddressShortcutDrop.Pure.matches(naver, "m.naver.com"));
        eq("매칭: 안 맞음", false, AddressShortcutDrop.Pure.matches(naver, "쿠팡"));
        eq("매칭: 빈 검색어는 모두", true, AddressShortcutDrop.Pure.matches(naver, "  "));

        // ---- 보여 줄 목록: 홈 타일(바로가기+폴더) / 폴더 안 / 검색은 폴더 안까지
        List<ShortcutFolderStore.Pure.Item> all = list(
                dir("읽을거리"),
                site("네이버", "https://m.naver.com", ""),
                site("GitHub", "https://github.com", "읽을거리"),
                dir("쇼핑"),
                site("쿠팡", "https://m.coupang.com", "쇼핑"));
        eq("보기: 홈 타일 = 바로가기 + 폴더", "[읽을거리],네이버,[쇼핑]",
                names(AddressShortcutDrop.Pure.view(all, "", "")));
        eq("보기: 폴더 안", "GitHub", names(AddressShortcutDrop.Pure.view(all, "읽을거리", "")));
        eq("보기: 다른 폴더 안", "쿠팡", names(AddressShortcutDrop.Pure.view(all, "쇼핑", "")));
        eq("보기: 없는 폴더는 빈 목록", 0, AddressShortcutDrop.Pure.view(all, "없는폴더", "").size());
        eq("보기: 검색은 폴더 안까지 — 'git'", "GitHub",
                names(AddressShortcutDrop.Pure.view(all, "", "git")));
        eq("보기: 검색은 폴더 안까지 — '쿠팡'", "쿠팡",
                names(AddressShortcutDrop.Pure.view(all, "", "쿠팡")));
        eq("보기: 검색 중 폴더 타일은 뺀다", false, names(AddressShortcutDrop.Pure.view(all, "", "읽을")).contains("["));
        eq("보기: 매칭 0개면 빈 목록(패널 숨김 판단)", 0,
                AddressShortcutDrop.Pure.view(all, "", "아무것도없는검색어").size());
        eq("보기: null 목록 안전", 0, AddressShortcutDrop.Pure.view(null, "", "").size());

        // ---- 1,000개 이상(1,200개) 무제한 수용
        List<ShortcutFolderStore.Pure.Item> many = new ArrayList<>();
        many.add(dir("폴더A"));
        many.add(dir("폴더B"));
        for (int i = 0; i < 1200; i++) {
            String folder = i % 3 == 0 ? "폴더A" : i % 3 == 1 ? "폴더B" : "";
            many.add(site("사이트 " + i, "https://site" + i + ".example.com/p", folder));
        }
        List<ShortcutFolderStore.Pure.Item> cleaned = ShortcutFolderStore.Pure.clean(many);
        eq("1,200개: clean이 하나도 버리지 않음", 1202, cleaned.size());
        eq("1,200개: 홈 타일(폴더 포함) 모두 보임", 2 + 400,
                AddressShortcutDrop.Pure.view(cleaned, "", "").size());
        eq("1,200개: 폴더A 안", 400, AddressShortcutDrop.Pure.view(cleaned, "폴더A", "").size());
        eq("1,200개: 전체 검색 '사이트 1199' → 1개", "사이트 1199",
                names(AddressShortcutDrop.Pure.view(cleaned, "", "사이트 1199")));
        eq("1,200개: 넓은 검색 'example.com' → 1,200개 모두", 1200,
                AddressShortcutDrop.Pure.view(cleaned, "", "example.com").size());
        eq("1,200개: '사이트 1'로 시작하는 것도 모두 검색", 311,
                AddressShortcutDrop.Pure.view(cleaned, "", "사이트 1").size());
        eq("1,200개: 저장 문자열에도 1,200개 그대로", 1200,
                countOf(ShortcutFolderStore.Pure.write(cleaned), "\"u\":\""));
        int capped = AddressShortcutDrop.Pure.gridHeight(
                AddressShortcutDrop.Pure.view(cleaned, "", "").size(), 5,
                104, 4, 2, AddressShortcutDrop.Pure.maxPanelHeight(2000));
        eq("1,200개: 격자 높이는 최대(1320px)에서 멈춤", 1320, capped);

        if (fail > 0) {
            System.out.println(fail + "개 실패");
            System.exit(1);
        }
        System.out.println(pass + "/" + pass + " 통과");
    }

    static int countOf(String s, String sub) {
        int n = 0, at = 0;
        while ((at = s.indexOf(sub, at)) >= 0) {
            n++;
            at += sub.length();
        }
        return n;
    }
}
