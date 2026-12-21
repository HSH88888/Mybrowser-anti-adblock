package com.hsh.mybrowser;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * 유튜브 이중 자막 **단어장** 저장소 (2.0.40) — 브라우저 설정·북마크와 **완전히 분리**.
 *
 * <p>사용자 지시: "단어장은 확장으로 브라우저와 별개의 구조" — 그래서 `Prefs`(`settings`)도
 * `ShortcutFolderStore`(`dials`)도 건드리지 않고 **별도 파일 `myb_ext_vocab`** 의 `items` 키 하나에
 * JSON 배열로 담는다. 확장(유튜브 이중 자막)을 꺼도·브라우저 설정을 초기화해도 단어는 그대로 남고,
 * 반대로 단어장을 비워도 브라우저 설정은 아무 영향이 없다.
 *
 * <p>항목 하나: <code>{"word":"Hello","key":"hello","phonetic":"/həˈloʊ/","ko":"[명사] 안녕…",
 * "enKo":"…","en":"[noun] …","savedAt":1764…}</code>
 * — `key`(소문자)가 같은 단어는 하나로 본다.
 *
 * <p>화면(`YtVocabUi`)과 `Bridge`(페이지 → 앱)는 이 클래스만 부르고 JSON을 직접 만지지 않는다.
 * `Pure`는 안드로이드 없이 도는 순수 로직 (`tests/YtVocabCheck.java`가 JDK로 확인).
 */
final class YtVocabStore {

    /** 저장 파일 — `Prefs.FILE`("settings")과 다른 파일이라 서로 섞이지 않는다 */
    static final String FILE = "myb_ext_vocab";
    static final String KEY_ITEMS = "items";
    /** 너무 많이 쌓이지 않게 (최근 것부터 남긴다) */
    static final int MAX = 500;

    final MainActivity a;
    /** 지금 읽어 둔 단어 키 목록 — 저장할 때마다 비운다 (자막 문장마다 저장소를 읽지 않게) */
    private volatile LinkedHashSet<String> keys;

    YtVocabStore(MainActivity a) {
        this.a = a;
    }

