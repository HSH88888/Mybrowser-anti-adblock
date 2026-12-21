package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;

/**
 * 바로가기 + 폴더(ShortcutFolderStore.Pure) 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class ShortcutFolderCheck {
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
            sb.append(i.name);
            if (!i.folder.isEmpty()) sb.append('/').append(i.folder);
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        System.out.println("바로가기 + 폴더 (ShortcutFolderStore)");

        // ---- 주소 키 (같은 페이지를 두 번 담지 않게)
        eq("대소문자 무시", "naver.com/a", ShortcutFolderStore.Pure.key("HTTPS://Naver.COM/A/"));
        eq("http/https 무시", true, ShortcutFolderStore.Pure.key("http://a.com").equals(ShortcutFolderStore.Pure.key("https://a.com")));
        eq("끝 / 무시", "a.com", ShortcutFolderStore.Pure.key("https://a.com///"));
        eq("# 뒤 무시", "a.com/x", ShortcutFolderStore.Pure.key("https://a.com/x#top"));
        eq("utm_ 제거", "a.com/x?id=3", ShortcutFolderStore.Pure.key("https://a.com/x?id=3&utm_source=naver&utm_medium=pc"));
        eq("fbclid 제거", "a.com/x", ShortcutFolderStore.Pure.key("https://a.com/x?fbclid=abc"));
        eq("다른 페이지는 다른 키", false, ShortcutFolderStore.Pure.key("a.com/x").equals(ShortcutFolderStore.Pure.key("a.com/y")));
        eq("빈 주소", "", ShortcutFolderStore.Pure.key(null));

        // ---- 호스트·이름·모노그램
        eq("호스트: www 뗌", "naver.com", ShortcutFolderStore.Pure.host("https://www.naver.com/blog?x=1"));
        eq("호스트: 경로 뗌", "m.youtube.com", ShortcutFolderStore.Pure.host("https://m.youtube.com/watch?v=1"));
        eq("이름: 빈 이름이면 호스트", "naver.com", ShortcutFolderStore.Pure.title("  ", "https://naver.com/x"));
        eq("이름: 40자까지", 40, ShortcutFolderStore.Pure.title("가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라마바사아자차카타파하", "https://a.com").length());
        eq("모노그램", "N", ShortcutFolderStore.Pure.initial("naver", "https://naver.com"));
        eq("모노그램: 이름 없으면 호스트", "G", ShortcutFolderStore.Pure.initial("", "https://github.com/x"));

        // ---- 폴더 목록·안의 항목
        List<ShortcutFolderStore.Pure.Item> all = list(
                dir("읽을거리"),
                site("네이버", "https://m.naver.com", ""),
                site("GitHub", "https://github.com", "읽을거리"),
                dir("쇼핑"),
                site("쿠팡", "https://m.coupang.com", "쇼핑"));
        eq("홈에 보이는 것 (폴더 타일 포함)", "읽을거리,네이버,쇼핑", names(ShortcutFolderStore.Pure.top(all)));
        eq("폴더 안", "GitHub/읽을거리", names(ShortcutFolderStore.Pure.in(all, "읽을거리")));
        eq("폴더 목록", "[읽을거리, 쇼핑]", ShortcutFolderStore.Pure.folders(all).toString());
        eq("폴더 개수", 1, ShortcutFolderStore.Pure.countIn(all, "읽을거리"));
        eq("없는 폴더는 비어 있음", 0, ShortcutFolderStore.Pure.countIn(all, "없음"));
        eq("주소로 찾기", "GitHub", ShortcutFolderStore.Pure.find(all, "https://github.com/").name);
        eq("없는 주소", null, ShortcutFolderStore.Pure.find(all, "https://example.com"));

        // ---- 폴더 이름 검사
        eq("빈 이름 거부", false, ShortcutFolderStore.Pure.validFolderName(all, " "));
        eq("같은 이름 거부", false, ShortcutFolderStore.Pure.validFolderName(all, "읽을거리"));
        eq("20자 넘으면 거부", false, ShortcutFolderStore.Pure.validFolderName(all, "가나다라마바사아자차카타파하가나다라마바사아자차카타파하가"));
        eq("20자까지 허용", true, ShortcutFolderStore.Pure.validFolderName(all, "가나다라마바사아자차카타파하가나다라마바"));
        eq("새 이름 허용", true, ShortcutFolderStore.Pure.validFolderName(all, "뉴스"));
        eq("없는 폴더는 홈으로", "", ShortcutFolderStore.Pure.folderOrHome(all, "없는폴더"));
        eq("있는 폴더는 그대로", "쇼핑", ShortcutFolderStore.Pure.folderOrHome(all, "쇼핑"));

        // ---- 만들기·지우기·이름 바꾸기
        List<ShortcutFolderStore.Pure.Item> added = ShortcutFolderStore.Pure.addFolder(all, "뉴스");
        eq("폴더 만들기", 6, added.size());
        eq("폴더는 홈에 놓임", "뉴스", added.get(5).name);
        eq("겹치는 이름은 안 늘어남", 5, ShortcutFolderStore.Pure.addFolder(all, "읽을거리").size());

        List<ShortcutFolderStore.Pure.Item> noShopping = ShortcutFolderStore.Pure.removeFolder(all, "쇼핑");
        eq("폴더 지우면 폴더 항목이 빠짐", 4, noShopping.size());
        eq("폴더 안 사이트는 홈으로 내려옴 (지우지 않음)", "쿠팡", names(ShortcutFolderStore.Pure.top(noShopping)).contains("쿠팡") ? "쿠팡" : names(noShopping));

        List<ShortcutFolderStore.Pure.Item> renamed = ShortcutFolderStore.Pure.renameFolder(all, "읽을거리", "나중에");
        eq("폴더 이름이 바뀜", "[나중에, 쇼핑]", ShortcutFolderStore.Pure.folders(renamed).toString());
        eq("안의 사이트도 따라감", "GitHub/나중에", names(ShortcutFolderStore.Pure.in(renamed, "나중에")));

        // ---- 옮기기·빼기·정리
        eq("홈 → 폴더", "네이버/쇼핑", names(ShortcutFolderStore.Pure.in(
                ShortcutFolderStore.Pure.move(all, "https://m.naver.com", "쇼핑"), "쇼핑")).contains("네이버") ? "네이버/쇼핑" : "없음");
        eq("폴더 → 홈", "", ShortcutFolderStore.Pure.find(
                ShortcutFolderStore.Pure.move(all, "https://github.com", ""), "https://github.com").folder);
        eq("빼기", 4, ShortcutFolderStore.Pure.remove(all, "https://m.naver.com").size());
        eq("폴더는 빼기로 안 지워짐", 5, ShortcutFolderStore.Pure.remove(all, "읽을거리").size());

        List<ShortcutFolderStore.Pure.Item> broken = list(
                site("네이버", "https://naver.com", "사라진폴더"),
                site("네이버2", "https://naver.com/", ""),
                dir("읽을거리"),
                dir("읽을거리"),
                site("빈 주소", "", ""));
        eq("없는 폴더 → 홈, 같은 주소·같은 이름 폴더는 하나만, 빈 주소는 버림",
                "네이버,읽을거리", names(ShortcutFolderStore.Pure.clean(broken)));
        eq("정리해도 항목은 살아 있음 (개수)", 2, ShortcutFolderStore.Pure.clean(broken).size());

        // ---- 저장 형식 (예전 {"n","u"} 그대로 읽히고, 폴더만 키가 붙음)
        eq("예전 형식 그대로", "[{\"n\":\"네이버\",\"u\":\"https://m.naver.com\"}]",
                ShortcutFolderStore.Pure.write(list(site("네이버", "https://m.naver.com", ""))));
        eq("폴더 형식", "[{\"n\":\"읽을거리\",\"t\":\"folder\"},{\"n\":\"GitHub\",\"u\":\"https://github.com\",\"f\":\"읽을거리\"}]",
                ShortcutFolderStore.Pure.write(list(dir("읽을거리"), site("GitHub", "https://github.com", "읽을거리"))));
        eq("따옴표·역슬래시 이스케이프", "[{\"n\":\"\\\"인용\\\" \\\\ 역슬래시\",\"u\":\"https://a.com\"}]",
                ShortcutFolderStore.Pure.write(list(site("\"인용\" \\ 역슬래시", "https://a.com", ""))));
        eq("빈 목록", "[]", ShortcutFolderStore.Pure.write(new ArrayList<>()));

        // ---- 1.0.85: 홈에서 끌어서 순서 바꾸기 (폴더 안 항목은 제자리)
        List<ShortcutFolderStore.Pure.Item> d = list(
                site("네이버", "https://naver.com", ""),
                dir("읽을거리"),
                site("GitHub", "https://github.com", "읽을거리"),
                site("유튜브", "https://youtube.com", ""),
                site("구글", "https://google.com", ""));
        eq("타일 키: 폴더", true, ShortcutFolderStore.Pure.sameTile(dir("읽을거리"), "folder:읽을거리"));
        eq("타일 키: 주소는 http/https·끝 / 무시", true,
                ShortcutFolderStore.Pure.sameTile(site("네이버", "https://naver.com", ""), "http://Naver.com/"));
        eq("타일 키: 폴더 키와 주소는 다름", false,
                ShortcutFolderStore.Pure.sameTile(site("네이버", "https://naver.com", ""), "folder:네이버"));
        eq("끌어서 맨 뒤로", "읽을거리,유튜브,구글,네이버",
                names(ShortcutFolderStore.Pure.top(ShortcutFolderStore.Pure.reorderTop(d, "https://naver.com", 3))));
        eq("폴더 안 항목은 제자리 (배열 자리 유지)", "GitHub",
                ShortcutFolderStore.Pure.reorderTop(d, "https://naver.com", 3).get(2).name);
        eq("폴더 안 순서도 그대로", "GitHub/읽을거리", names(ShortcutFolderStore.Pure.in(
                ShortcutFolderStore.Pure.reorderTop(d, "https://naver.com", 3), "읽을거리")));
        eq("폴더 타일도 끌어서 옮길 수 있음", "네이버,유튜브,읽을거리,구글",
                names(ShortcutFolderStore.Pure.top(ShortcutFolderStore.Pure.reorderTop(d, "folder:읽을거리", 2))));
        eq("자리보다 크면 맨 뒤로", "읽을거리,유튜브,구글,네이버",
                names(ShortcutFolderStore.Pure.top(ShortcutFolderStore.Pure.reorderTop(d, "https://naver.com", 99))));
        eq("음수면 맨 앞으로", "구글,네이버,읽을거리,유튜브",
                names(ShortcutFolderStore.Pure.top(ShortcutFolderStore.Pure.reorderTop(d, "https://google.com", -5))));
        eq("같은 자리면 그대로", ShortcutFolderStore.Pure.write(d),
                ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.reorderTop(d, "https://naver.com", 0)));
        eq("없는 타일이면 그대로", ShortcutFolderStore.Pure.write(d),
                ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.reorderTop(d, "https://example.com", 1)));

        // ---- 1.0.85: 겹쳐 놓기 → 새 폴더 / 기존 폴더에 넣기
        List<ShortcutFolderStore.Pure.Item> g = ShortcutFolderStore.Pure.group(d, "https://naver.com", "https://youtube.com");
        eq("겹쳐 놓으면 새 폴더가 생김", "[읽을거리, 폴더]", ShortcutFolderStore.Pure.folders(g).toString());
        eq("새 폴더에 두 사이트가 들어감", 2, ShortcutFolderStore.Pure.countIn(g, "폴더"));
        eq("홈에는 놓은 자리에 폴더 타일", "읽을거리,폴더,구글", names(ShortcutFolderStore.Pure.top(g)));
        eq("새 폴더 안 순서 (놓은 곳 사이트가 먼저)", "유튜브/폴더,네이버/폴더",
                names(ShortcutFolderStore.Pure.in(g, "폴더")));
        eq("겹쳐서 만든 폴더도 저장 형식 그대로", true,
                ShortcutFolderStore.Pure.write(g).contains("{\"n\":\"폴더\",\"t\":\"folder\"}")
                        && ShortcutFolderStore.Pure.write(g).contains(",\"f\":\"폴더\"}"));
        List<ShortcutFolderStore.Pure.Item> named = ShortcutFolderStore.Pure.addFolder(d, "폴더");
        eq("이름이 겹치면 '폴더 2'", "[읽을거리, 폴더 2, 폴더]", ShortcutFolderStore.Pure.folders(
                ShortcutFolderStore.Pure.group(named, "https://naver.com", "https://youtube.com")).toString());
        eq("빈 목록의 새 폴더 이름", "폴더", ShortcutFolderStore.Pure.newFolderName(new ArrayList<>()));

        List<ShortcutFolderStore.Pure.Item> into = ShortcutFolderStore.Pure.group(d, "https://youtube.com", "folder:읽을거리");
        eq("폴더 위에 놓으면 그 폴더에 들어감", 2, ShortcutFolderStore.Pure.countIn(into, "읽을거리"));
        eq("폴더 안 맨 끝에 붙음", "GitHub/읽을거리,유튜브/읽을거리", names(ShortcutFolderStore.Pure.in(into, "읽을거리")));
        eq("홈에서는 빠짐", "네이버,읽을거리,구글", names(ShortcutFolderStore.Pure.top(into)));
        eq("폴더를 끌어다 놓으면 겹쳐 놓기 안 함 (순서 이동만)", null,
                ShortcutFolderStore.Pure.group(d, "folder:읽을거리", "https://naver.com"));
        eq("자기 자신 위에 놓으면 안 바뀜", null,
                ShortcutFolderStore.Pure.group(d, "https://naver.com", "https://naver.com"));
        eq("없는 폴더 이름이면 안 바뀜", null,
                ShortcutFolderStore.Pure.group(d, "https://naver.com", "folder:없음"));
        eq("없는 사이트면 안 바뀜", null,
                ShortcutFolderStore.Pure.group(d, "https://naver.com", "https://example.com"));
        eq("이미 폴더 안에 있는 사이트는 끌어 넣기 대상이 아님", null,
                ShortcutFolderStore.Pure.group(d, "https://github.com", "folder:읽을거리"));

        // ---- 1.0.85: 폴더 안 정리 (순서·꺼내기) + 1개/0개가 되어도 폴더는 남음 (예전 규칙 그대로)
        List<ShortcutFolderStore.Pure.Item> inF = list(
                dir("읽을거리"),
                site("A", "https://a.com", "읽을거리"),
                site("B", "https://b.com", "읽을거리"),
                site("C", "https://c.com", "읽을거리"));
        eq("폴더 안 아래로 옮기기", "B/읽을거리,C/읽을거리,A/읽을거리",
                names(ShortcutFolderStore.Pure.in(ShortcutFolderStore.Pure.reorderIn(inF, "읽을거리", 0, 2), "읽을거리")));
        eq("폴더 안 위로 옮기기", "A/읽을거리,C/읽을거리,B/읽을거리",
                names(ShortcutFolderStore.Pure.in(ShortcutFolderStore.Pure.reorderIn(inF, "읽을거리", 2, 1), "읽을거리")));
        eq("범위를 넘으면 맨 끝으로", "B/읽을거리,C/읽을거리,A/읽을거리",
                names(ShortcutFolderStore.Pure.in(ShortcutFolderStore.Pure.reorderIn(inF, "읽을거리", 0, 9), "읽을거리")));
        eq("1개만 남아도 폴더는 남음", "[읽을거리]", ShortcutFolderStore.Pure.folders(
                ShortcutFolderStore.Pure.remove(ShortcutFolderStore.Pure.remove(inF, "https://a.com"), "https://b.com")).toString());
        eq("0개가 되어도 폴더는 남고 홈에는 보임", "읽을거리", names(ShortcutFolderStore.Pure.top(
                ShortcutFolderStore.Pure.remove(ShortcutFolderStore.Pure.remove(
                        ShortcutFolderStore.Pure.remove(inF, "https://a.com"), "https://b.com"), "https://c.com"))));

        // ---- 1.0.129: 저장이 끝나야 홈이 새 목록을 받는다 (Bridge가 saveQuiet 실패 시 ""를 돌려줌)
        // 저장 성공 때 홈이 받는 값 = write(clean(목록)) — 순서·이름이 그대로 담기고 비어 있지 않아야 한다
        List<ShortcutFolderStore.Pure.Item> before129 = list(
                site("A", "https://a.com", ""), site("B", "https://b.com", ""), site("C", "https://c.com", ""));
        List<ShortcutFolderStore.Pure.Item> moved129 = ShortcutFolderStore.Pure.reorderTop(before129, "https://c.com", 0);
        String json129 = ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.clean(moved129));
        eq("순서를 바꾸면 저장 형식이 새 순서 그대로", "[{\"n\":\"C\",\"u\":\"https://c.com\"}," +
                "{\"n\":\"A\",\"u\":\"https://a.com\"},{\"n\":\"B\",\"u\":\"https://b.com\"}]", json129);
        eq("같은 목록을 두 번 써도 같은 JSON (저장·화면 동기화)",
                json129, ShortcutFolderStore.Pure.write(ShortcutFolderStore.Pure.clean(moved129)));
        eq("저장 형식이 비어 있지 않음 (Bridge가 이 값을 돌려준다)", true, json129.length() > 2);

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
