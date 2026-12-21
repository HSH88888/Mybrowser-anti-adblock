package com.hsh.mybrowser;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 바로가기(홈 화면 타일)와 폴더의 저장·조회만. 화면(View)·토스트 없음.
 *
 * 저장은 지금까지 쓰던 그대로 `SharedPreferences("settings")` 의 `dials` 키 하나(JSON 배열)이고,
 * 항목에 두 가지를 더 붙일 수 있게만 넓혔다 (예전 항목 {"n","u"} 는 그대로 읽힘 — 마이그레이션 없음):
 *   {"n":"네이버","u":"https://m.naver.com"}                       ← 폴더 없음(홈) — 예전 형식 그대로
 *   {"n":"읽을거리","t":"folder"}                                  ← 폴더 (u 없음, 홈에 놓임)
 *   {"n":"GitHub","u":"https://github.com","f":"읽을거리"}          ← 그 폴더 안의 사이트
 *
 * ※ 화면은 이 클래스만 부르고 JSON을 직접 만지지 않는다.
 * ※ `Pure` 는 안드로이드 없이 도는 순수 로직 (tests/ShortcutFolderCheck.java가 확인).
 */
final class ShortcutFolderStore {
    final MainActivity a;

    ShortcutFolderStore(MainActivity a) {
        this.a = a;
    }

    /**
     * 저장소는 부를 때마다 a.prefs 를 본다.
     * ※ 이 클래스는 MainActivity의 필드 초기화(new ShortcutFolderSheet(this)) 때 만들어지는데,
     *   그때는 아직 onCreate가 돌기 전이라 a.prefs 가 null이다 — 생성자에서 잡아 두면 NPE.
     */
    private SharedPreferences prefs() {
        return a.prefs;
    }

    // ------------------------------------------------------------------ 읽기

    /** 전체 (홈 항목과 폴더, 폴더 안 항목 모두 — 저장된 순서 그대로) */
    List<Pure.Item> all() {
        List<Pure.Item> items = parse(prefs().getString(Prefs.DIALS, MainActivity.DEFAULT_DIALS), true);
        return Pure.clean(items);
    }

    /** 홈에 보이는 것 (사이트 + 폴더 타일) */
    List<Pure.Item> top() {
        return Pure.top(all());
    }

    /** 그 폴더 안의 사이트 */
    List<Pure.Item> inFolder(String folder) {
        return Pure.in(all(), folder);
    }

    List<String> folders() {
        return Pure.folders(all());
    }

    int countIn(String folder) {
        return Pure.countIn(all(), folder);
    }

    /** 이 주소가 바로가기로 저장돼 있으면 그 항목, 없으면 null */
    Pure.Item find(String url) {
        return Pure.find(all(), url);
    }

    boolean isSaved(String url) {
        return find(url) != null;
    }

    // ------------------------------------------------------------------ 쓰기

    boolean save(List<Pure.Item> items) {
        boolean ok = saveQuiet(items);
        refreshHome();
        return ok;
    }

    /**
     * 저장만 하고 홈 다시 그리기는 시키지 않는다.
     * ※ Bridge(홈 화면 JS)는 화면 스레드가 아니라서 refreshHome()의 evaluateJavascript를 부를 수 없다.
     *   그때는 JS가 돌려받은 목록으로 스스로 다시 그린다 (MainActivity의 브리지 → Bridge 참고).
     */
    boolean saveQuiet(List<Pure.Item> items) {
        return prefs().edit().putString(Prefs.DIALS, Pure.write(Pure.clean(items))).commit();
    }

    /** 폴더 만들기 (이름이 비었거나 겹치면 false) */
    boolean addFolder(String name) {
        String n = name == null ? "" : name.trim();
        List<Pure.Item> items = all();
        if (!Pure.validFolderName(items, n)) return false;
        items.add(new Pure.Item(n, "", "", true));
        return save(items);
    }

    /** 폴더 지우기 — 안에 있던 사이트는 지우지 않고 홈으로 내림 */
    boolean removeFolder(String name) {
        List<Pure.Item> items = all();
        List<Pure.Item> next = Pure.removeFolder(items, name);
        return next.size() != items.size() && save(next);
    }

    /** 폴더 이름 바꾸기 (안의 사이트도 함께 따라감) */
    boolean renameFolder(String from, String to) {
        String n = to == null ? "" : to.trim();
        List<Pure.Item> items = all();
        if (!Pure.validFolderName(items, n)) return false;
        List<Pure.Item> next = Pure.renameFolder(items, from, n);
        return !next.equals(items) && save(next);
    }