    /**
     * 저장소는 부를 때마다 새로 연다.
     * ※ 이 클래스는 `ExtensionHub`가 MainActivity의 필드 초기화 때 만들 수 있는데, 그때는 `a.prefs`가 아직 null이다
     *   (`ShortcutFolderStore`와 같은 이유) — 그래서 `a.prefs` 대신 파일 이름으로 직접 연다.
     */
    private SharedPreferences prefs() {
        return a.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ 읽기

    List<Pure.Item> all() {
        return Pure.parse(prefs().getString(KEY_ITEMS, "[]"));
    }

    int count() {
        return all().size();
    }

    boolean has(String word) {
        String k = Pure.key(word);
        if (k.isEmpty()) return false;
        return keys().contains(k);
    }

    /** 자막 한 줄에 등장하는 단어인지 — 문장부호를 떼고 소문자로 본다 */
    boolean hasToken(String token) {
        // 2.0.79 — Rust 사전 엔진(단어장 키 해시 집합)이 있으면 그쪽에서 바로 본다
        int byEngine = Engine.vocabHas(token);
        if (byEngine >= 0) return byEngine == 1;
        return has(Pure.clean(token));
    }

    private LinkedHashSet<String> keys() {
        if (keys == null) {
            java.util.List<Pure.Item> now = all();
            keys = Pure.keySet(now);
            loadEngine(now);
        }
        return keys;
    }

    /** 2.0.79 — 단어장 키를 Rust 사전 엔진에도 넣는다 (담을 때마다 save()가 이 목록을 비운다) */
    private void loadEngine(java.util.List<Pure.Item> list) {
        Engine.vocabLoad(Pure.writeKeys(list));
    }

    /** 페이지(JS)가 색칠에 쓰는 키 목록 — JSON 배열 문자열 */
    String keysJson() {
        java.util.List<Pure.Item> now = all();
        loadEngine(now);   // 페이지가 물을 때 엔진 사전도 같이 채운다 (2.0.79)
        return Pure.writeKeys(now);
    }

    // ------------------------------------------------------------------ 쓰기

    /** 담기 ↔ 빼기. 돌려주는 값은 **지금 저장돼 있는지** (true = 담김) */
    boolean toggle(Pure.Item it) {
        if (it == null || it.key.isEmpty()) return false;
        List<Pure.Item> now = all();
        List<Pure.Item> next = Pure.toggle(now, it);
        boolean saved = Pure.has(next, it.word);
        save(next);
        return saved;
    }

    boolean remove(String word) {
        List<Pure.Item> next = Pure.remove(all(), word);
        save(next);
        return true;
    }

    void clear() {
        save(new ArrayList<>());
    }

    private void save(List<Pure.Item> list) {
        keys = null;   // 다음 조회는 저장소에서 다시 읽는다
        try {
            prefs().edit().putString(KEY_ITEMS, Pure.write(Pure.clean(list))).apply();
        } catch (RuntimeException ignored) {
        }
    }

    // ------------------------------------------------------------------ 순수 로직 (tests/YtVocabCheck.java)

    /** 안드로이드 없이 도는 부분 — 여기엔 화면·Context import 금지 (JDK 테스트가 그대로 돌린다) */
    static final class Pure {
        private Pure() {
        }

        /** 단어 하나 + 사전에서 읽은 것들 */
        static final class Item {
            final String word;      // 사전 제목 그대로 ("Hello")
            final String key;       // 소문자 ("hello") — 같은 단어 판별
            final String phonetic;  // 발음기호
            final String ko;        // 한글 뜻 (여러 개면 줄바꿈)
            final String enKo;      // 첫 영영 풀이의 한글 해석
            final String en;        // 영영 풀이 (여러 개면 줄바꿈)
            final long savedAt;

            Item(String word, String phonetic, String ko, String enKo, String en, long savedAt) {
                this.word = word == null ? "" : word.trim();
                this.key = Pure.key(Pure.clean(this.word));   // 사전 제목에 문장부호가 붙어 와도 같은 단어로 본다
                this.phonetic = phonetic == null ? "" : phonetic.trim();
                this.ko = ko == null ? "" : ko.trim();
                this.enKo = enKo == null ? "" : enKo.trim();
                this.en = en == null ? "" : en.trim();
                this.savedAt = savedAt;
            }

            /** 사전 카드에 보이는 그대로 (발음기호·뜻·풀이) */
            static Item of(String word, String phonetic, String ko, String enKo, String en) {
                return new Item(word, phonetic, ko, enKo, en, 0L);
            }
        }

        static String key(String word) {
            return word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
        }

        /** 문장부호를 뗀 단어 (자막 낱말 span → 사전 키) */
        static String clean(String raw) {
            return (raw == null ? "" : raw).replaceAll("^[^A-Za-z가-힣0-9']+|[^A-Za-z가-힣0-9']+$", "");
        }

        /** 겹치지 않게 — 같은 key는 하나만, 최근(savedAt 큰 것)이 앞 */
        static List<Item> clean(List<Item> all) {
            List<Item> out = new ArrayList<>();
            if (all == null) return out;
            LinkedHashSet<String> seen = new LinkedHashSet<>();
            // savedAt 큰 것부터 (0이면 저장 순서 그대로 유지: 안정 정렬)
            List<Item> sorted = new ArrayList<>(all);
            Collections.sort(sorted, (x, y) -> Long.compare(y.savedAt, x.savedAt));
            for (Item it : sorted) {
                if (it == null || it.key.isEmpty()) continue;
                if (!seen.add(it.key)) continue;
                out.add(it);
                if (out.size() >= MAX) break;
            }
            return out;
        }

        static String write(List<Item> all) {
            StringBuilder sb = new StringBuilder("[");
            if (all != null) {
                boolean first = true;
                for (Item it : all) {
                    if (it == null || it.key.isEmpty()) continue;
                    if (!first) sb.append(',');
                    first = false;
                    sb.append("{\"word\":\"").append(esc(it.word)).append('"')
                      .append(",\"key\":\"").append(esc(it.key)).append('"')
                      .append(",\"phonetic\":\"").append(esc(it.phonetic)).append('"')
                      .append(",\"ko\":\"").append(esc(it.ko)).append('"')
                      .append(",\"enKo\":\"").append(esc(it.enKo)).append('"')
                      .append(",\"en\":\"").append(esc(it.en)).append('"')
                      .append(",\"savedAt\":").append(it.savedAt)
                      .append('}');
                }
            }
            return sb.append(']').toString();
        }

        /** JSON 문자열 값으로 — 따옴표·엔티티가 든 단어도 깨지지 않게 */
        static String esc(String s) {
            if (s == null) return "";
            StringBuilder sb = new StringBuilder(s.length() + 8);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    default:
                        if (c < 0x20) sb.append("\\u").append(String.format("%04x", (int) c));
                        else sb.append(c);
                }
            }
            return sb.toString();
        }

