package com.hsh.mybrowser;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 단어장 저장·조회·퀴즈 보기 로직 확인 — 안드로이드 없이 JDK로 돎 (YtVocabStore.Pure) */
public class YtVocabCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    static void ok(String name, boolean cond, Object detail) {
        if (cond) pass++;
        else fail++;
        System.out.println((cond ? "  PASS " : "  FAIL ") + name + (cond ? "" : "  → " + detail));
    }

    static YtVocabStore.Pure.Item item(String word, String ko) {
        return YtVocabStore.Pure.Item.of(word, "/" + word.toLowerCase() + "/", ko, "해석", "[noun] 뜻");
    }

    public static void main(String[] args) {
        System.out.println("단어장 (YtVocabStore.Pure) — 2.0.40");

        // ---- 키·문장부호
        eq("키는 소문자로", "hello", YtVocabStore.Pure.key("Hello"));
        eq("앞뒤 공백은 뗀다", "hello", YtVocabStore.Pure.key("  Hello  "));
        eq("문장부호를 떼고 단어만", "Hello", YtVocabStore.Pure.clean("\"Hello,\""));
        eq("가운데 하이픈은 남긴다", "well-known", YtVocabStore.Pure.clean("(well-known)"));
        eq("빈 값은 빈 키", "", YtVocabStore.Pure.key(null));

        // ---- 담기 ↔ 빼기
        List<YtVocabStore.Pure.Item> all = new ArrayList<>();
        all = YtVocabStore.Pure.toggle(all, item("Hello", "안녕"));
        eq("처음 담으면 1개", 1, all.size());
        eq("담은 단어는 맨 앞 (최근부터)", "hello", all.get(0).key);
        eq("savedAt이 채워진다", true, all.get(0).savedAt > 0);
        all = YtVocabStore.Pure.toggle(all, item("world", "세계"));
        eq("두 번째 단어가 맨 앞", "world", all.get(0).key);
        all = YtVocabStore.Pure.toggle(all, item("HELLO", "안녕"));
        eq("같은 단어(대소문자만 다름)를 다시 담으면 빠진다", 1, all.size());
        eq("남은 것은 world", "world", all.get(0).key);
        eq("has — 담긴 단어", true, YtVocabStore.Pure.has(all, "World"));
        eq("has — 문장부호가 붙어도", true, YtVocabStore.Pure.has(all, "world."));
        eq("has — 없는 단어", false, YtVocabStore.Pure.has(all, "hello"));

        // ---- 저장 형식 (JSON 왕복)
        List<YtVocabStore.Pure.Item> list = new ArrayList<>();
        list.add(item("Hello", "[명사] 안녕, 인사\n[동사] 인사하다"));
        list.add(item("\"quote\"", "따옴표 \" 포함"));
        String json = YtVocabStore.Pure.write(list);
        ok("저장은 JSON 배열 (별도 파일의 items 키에 그대로)", json.startsWith("[") && json.endsWith("]"), json);
        ok("항목에 word·key·phonetic·ko·enKo·en·savedAt이 모두 있다",
                json.contains("\"word\"") && json.contains("\"key\"") && json.contains("\"phonetic\"")
                        && json.contains("\"ko\"") && json.contains("\"enKo\"") && json.contains("\"en\"")
                        && json.contains("\"savedAt\""), json);
        List<YtVocabStore.Pure.Item> back = YtVocabStore.Pure.parse(json);
        eq("다시 읽으면 2개", 2, back.size());
        eq("여러 줄 한글 뜻이 그대로 살아 있다", "[명사] 안녕, 인사\n[동사] 인사하다", back.get(0).ko);
        eq("따옴표가 든 단어도 그대로", "quote", back.get(1).key);
        eq("깨진 JSON은 빈 목록 (앱이 멈추지 않게)", 0, YtVocabStore.Pure.parse("{깨진").size());
        eq("빈 저장값은 빈 목록", 0, YtVocabStore.Pure.parse("").size());

        // ---- 키 목록 (페이지 색칠용)
        eq("색칠 키 목록은 소문자 배열", "[\"hello\",\"quote\"]", YtVocabStore.Pure.writeKeys(back));

        // ---- 빼기
        eq("remove는 그 단어만 뺀다", 1, YtVocabStore.Pure.remove(back, "HELLO").size());
        eq("없는 단어를 빼도 그대로", 2, YtVocabStore.Pure.remove(back, "nothing").size());

        // ---- 상한
        List<YtVocabStore.Pure.Item> many = new ArrayList<>();
        for (int i = 0; i < YtVocabStore.MAX + 20; i++) {
            many.add(new YtVocabStore.Pure.Item("w" + i, "", "뜻" + i, "", "", 1000 + i));
        }
        eq("너무 많으면 MAX까지만 남긴다", YtVocabStore.MAX, YtVocabStore.Pure.clean(many).size());
        eq("남는 것은 최근 것부터", "w" + (YtVocabStore.MAX + 19), YtVocabStore.Pure.clean(many).get(0).key);

        // ---- 맞추기(퀴즈) 보기
        List<YtVocabStore.Pure.Item> four = new ArrayList<>();
        four.add(item("hello", "안녕"));
        four.add(item("world", "세계"));
        four.add(item("apple", "사과"));
        four.add(item("water", "물"));
        String[] ch = YtVocabStore.Pure.choices(four, four.get(0), new Random(7));
        ok("단어 4개면 4지선다 보기를 만든다", ch != null && ch.length == 4, ch == null ? "null" : ch.length);
        boolean hasRight = false;
        for (int i = 0; ch != null && i < ch.length; i++) if ("안녕".equals(ch[i])) hasRight = true;
        ok("보기에 정답(첫 한글 뜻)이 들어 있다", hasRight, ch);
        ok("보기에 같은 뜻이 두 번 나오지 않는다",
                ch != null && !(ch[0].equals(ch[1]) || ch[0].equals(ch[2]) || ch[0].equals(ch[3])
                        || ch[1].equals(ch[2]) || ch[1].equals(ch[3]) || ch[2].equals(ch[3])), ch);

        List<YtVocabStore.Pure.Item> three = new ArrayList<>(four.subList(0, 3));
        eq("단어가 4개 미만이면 보기를 만들지 않는다 (카드 뒤집기)", null,
                YtVocabStore.Pure.choices(three, three.get(0), new Random(1)));

        List<YtVocabStore.Pure.Item> dup = new ArrayList<>();
        dup.add(item("a", "같은 뜻"));
        dup.add(item("b", "같은 뜻"));
        dup.add(item("c", "다른 뜻1"));
        dup.add(item("d", "다른 뜻2"));
        eq("뜻이 겹쳐 3개를 못 채우면 보기를 만들지 않는다", null,
                YtVocabStore.Pure.choices(dup, dup.get(0), new Random(1)));

        eq("퀴즈 순서는 담은 단어를 모두 담는다 (빠짐없이)", 4,
                YtVocabStore.Pure.quizOrder(four, new Random(3)).size());
        eq("퀴즈 점수 표시", "2 / 4", YtVocabStore.Pure.score(2, 4));
        eq("첫 한글 뜻만 보기로 쓴다", "안녕", YtVocabStore.Pure.meaningOf(item("hi", "안녕\n안녕하세요")));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        if (fail > 0) System.exit(1);
    }
}
