package com.hsh.mybrowser;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.view.ContextMenu;
import android.webkit.CookieManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Base64;
import java.util.Locale;

/**
 * 사진을 길게 눌렀을 때 '구글 렌즈로 검색' (토큰 안 쓰는 방식 — 사용자 요청).
 * 보내는 순서(1.0.104):
 * ① http(s) 사진 주소 + 렌즈 앱 없음(대부분의 최신 폰) → **사진을 받지도 않고** 곧바로
 *    https://www.google.com/searchbyimage?image_url=… 를 브라우저(웹뷰)에 열기.
 *    ※ 1.0.103까지 쓰던 lens.google.com/uploadbyurl?url=…는 구글 서버가 404를 돌려준다(1.0.104에서 바꿈).
 * ② 렌즈 전용 앱(com.google.ar.lens)이 깔려 있으면 사진 원본을 앱이 직접 받아(쿠키·User-Agent·Referer를
 *    붙여서 로그인해야 보이는 인스타그램 사진도) 캐시 폴더(cacheDir/share/lens.확장자)에 저장 → ShareProvider의
 *    content:// 주소로 ACTION_SEND.
 * ③ data: 사진처럼 웹 주소가 없는 사진은 캐시에 저장한 뒤 렌즈 앱, 없으면 공유 창.
 * ※ 구글 앱(com.google.android.googlequicksearchbox)에는 **절대 ACTION_SEND하지 않는다** — 최신 안드로이드/갤럭시에는
 *   단독 렌즈 패키지가 없고, 구글 앱에 사진을 공유하면 렌즈가 아니라 '저장됨·컬렉션에 추가' 시트가 열린다(1.0.103에서 제거).
 * 주소 종류·data: 풀기·MIME·파일 이름·렌즈 웹 주소는 안드로이드 없는 ImageSearch.Pure → tests/ImageSearchCheck.java
 */
final class ImageSearch implements Feature {
    final MainActivity a;

    ImageSearch(MainActivity a) {
        this.a = a;
    }

    static final String LENS_APP = "com.google.ar.lens";                      // 구글 렌즈 전용 앱 (있을 때만 씀)
    // 앱 없이 브라우저에서 — 1.0.104: lens.google.com/uploadbyurl은 404라 구글 이미지 검색 주소로 바꿈
    // (303으로 www.google.com/search?vsrid=…&udm=26 = 렌즈 결과로 넘어간다)
    static final String LENS_WEB = "https://www.google.com/searchbyimage?image_url=";
    static final int MAX_BYTES = 20 * 1024 * 1024; // 20MB 넘는 사진은 거절
    static final String DIR = "share";              // cacheDir 아래 폴더 (ShareProvider가 여기만 내줌)

    private volatile boolean busy;

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /**
     * 안드로이드 클래스를 전혀 쓰지 않는 부분 (tests/ImageSearchCheck.java가 일반 자바로 돌림).
     * ※ 따로 뺀 이유: 바깥 클래스는 Context·안드로이드 예외 등을 써서, 일반 자바에서 읽으면 클래스 검사 중
     *   android.jar의 빈 껍데기 클래스를 읽다가 ClassFormatError가 남. 여기엔 안드로이드 것을 넣지 말 것.
     */
    static final class Pure {
        private Pure() {
        }

        /** 주소 종류: "http"(http·https), "data"(data:image), "blob", "other", 비었으면 null */
        static String kind(String url) {
            if (url == null) return null;
            String u = url.trim().toLowerCase(Locale.ROOT);
            if (u.isEmpty()) return null;
            if (u.startsWith("http://") || u.startsWith("https://")) return "http";
            if (u.startsWith("data:")) return "data";
            if (u.startsWith("blob:")) return "blob";
            return "other";
        }

        /** data: 주소를 푼 결과 */
        static final class Decoded {
            final String mime;
            final byte[] bytes;

            Decoded(String mime, byte[] bytes) {
                this.mime = mime;
                this.bytes = bytes;
            }
        }