        /**
         * 저장값 → 목록. **org.json을 쓰지 않는다** — 이 클래스는 JDK 테스트(`tests/YtVocabCheck.java`)가
         * 그대로 돌리는데, 테스트 JVM의 android.jar는 org.json이 껍데기(`RuntimeException: Stub!`)이기 때문이다
         * (`ShortcutFolderStore.Pure`도 같은 이유로 손으로 JSON을 읽고 쓴다). 깨진 값은 읽은 데까지 돌려준다.
         */
        static List<Item> parse(String raw) {
            List<Item> out = new ArrayList<>();
            if (raw == null) return out;
            int i = raw.indexOf('[');
            if (i < 0) return out;
            int[] p = {i + 1};
            int n = raw.length();
            while (p[0] < n) {
                char c = raw.charAt(p[0]);
                if (c == ']') break;
                if (c != '{') { p[0]++; continue; }
                p[0]++;
                String word = "", key = "", ph = "", ko = "", enKo = "", en = "";
                long at = 0L;
                while (p[0] < n) {
                    char f = raw.charAt(p[0]);
                    if (f == '}') { p[0]++; break; }
                    if (f == '"') {
                        String name = readStr(raw, p);
                        while (p[0] < n && (raw.charAt(p[0]) == ' ' || raw.charAt(p[0]) == ':')) p[0]++;
                        if (p[0] < n && raw.charAt(p[0]) == '"') {
                            String val = readStr(raw, p);
                            if ("word".equals(name)) word = val;
                            else if ("key".equals(name)) key = val;
                            else if ("phonetic".equals(name)) ph = val;
                            else if ("ko".equals(name)) ko = val;
                            else if ("enKo".equals(name)) enKo = val;
                            else if ("en".equals(name)) en = val;
                        } else {
                            int st = p[0];
                            while (p[0] < n && "0123456789-+".indexOf(raw.charAt(p[0])) >= 0) p[0]++;
                            try { at = Long.parseLong(raw.substring(st, p[0])); } catch (RuntimeException ignored) {}
                        }
                        continue;
                    }
                    p[0]++;
                }
                if (word.isEmpty()) word = key;
                if (word.isEmpty()) continue;
                out.add(new Item(word, ph, ko, enKo, en, at));
            }
            return clean(out);
        }