    /** 이 페이지를 바로가기에 추가 (같은 주소가 이미 있으면 그대로 둠) */
    boolean add(String name, String url, String folder) {
        if (url == null || url.isEmpty()) return false;
        List<Pure.Item> items = all();
        if (Pure.find(items, url) != null) return false;
        String f = Pure.folderOrHome(items, folder);
        items.add(new Pure.Item(Pure.title(name, url), url, f, false));
        return save(items);
    }

    /** 바로가기 지우기 (폴더는 이걸로 안 지워짐) */
    boolean remove(String url) {
        List<Pure.Item> items = all();
        List<Pure.Item> next = Pure.remove(items, url);
        return next.size() != items.size() && save(next);
    }

    /** 홈 ↔ 폴더 옮기기 (folder "" = 홈) */
    boolean move(String url, String folder) {
        List<Pure.Item> items = all();
        return save(Pure.move(items, url, Pure.folderOrHome(items, folder)));
    }

    /** 폴더 안 순서 바꾸기: 지금 위치에서 delta칸 (위 = -1, 아래 = +1) */
    boolean moveInFolder(String url, int delta) {
        List<Pure.Item> items = all();
        Pure.Item it = Pure.find(items, url);
        if (it == null || it.folder.isEmpty()) return false;
        List<Pure.Item> in = Pure.in(items, it.folder);
        int from = in.indexOf(it);
        int at = from + delta;
        if (from < 0 || at < 0 || at >= in.size()) return false;
        return save(Pure.reorderIn(items, it.folder, from, at));
    }

    /**
     * 이 페이지를 바로가기에 넣거나 빼기. 넣으면 true, 빼면 false.
     * 어디에 넣을지는 folder ("" = 홈, 없는 폴더 이름이면 홈).
     */
    boolean toggle(String name, String url, String folder) {
        if (isSaved(url)) {
            remove(url);
            return false;
        }
        add(name, url, folder);
        return true;
    }

    /** 홈 화면이 열려 있으면 타일을 다시 그리게 함 (시트에서 고친 내용이 바로 보이도록) */
    void refreshHome() {
        if (MainActivity.isHome(a.currentUrl) && a.web != null) {
            a.web.evaluateJavascript("window.refreshDials && refreshDials()", null);
        }
    }

    // ------------------------------------------------------------------ JSON

    private List<Pure.Item> parse(String raw, boolean backupIfBroken) {
        try {
            return parseStrict(raw);
        } catch (JSONException | RuntimeException e) {
            // 깨진 값이면 원본을 복사해 두고 기본 바로가기로 시작 (앱이 죽지 않게)
            if (backupIfBroken) prefs().edit().putString(Prefs.DIALS_BROKEN, raw).apply();
            try {
                return parseStrict(MainActivity.DEFAULT_DIALS);
            } catch (JSONException ignored) {
                return new ArrayList<>();
            }
        }
    }