        /** data:[mime][;base64],내용 풀기. 사진이 아니거나 망가졌거나 너무 크면 null */
        static Decoded decodeDataUrl(String url) {
            if (url == null || !url.regionMatches(true, 0, "data:", 0, 5)) return null;
            int comma = url.indexOf(',');
            if (comma < 0) return null;
            String meta = url.substring(5, comma).toLowerCase(Locale.ROOT);
            String body = url.substring(comma + 1);
            boolean b64 = false;
            String mime = null;
            String[] parts = meta.split(";");
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i].trim();
                if (i == 0 && p.contains("/")) mime = p;
                else if (p.equals("base64")) b64 = true;
            }
            if ((long) body.length() * 3 / 4 > MAX_BYTES) return null;
            byte[] bytes;
            try {
                bytes = b64 ? Base64.getMimeDecoder().decode(body) : percentDecode(body);
            } catch (Exception e) {
                return null;
            }
            if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) return null;
            String m = chooseMime(mime, bytes);
            return m == null ? null : new Decoded(m, bytes);
        }

        private static byte[] percentDecode(String s) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '%' && i + 2 < s.length()) {
                    out.write(Integer.parseInt(s.substring(i + 1, i + 3), 16));
                    i += 2;
                } else if (c < 0x80) {
                    out.write(c);
                } else {
                    byte[] u = String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    out.write(u, 0, u.length);
                }
            }
            return out.toByteArray();
        }

        /** 파일 앞부분으로 사진 종류 알아내기 (서버가 Content-Type을 틀리게 주는 경우가 많아서). 모르면 null */
        static String sniffMime(byte[] b) {
            if (b == null || b.length < 4) return null;
            int b0 = b[0] & 0xFF, b1 = b[1] & 0xFF, b2 = b[2] & 0xFF, b3 = b[3] & 0xFF;
            if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return "image/jpeg";
            if (b0 == 0x89 && b1 == 'P' && b2 == 'N' && b3 == 'G') return "image/png";
            if (b0 == 'G' && b1 == 'I' && b2 == 'F' && b3 == '8') return "image/gif";
            if (b0 == 'B' && b1 == 'M') return "image/bmp";
            if (b.length >= 12 && b0 == 'R' && b1 == 'I' && b2 == 'F' && b3 == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
            if (b.length >= 12 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
                String brand = new String(b, 8, 4, java.nio.charset.StandardCharsets.US_ASCII);
                if (brand.startsWith("avi")) return "image/avif";
                if (brand.startsWith("hei") || brand.startsWith("mif") || brand.startsWith("hev")) return "image/heic";
            }
            String head = new String(b, 0, Math.min(b.length, 256), java.nio.charset.StandardCharsets.UTF_8)
                    .trim().toLowerCase(Locale.ROOT);
            if (head.startsWith("<svg") || (head.startsWith("<?xml") && head.contains("<svg"))) return "image/svg+xml";
            return null;
        }

        /** Content-Type → image/... (매개변수 뗌). 사진 종류가 아니면 null */
        static String mimeFromContentType(String ct) {
            if (ct == null) return null;
            String m = ct.split(";")[0].trim().toLowerCase(Locale.ROOT);
            return m.startsWith("image/") && m.length() > 6 ? m : null;
        }

        /** 실제 파일 내용이 우선, 모르면 서버가 준 종류. 둘 다 사진이 아니면 null (보내지 않음) */
        static String chooseMime(String contentType, byte[] head) {
            String s = sniffMime(head);
            return s != null ? s : mimeFromContentType(contentType);
        }

        static String extFor(String mime) {
            if (mime == null) return "img";
            switch (mime) {
                case "image/jpeg": case "image/jpg": case "image/pjpeg": return "jpg";
                case "image/png": return "png";
                case "image/gif": return "gif";
                case "image/webp": return "webp";
                case "image/bmp": return "bmp";
                case "image/heic": case "image/heif": return "heic";
                case "image/avif": return "avif";
                case "image/svg+xml": return "svg";
                default: return "img";
            }
        }

        /** 캐시에 저장할 파일 이름 (매번 같은 이름이라 쌓이지 않음) */
        static String fileName(String mime) {
            return "lens." + extFor(mime);
        }

        /**
         * 1.0.103 보내는 길 —
         * "none" = 앱이 받을 수 없는 주소(blob:·file: 등), "web" = 사진을 **받지 않고** 곧바로 브라우저 안 렌즈 웹,
         * "send" = 사진을 받아 렌즈 앱에 보내고(없으면 공유 창) — http(s)는 렌즈 앱이 있을 때만 받는다.
         * ※ http(s) 사진에 렌즈 앱이 없으면(대부분의 최신 폰) 내려받기·공유를 거치지 않고 즉시 렌즈 웹으로 간다.
         *   구글 앱(googlequicksearchbox)에 ACTION_SEND하면 렌즈가 아니라 '컬렉션에 추가'가 열려서 그 길은 없다.
         */
        static String route(String url, boolean lensApp) {
            String k = kind(url);
            if (k == null || "blob".equals(k) || "other".equals(k)) return "none";
            if ("http".equals(k) && !lensApp) return "web";
            return "send";
        }

        /**
         * 구글 렌즈 웹 주소 — 렌즈 앱이 없거나 사진을 못 받았을 때 브라우저 안에서 바로 렌즈 검색
         * (1.0.103부터 http(s) 사진의 기본 경로). 1.0.104부터 searchbyimage 엔드포인트(구글 서버가 303으로 렌즈 결과로 넘김).
         * http·https 사진 주소만(data:·blob:는 렌즈 웹이 읽을 수 없어 null). 주소는 통째로 인코딩해 넘긴다.
         */
        static String lensWebUrl(String imageUrl) {
            if (!"http".equals(kind(imageUrl))) return null;
            try {
                return LENS_WEB + URLEncoder.encode(imageUrl.trim(), "UTF-8");
            } catch (UnsupportedEncodingException e) {   // UTF-8은 늘 있지만 계약상 확인
                return null;
            }
        }

        /** 파일 이름 → MIME (ShareProvider.getType) */
        static String mimeForName(String name) {
            if (name == null) return null;
            String n = name.toLowerCase(Locale.ROOT);
            int dot = n.lastIndexOf('.');
            String ext = dot < 0 ? "" : n.substring(dot + 1);
            switch (ext) {
                case "jpg": case "jpeg": return "image/jpeg";
                case "png": return "image/png";
                case "gif": return "image/gif";
                case "webp": return "image/webp";
                case "bmp": return "image/bmp";
                case "heic": return "image/heic";
                case "avif": return "image/avif";
                case "svg": return "image/svg+xml";
                case "txt": return "text/plain";   // 1.0.2 광고 데이터 추출(.txt) 공유
                default: return "application/octet-stream";
            }
        }

        /** ShareProvider가 내줄 수 있는 이름인지: 폴더 없이 글자·숫자·._- 만, ..·숨김 파일 안 됨 (경로 탈출 막기) */
        static boolean isSafeName(String name) {
            if (name == null || name.isEmpty() || name.length() > 64) return false;
            if (name.startsWith(".") || name.contains("..")) return false;
            for (int i = 0; i < name.length(); i++) {
                char c = name.charAt(i);
                boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                        || c == '.' || c == '_' || c == '-';
                if (!ok) return false;
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ 메뉴

    /** 사진 길게 누르기 메뉴에 항목 추가 (BrowserWebView.onCreateContextMenu에서 부름) */
    void addMenuItem(ContextMenu menu, String imageUrl) {
        menu.add("🔍 구글 렌즈로 검색").setOnMenuItemClickListener(i -> {
            search(imageUrl);
            return true;
        });
    }

    // ------------------------------------------------------------------ 받기 → 저장 → 보내기

    void search(String imageUrl) {
        // 1.0.103: http(s) 사진은 렌즈 앱이 있을 때만 사진을 받아 보낸다. 렌즈 앱이 없는 최신 폰(폴드8)에서는
        // 사진 내려받기·공유를 거치지 않고 곧바로 브라우저 안 렌즈 웹으로 간다(기다림 없이 즉시).
        // 구글 앱(googlequicksearchbox)에 ACTION_SEND하면 렌즈가 아니라 '저장됨·컬렉션에 추가'가 열려서 그 길은 없앴다.
        String route = Pure.route(imageUrl, isInstalled(LENS_APP));
        if ("none".equals(route)) {
            a.toast("이 사진은 앱이 받을 수 없는 주소예요. 화면을 캡처해서 렌즈로 검색해 보세요");
            return;
        }
        if ("web".equals(route)) {
            a.toast("구글 렌즈로 검색 중…");
            if (!openLensWeb(imageUrl)) a.toast("구글 렌즈를 열지 못했어요");
            return;
        }
        if (busy) {
            a.toast("사진을 보내는 중이에요…");
            return;
        }
        busy = true;
        final String k = Pure.kind(imageUrl);
        final String ua = a.web.getSettings().getUserAgentString();
        final String referer = "http".equals(Pure.kind(a.currentUrl)) ? a.currentUrl : null;
        a.toast("사진을 구글 렌즈로 보내는 중…");
        new Thread(() -> {
            String err = null;
            File file = null;
            String mime = null;
            try {
                Pure.Decoded d = "data".equals(k) ? Pure.decodeDataUrl(imageUrl) : fetch(imageUrl, ua, referer);
                if (d == null) {
                    err = "사진을 받지 못했어요 (사이트가 막았거나 사진이 아니에요)";
                } else {
                    mime = d.mime;
                    file = save(d);
                }
            } catch (TooBig e) {
                err = "사진이 너무 커요 (20MB 넘음)";
            } catch (Exception | OutOfMemoryError e) {
                err = "사진을 받지 못했어요";
            }
            final String fErr = err;
            final File fFile = file;
            final String fMime = mime;
            a.runOnUiThread(() -> {
                busy = false;
                if (a.isDestroyed() || a.isFinishing()) return;
                if (fErr != null || fFile == null) {
                    // 사진을 못 받아도 http(s) 주소가 있으면 브라우저 안 렌즈 검색으로 (사이트가 앱의 내려받기를 막는 경우)
                    if (openLensWeb(imageUrl)) return;
                    a.toast(fErr != null ? fErr : "사진을 받지 못했어요");
                } else {
                    send(fFile, fMime, imageUrl);
                }
            });
        }, "myb-lens").start();
    }

    private static final class TooBig extends Exception {
    }

    /** http(s) 사진 받기: 로그인 쿠키·User-Agent·Referer를 붙임. 넘겨주기(redirect)는 직접 따라감(http↔https 포함) */
    private static Pure.Decoded fetch(String url, String ua, String referer) throws Exception {
        String cur = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                if (ua != null) c.setRequestProperty("User-Agent", ua);
                // HTTPS → HTTP 다운그레이드 리다이렉트 시 Referer 노출 방지
                if (referer != null && !(referer.startsWith("https://") && cur.startsWith("http://"))) {
                    c.setRequestProperty("Referer", referer);
                }
                c.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                String cookie = CookieManager.getInstance().getCookie(cur);
                if (cookie != null && !cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null) return null;
                    cur = new URL(new URL(cur), loc).toString();
                    if (!"http".equals(Pure.kind(cur))) return null;
                    continue;
                }
                if (code != 200) return null;
                if (c.getContentLengthLong() > MAX_BYTES) throw new TooBig();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_BYTES) throw new TooBig();
                    }
                }
                byte[] bytes = out.toByteArray();
                String mime = Pure.chooseMime(c.getContentType(), bytes);
                return mime == null || bytes.length == 0 ? null : new Pure.Decoded(mime, bytes);
            } finally {
                c.disconnect();
            }
        }
        return null;
    }

    /** cacheDir/share/에 저장. 예전 파일은 지워 하나만 남김 */
    private File save(Pure.Decoded d) throws Exception {
        File dir = new File(a.getCacheDir(), DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("폴더");
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        File f = new File(dir, Pure.fileName(d.mime));
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(d.bytes);
        }
        return f;
    }

    private void send(File f, String mime, String imageUrl) {
        Uri uri = Uri.parse("content://" + ShareProvider.authority(a) + "/" + f.getName());
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType(mime);
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(new ClipData("사진", new String[]{mime}, new ClipData.Item(uri)));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // ① 구글 렌즈 전용 앱이 깔려 있으면 그쪽으로 (구글 앱에는 보내지 않는다 — 렌즈가 아니라 컬렉션 저장이 열림)
        if (isInstalled(LENS_APP) && trySend(send, LENS_APP)) return;
        // ② 브라우저 안에서 구글 렌즈 웹 검색으로 (http(s) 사진 주소가 있을 때 — 앱 설치와 상관없이 늘 됨)
        if (openLensWeb(imageUrl)) return;
        // ③ data: 사진처럼 웹에 있는 주소가 없으면 예전처럼 공유 창
        try {
            a.startActivity(Intent.createChooser(send, "구글 렌즈로 검색할 앱 고르기"));
        } catch (ActivityNotFoundException e) {
            a.toast("사진을 받을 앱이 없어요");
        }
    }

    /** 그 패키지로 이 사진 공유를 보내 본다. 못 받으면 false */
    private boolean trySend(Intent send, String pkg) {
        try {
            a.startActivity(new Intent(send).setPackage(pkg));
            return true;
        } catch (ActivityNotFoundException | SecurityException ignored) {
            return false;
        }
    }

    /** 브라우저 안에서 구글 렌즈 웹 검색을 연다. http(s) 사진 주소일 때만 (Pure.lensWebUrl) */
    private boolean openLensWeb(String imageUrl) {
        String web = Pure.lensWebUrl(imageUrl);
        if (web == null) return false;
        try {
            a.web.loadUrl(web);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 패키지 설치 여부 */
    private boolean isInstalled(String pkg) {
        try {
            a.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