        /** "…" 하나 읽기 (이스케이프 복원) — p[0]는 처음 따옴표 앞 */
        private static String readStr(String s, int[] p) {
            StringBuilder sb = new StringBuilder();
            int i = p[0];
            if (i < s.length() && s.charAt(i) == '"') i++;
            int n = s.length();
            while (i < n) {
                char c = s.charAt(i++);
                if (c == '"') break;
                if (c == '\\' && i < n) {
                    char e = s.charAt(i++);
                    if (e == 'n') sb.append('\n');
                    else if (e == 'r') sb.append('\r');
                    else if (e == 't') sb.append('\t');
                    else if (e == 'b') sb.append('\b');
                    else if (e == 'f') sb.append('\f');
                    else if (e == 'u' && i + 4 <= n) {
                        try { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (RuntimeException ignored) {}
                        i += 4;
                    } else sb.append(e);
                } else {
                    sb.append(c);
                }
            }
            p[0] = i;
            return sb.toString();
        }

        static boolean has(List<Item> all, String word) {
            String k = key(clean(word));
            if (k.isEmpty() || all == null) return false;
            for (Item it : all) if (it.key.equals(k)) return true;
            return false;
        }

        /** 담기 ↔ 빼기 — 없으면 **맨 앞**에 넣는다(최근 단어부터 보이게), 있으면 뺀다 */
        static List<Item> toggle(List<Item> all, Item it) {
            List<Item> out = new ArrayList<>();
            if (all != null) out.addAll(all);
            if (it == null || it.key.isEmpty()) return clean(out);
            String k = it.key;
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i).key.equals(k)) {
                    out.remove(i);
                    return clean(out);
                }
            }
            Item withTime = new Item(it.word, it.phonetic, it.ko, it.enKo, it.en,
                    it.savedAt > 0 ? it.savedAt : System.currentTimeMillis());
            out.add(0, withTime);
            return clean(out);
        }

        static List<Item> remove(List<Item> all, String word) {
            List<Item> out = new ArrayList<>();
            if (all == null) return out;
            String k = key(clean(word));
            for (Item it : all) if (!it.key.equals(k)) out.add(it);
            return out;
        }

        static LinkedHashSet<String> keySet(List<Item> all) {
            LinkedHashSet<String> set = new LinkedHashSet<>();
            if (all != null) for (Item it : all) if (!it.key.isEmpty()) set.add(it.key);
            return set;
        }

        static String writeKeys(List<Item> all) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (String k : keySet(all)) {
                if (!first) sb.append(',');
                first = false;
                sb.append('"').append(esc(k)).append('"');
            }
            return sb.append(']').toString();
        }

        // ---- 맞추기(퀴즈)

        /** 보기 하나 — 단어 뜻(한글) 한 줄 */
        static String meaningOf(Item it) {
            if (it == null) return "";
            String ko = it.ko == null ? "" : it.ko.trim();
            if (ko.isEmpty()) ko = it.en;
            int nl = ko.indexOf('\n');
            if (nl > 0) ko = ko.substring(0, nl);   // 첫 뜻만 보기로
            return ko.trim();
        }

        /**
         * 4지선다 보기 — 정답 + 다른 단어의 뜻 3개를 섞어 돌려준다.
         * 담은 단어가 4개 미만이면 보기를 만들 수 없으므로 **null** (화면은 카드 뒤집기로 넘어간다).
         * 같은 뜻이 겹치면 건너뛰고 다른 단어에서 채운다.
         */
        static String[] choices(List<Item> all, Item q, Random rnd) {
            if (all == null || q == null) return null;
            String right = meaningOf(q);
            if (right.isEmpty()) return null;
            LinkedHashSet<String> others = new LinkedHashSet<>();
            for (Item it : all) {
                if (it.key.equals(q.key)) continue;
                String m = meaningOf(it);
                if (m.isEmpty() || m.equals(right)) continue;
                others.add(m);
            }
            if (others.size() < 3) return null;
            List<String> pool = new ArrayList<>(others);
            List<String> out = new ArrayList<>();
            out.add(right);
            int guard = 0;
            while (out.size() < 4 && guard++ < 200) {
                String pick = pool.get((rnd == null ? 0 : Math.abs(rnd.nextInt(pool.size()))) % pool.size());
                if (!out.contains(pick)) out.add(pick);
            }
            if (out.size() < 4) return null;
            for (int i = out.size() - 1; i > 0; i--) {   // 섞기
                int j = rnd == null ? 0 : Math.abs(rnd.nextInt(i + 1)) % (i + 1);
                Collections.swap(out, i, j);
            }
            return out.toArray(new String[0]);
        }

        /** 퀴즈 출제 순서 — 섞되, 4개 미만이면 담은 순서 그대로 */
        static List<Item> quizOrder(List<Item> all, Random rnd) {
            List<Item> out = new ArrayList<>();
            if (all == null) return out;
            out.addAll(all);
            if (out.size() < 2 || rnd == null) return out;
            for (int i = out.size() - 1; i > 0; i--) {
                int j = Math.abs(rnd.nextInt(i + 1)) % (i + 1);
                Collections.swap(out, i, j);
            }
            return out;
        }

        /** 맞힌 개수 표시 — "3 / 5" */
        static String score(int right, int total) {
            return Math.max(0, right) + " / " + Math.max(0, total);
        }
    }
}