    private static List<Pure.Item> parseStrict(String raw) throws JSONException {
        List<Pure.Item> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        JSONArray arr = new JSONArray(raw);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String n = o.optString("n", "").trim();
            String u = o.optString("u", "").trim();
            String f = o.optString("f", "").trim();
            boolean dir = "folder".equals(o.optString("t", ""));
            if (dir) {
                if (!n.isEmpty()) out.add(new Pure.Item(n, "", "", true));
            } else if (!u.isEmpty()) {
                out.add(new Pure.Item(n, u, f, false));
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 순수 로직

    /** 안드로이드 없이 도는 부분 (테스트가 JDK로 돌림 — 여기엔 안드로이드 import 금지) */
    static final class Pure {
        private Pure() {
        }

        /** 바로가기 하나 또는 폴더 하나 */
        static final class Item {
            final String name;
            final String url;    // 폴더면 ""
            final String folder; // "" = 홈 (폴더 항목은 언제나 "")
            final boolean dir;

            Item(String name, String url, String folder, boolean dir) {
                this.name = name == null ? "" : name;
                this.url = url == null ? "" : url;
                this.folder = folder == null ? "" : folder;
                this.dir = dir;
            }

            Item withFolder(String f) {
                return new Item(name, url, f, dir);
            }

            @Override
            public boolean equals(Object o) {
                if (!(o instanceof Item)) return false;
                Item i = (Item) o;
                return dir == i.dir && name.equals(i.name) && url.equals(i.url) && folder.equals(i.folder);
            }

            @Override
            public int hashCode() {
                return (name + "|" + url + "|" + folder + "|" + dir).hashCode();
            }
        }

        /**
         * 홈 그리드에서 타일을 가리키는 키와 같은지 — 폴더는 "folder:이름", 사이트는 주소(느슨한 key 비교).
         * 홈 화면 JS도 같은 규칙으로 키를 만든다 (홈 타일 dataset.key).
         */
        static boolean sameTile(Item i, String key) {
            if (i == null || key == null) return false;
            if (i.dir) return key.equals("folder:" + i.name);
            if (key.startsWith("folder:")) return false;
            return key(i.url).equals(key(key));
        }

        /** 키(폴더 이름 또는 주소)로 홈 타일 찾기 — 폴더 안 사이트도 찾아 준다 */
        static Item byKey(List<Item> all, String key) {
            for (Item i : all) if (sameTile(i, key)) return i;
            return null;
        }

        /** "folder:이름" 키에서 폴더 이름 (폴더 키가 아니면 "") */
        static String folderKeyName(String key) {
            return key != null && key.startsWith("folder:") ? key.substring("folder:".length()) : "";
        }

        /**
         * 홈 타일(사이트 + 폴더 타일) 순서 바꾸기 — fromKey 타일을 결과 목록의 at 자리로.
         * 폴더 안 항목은 배열 자리를 그대로 지켜 안의 순서가 흔들리지 않는다.
         * (드래그해서 손을 놓은 자리 = at. 범위를 넘으면 처음/끝으로 붙인다)
         */
        static List<Item> reorderTop(List<Item> all, String fromKey, int at) {
            List<Item> out = new ArrayList<>(all);
            List<Integer> slots = new ArrayList<>();
            List<Item> tops = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).folder.isEmpty()) {
                    slots.add(i);
                    tops.add(all.get(i));
                }
            }
            int from = -1;
            for (int i = 0; i < tops.size(); i++) if (sameTile(tops.get(i), fromKey)) from = i;
            if (from < 0 || tops.size() < 2 || at == from) return out;
            Item moved = tops.remove(from);
            tops.add(Math.max(0, Math.min(tops.size(), at)), moved);
            for (int k = 0; k < slots.size(); k++) out.set(slots.get(k), tops.get(k));
            return out;
        }

        /** 폴더 안 순서 바꾸기 — 폴더 안 목록 기준 from → at (배열 자리는 그대로) */
        static List<Item> reorderIn(List<Item> all, String folder, int from, int at) {
            List<Item> out = new ArrayList<>(all);
            if (folder == null || folder.isEmpty()) return out;
            List<Integer> slots = new ArrayList<>();
            List<Item> vals = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                Item x = all.get(i);
                if (!x.dir && folder.equals(x.folder)) {
                    slots.add(i);
                    vals.add(x);
                }
            }
            if (from < 0 || from >= vals.size() || vals.size() < 2 || at == from) return out;
            Item moved = vals.remove(from);
            vals.add(Math.max(0, Math.min(vals.size(), at)), moved);
            for (int k = 0; k < slots.size(); k++) out.set(slots.get(k), vals.get(k));
            return out;
        }

        /** 새 폴더에 붙일 이름 — "폴더", 이미 있으면 "폴더 2", "폴더 3" … (20자 이내) */
        static String newFolderName(List<Item> all) {
            List<String> dirs = folders(all);
            if (!dirs.contains("폴더")) return "폴더";
            for (int n = 2; n < 1000; n++) {
                String s = "폴더 " + n;
                if (s.length() > 20) break;
                if (!dirs.contains(s)) return s;
            }
            return "";
        }

        /**
         * 겹쳐 놓기 (홈 그리드에서 사이트 타일을 다른 타일 위에 놓았을 때):
         * - ontoKey 가 폴더 → 그 폴더 맨 끝에 넣는다 (새 폴더를 만들지 않음)
         * - ontoKey 가 다른 홈 사이트 → 둘을 담은 새 폴더를 만들어 그 사이트 자리에 놓는다
         * 폴더를 끌었거나, 대상이 폴더 안 사이트이거나, 같은 타일이면 null (아무것도 안 바꿈).
         */
        static List<Item> group(List<Item> all, String fromKey, String ontoKey) {
            Item from = byKey(all, fromKey);
            if (from == null || from.dir || !from.folder.isEmpty()) return null;
            String ontoFolder = folderKeyName(ontoKey);
            if (!ontoFolder.isEmpty()) {
                if (!hasFolder(all, ontoFolder) || ontoFolder.equals(from.folder)) return null;
                int last = -1;   // 그 폴더 안 마지막 항목의 배열 자리 (없으면 빈 폴더)
                for (int i = 0; i < all.size(); i++) {
                    Item x = all.get(i);
                    if (!x.dir && ontoFolder.equals(x.folder)) last = i;
                }
                List<Item> out = new ArrayList<>();
                for (int i = 0; i < all.size(); i++) {
                    Item x = all.get(i);
                    if (!x.dir && key(x.url).equals(key(from.url))) continue;
                    out.add(x);
                    if (i == last) out.add(from.withFolder(ontoFolder));
                }
                if (last < 0) out.add(from.withFolder(ontoFolder));
                return out;
            }
            Item onto = byKey(all, ontoKey);
            if (onto == null || onto.dir || !onto.folder.isEmpty()) return null;
            if (key(onto.url).equals(key(from.url))) return null;
            String name = newFolderName(all);
            if (name.isEmpty()) return null;
            List<Item> out = new ArrayList<>();
            for (Item x : all) {
                if (!x.dir && key(x.url).equals(key(from.url))) continue;   // 끈 사이트는 그 자리에서 빠짐
                if (!x.dir && key(x.url).equals(key(onto.url))) {
                    out.add(new Item(name, "", "", true));                  // 놓은 자리에 새 폴더
                    out.add(x.withFolder(name));
                    out.add(from.withFolder(name));
                } else {
                    out.add(x);
                }
            }
            return out;
        }

        /** 주소 비교용 키: 소문자 · http/https 무시 · 끝 / 무시 · #… 무시 · utm_, fbclid 같은 추적 값 제거 */
        static String key(String url) {
            if (url == null) return "";
            String s = url.trim().toLowerCase();
            int hash = s.indexOf('#');
            if (hash >= 0) s = s.substring(0, hash);
            if (s.startsWith("https://")) s = s.substring(8);
            else if (s.startsWith("http://")) s = s.substring(7);
            int q = s.indexOf('?');
            if (q >= 0) {
                String base = s.substring(0, q);
                StringBuilder sb = new StringBuilder(base);
                boolean first = true;
                for (String p : s.substring(q + 1).split("&")) {
                    if (p.isEmpty()) continue;
                    String k = p.split("=", 2)[0];
                    if (k.startsWith("utm_") || k.equals("fbclid") || k.equals("gclid")) continue;
                    sb.append(first ? "?" : "&").append(p);
                    first = false;
                }
                s = sb.toString();
            }
            while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
            return s;
        }

        /** 주소에서 호스트 (실패하면 주소 그대로) */
        static String host(String url) {
            if (url == null) return "";
            String s = url.trim();
            int p = s.indexOf("://");
            if (p >= 0) s = s.substring(p + 3);
            int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
            int q = s.indexOf('?');
            if (q >= 0) s = s.substring(0, q);
            if (s.startsWith("www.")) s = s.substring(4);
            return s;
        }

        /** 타일·목록에 쓰는 첫 글자 (모노그램) */
        static String initial(String name, String url) {
            String s = name == null ? "" : name.trim();
            if (s.isEmpty()) s = host(url);
            if (s.isEmpty()) return "?";
            return s.substring(0, 1).toUpperCase();
        }

        /** 저장할 이름: 앞뒤 공백 제거, 비면 호스트, 40자까지 */
        static String title(String name, String url) {
            String s = name == null ? "" : name.trim();
            if (s.isEmpty()) s = host(url);
            if (s.length() > 40) s = s.substring(0, 40);
            return s;
        }

        static List<Item> top(List<Item> all) {
            List<Item> out = new ArrayList<>();
            for (Item i : all) if (i.folder.isEmpty()) out.add(i);
            return out;
        }

        static List<Item> in(List<Item> all, String folder) {
            List<Item> out = new ArrayList<>();
            if (folder == null || folder.isEmpty()) return out;
            for (Item i : all) if (!i.dir && folder.equals(i.folder)) out.add(i);
            return out;
        }

        static List<String> folders(List<Item> all) {
            List<String> out = new ArrayList<>();
            for (Item i : all) if (i.dir && !out.contains(i.name)) out.add(i.name);
            return out;
        }

        static int countIn(List<Item> all, String folder) {
            return in(all, folder).size();
        }

        static Item find(List<Item> all, String url) {
            String k = key(url);
            if (k.isEmpty()) return null;
            for (Item i : all) if (!i.dir && key(i.url).equals(k)) return i;
            return null;
        }

        static boolean hasFolder(List<Item> all, String name) {
            return name != null && folders(all).contains(name);
        }

        /** 폴더 이름이 쓸 수 있는 것인지: 1~20자, 같은 이름 없음 */
        static boolean validFolderName(List<Item> all, String name) {
            String n = name == null ? "" : name.trim();
            if (n.isEmpty() || n.length() > 20) return false;
            return !hasFolder(all, n);
        }

        /** 폴더 이름이 실제로 있으면 그 이름, 아니면 "" (홈) */
        static String folderOrHome(List<Item> all, String folder) {
            String f = folder == null ? "" : folder.trim();
            return hasFolder(all, f) ? f : "";
        }

        /** 없는 폴더를 가리키는 항목은 홈으로 내리고, 같은 주소가 두 번 있으면 뒤엣것을 버림 */
        static List<Item> clean(List<Item> all) {
            List<String> dirs = new ArrayList<>();
            for (Item i : all) if (i.dir && !dirs.contains(i.name)) dirs.add(i.name);
            java.util.HashSet<String> dirSet = new java.util.HashSet<>(dirs);
            List<Item> out = new ArrayList<>();
            // 2.0.82: 바로가기가 1,000~2,000개여도 읽기가 빠르게 — 목록.contains(선형 탐색) 대신 HashSet
            java.util.HashSet<String> urls = new java.util.HashSet<>();
            for (Item i : all) {
                if (i.dir) {
                    if (i.name.isEmpty() || i.name.length() > 20) continue;
                    if (i.name.equals(firstDirName(out, i.name))) continue; // 같은 이름 폴더는 하나만
                    out.add(i);
                } else {
                    if (i.url.isEmpty()) continue;
                    String k = key(i.url);
                    if (!urls.add(k)) continue;
                    out.add(dirSet.contains(i.folder) ? i : i.withFolder(""));
                }
            }
            return out;
        }

        private static String firstDirName(List<Item> items, String name) {
            for (Item i : items) if (i.dir && i.name.equals(name)) return name;
            return null;
        }

        static List<Item> addFolder(List<Item> all, String name) {
            List<Item> out = new ArrayList<>(all);
            if (!validFolderName(out, name)) return out;
            out.add(new Item(name.trim(), "", "", true));
            return out;
        }

        /** 폴더를 지우고, 그 안의 사이트는 홈으로 옮긴다 (사이트는 지우지 않음) */
        static List<Item> removeFolder(List<Item> all, String name) {
            List<Item> out = new ArrayList<>();
            for (Item i : all) {
                if (i.dir && i.name.equals(name)) continue;
                out.add(i.folder.equals(name) ? i.withFolder("") : i);
            }
            return out;
        }

        static List<Item> renameFolder(List<Item> all, String from, String to) {
            List<Item> out = new ArrayList<>();
            for (Item i : all) {
                if (i.dir && i.name.equals(from)) out.add(new Item(to.trim(), "", "", true));
                else if (!i.dir && i.folder.equals(from)) out.add(i.withFolder(to.trim()));
                else out.add(i);
            }
            return out;
        }

        static List<Item> remove(List<Item> all, String url) {
            List<Item> out = new ArrayList<>();
            String k = key(url);
            for (Item i : all) {
                if (!i.dir && key(i.url).equals(k)) continue;
                out.add(i);
            }
            return out;
        }

        static List<Item> move(List<Item> all, String url, String folder) {
            List<Item> out = new ArrayList<>();
            String k = key(url);
            for (Item i : all) {
                out.add(!i.dir && key(i.url).equals(k) ? i.withFolder(folder) : i);
            }
            return out;
        }

        /** JSON 문자열 (저장 형식). org.json 없이 직접 만든다 — 이스케이프까지 테스트로 확인 */
        static String write(List<Item> all) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < all.size(); i++) {
                Item it = all.get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"n\":\"").append(esc(it.name)).append('"');
                if (it.dir) {
                    sb.append(",\"t\":\"folder\"");
                } else {
                    sb.append(",\"u\":\"").append(esc(it.url)).append('"');
                    if (!it.folder.isEmpty()) sb.append(",\"f\":\"").append(esc(it.folder)).append('"');
                }
                sb.append('}');
            }
            return sb.append(']').toString();
        }

        private static String esc(String s) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        sb.append(c < 0x20 ? ' ' : c);
                }
            }
            return sb.toString();
        }
    }
}
