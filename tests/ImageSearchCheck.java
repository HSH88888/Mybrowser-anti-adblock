package com.hsh.mybrowser;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 사진 → 구글 렌즈(ImageSearch)의 주소 종류·보내는 길·data: 풀기·MIME·파일 이름 검사 확인 — 안드로이드 없이 돎.
 * 실행: bash tools/check_compile.sh (컴파일 확인 뒤 이어서 실행됨)
 */
public class ImageSearchCheck {
    static int pass, fail;

    static void eq(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (ok) pass++;
        else fail++;
        System.out.println((ok ? "  PASS " : "  FAIL ") + name + (ok ? "" : "  → 기대 " + want + ", 실제 " + got));
    }

    public static void main(String[] args) throws Exception {
        System.out.println("사진 → 구글 렌즈 (ImageSearch)");
        eq("https 주소", "http", ImageSearch.Pure.kind("https://scontent.cdninstagram.com/a.jpg"));
        eq("http 대문자", "http", ImageSearch.Pure.kind("HTTP://x.com/a.png"));
        eq("data 주소", "data", ImageSearch.Pure.kind("data:image/png;base64,AAAA"));
        eq("blob 주소", "blob", ImageSearch.Pure.kind("blob:https://www.instagram.com/1234"));
        eq("file 주소는 못 받음", "other", ImageSearch.Pure.kind("file:///sdcard/a.jpg"));
        eq("빈 주소", null, ImageSearch.Pure.kind("  "));
        eq("null 주소", null, ImageSearch.Pure.kind(null));

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0};
        String pngUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
        ImageSearch.Pure.Decoded d = ImageSearch.Pure.decodeDataUrl(pngUrl);
        eq("data: PNG 풀기 — 종류", "image/png", d == null ? null : d.mime);
        eq("data: PNG 풀기 — 크기", 10, d == null ? null : d.bytes.length);
        byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};
        d = ImageSearch.Pure.decodeDataUrl("data:image/png;base64," + Base64.getEncoder().encodeToString(jpg));
        eq("data: 적힌 종류보다 실제 내용 우선", "image/jpeg", d == null ? null : d.mime);
        d = ImageSearch.Pure.decodeDataUrl("data:image/svg+xml,%3Csvg%20xmlns%3D%22x%22%3E%3C%2Fsvg%3E");
        eq("data: base64 아닌 SVG", "image/svg+xml", d == null ? null : d.mime);
        eq("data: SVG 내용", "<svg xmlns=\"x\"></svg>",
                d == null ? null : new String(d.bytes, StandardCharsets.UTF_8));
        eq("data: 사진이 아님", null, ImageSearch.Pure.decodeDataUrl("data:text/html;base64,"
                + Base64.getEncoder().encodeToString("<html>".getBytes(StandardCharsets.UTF_8))));
        eq("data: 망가진 base64", null, ImageSearch.Pure.decodeDataUrl("data:image/png;base64,@@@@"));
        eq("data: 쉼표 없음", null, ImageSearch.Pure.decodeDataUrl("data:image/png;base64"));
        eq("data: 아님", null, ImageSearch.Pure.decodeDataUrl("https://x.com/a.png"));

        eq("WEBP 알아내기", "image/webp", ImageSearch.Pure.sniffMime(new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'}));
        eq("GIF 알아내기", "image/gif", ImageSearch.Pure.sniffMime("GIF89a".getBytes(StandardCharsets.US_ASCII)));
        eq("AVIF 알아내기", "image/avif", ImageSearch.Pure.sniffMime(new byte[]{0, 0, 0, 0x1c, 'f', 't', 'y', 'p', 'a', 'v', 'i', 'f'}));
        eq("HEIC 알아내기", "image/heic", ImageSearch.Pure.sniffMime(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c'}));
        eq("모르는 내용", null, ImageSearch.Pure.sniffMime("hello world".getBytes(StandardCharsets.US_ASCII)));
        eq("Content-Type 매개변수 뗌", "image/jpeg", ImageSearch.Pure.mimeFromContentType("Image/JPEG; charset=binary"));
        eq("Content-Type 사진 아님", null, ImageSearch.Pure.mimeFromContentType("text/html; charset=utf-8"));
        eq("내용을 모르면 Content-Type", "image/webp", ImageSearch.Pure.chooseMime("image/webp", new byte[]{1, 2, 3, 4}));
        eq("둘 다 사진 아님 → 안 보냄", null, ImageSearch.Pure.chooseMime("text/html", "<html>".getBytes(StandardCharsets.US_ASCII)));

        eq("파일 이름 jpg", "lens.jpg", ImageSearch.Pure.fileName("image/jpeg"));
        eq("파일 이름 모르는 종류", "lens.img", ImageSearch.Pure.fileName("image/x-icon"));
        eq("이름 → MIME", "image/webp", ImageSearch.Pure.mimeForName("lens.webp"));
        eq("이름 → MIME 모름", "application/octet-stream", ImageSearch.Pure.mimeForName("lens.img"));

        eq("안전한 이름", true, ImageSearch.Pure.isSafeName("lens.jpg"));
        eq("경로 탈출 ../", false, ImageSearch.Pure.isSafeName("../shared_prefs/settings.xml"));
        eq("..만", false, ImageSearch.Pure.isSafeName(".."));
        eq("폴더 구분자", false, ImageSearch.Pure.isSafeName("a/b.jpg"));
        eq("역슬래시", false, ImageSearch.Pure.isSafeName("a\\b.jpg"));
        eq("숨김 파일", false, ImageSearch.Pure.isSafeName(".hidden"));
        eq("빈 이름", false, ImageSearch.Pure.isSafeName(""));
        eq("한글·공백", false, ImageSearch.Pure.isSafeName("사진 1.jpg"));

        // 1.0.103: http(s) 사진은 렌즈 앱이 있을 때만 받아서 보내고, 없으면(대부분의 최신 폰) 사진을 받지 않고
        //          곧바로 브라우저 안 렌즈 웹. 구글 앱에 ACTION_SEND하는 길은 없다.
        eq("보내는 길 — 렌즈 앱 없음 + https", "web", ImageSearch.Pure.route("https://ex.com/a.jpg", false));
        eq("보내는 길 — 렌즈 앱 없음 + http", "web", ImageSearch.Pure.route("http://ex.com/a.png", false));
        eq("보내는 길 — 렌즈 앱 있음 + https", "send", ImageSearch.Pure.route("https://ex.com/a.jpg", true));
        eq("보내는 길 — 렌즈 앱 없음 + data: (웹 주소가 없어 공유 창)", "send",
                ImageSearch.Pure.route("data:image/png;base64,AAAA", false));
        eq("보내는 길 — 렌즈 앱 있음 + data:", "send", ImageSearch.Pure.route("data:image/png;base64,AAAA", true));
        eq("보내는 길 — blob:은 어느 쪽도 아님", "none", ImageSearch.Pure.route("blob:https://x.com/1", true));
        eq("보내는 길 — file:은 어느 쪽도 아님", "none", ImageSearch.Pure.route("file:///sdcard/a.jpg", true));
        eq("보내는 길 — null", "none", ImageSearch.Pure.route(null, true));
        eq("보내는 길 — 빈 주소", "none", ImageSearch.Pure.route("  ", false));

        // 1.0.104: 렌즈 웹 주소 — 렌즈 앱이 없거나 사진을 못 받았을 때 브라우저로 여는 구글 이미지(렌즈) 검색 주소
        //          (1.0.103까지 쓰던 lens.google.com/uploadbyurl은 구글 서버가 404를 돌려줘 바꿈)
        eq("렌즈 웹 주소",
                "https://www.google.com/searchbyimage?image_url=https%3A%2F%2Fex.com%2Fa.jpg%3Fx%3D1%26y%3D2",
                ImageSearch.Pure.lensWebUrl("https://ex.com/a.jpg?x=1&y=2"));
        eq("렌즈 웹 주소 — http도 됨",
                "https://www.google.com/searchbyimage?image_url=" + java.net.URLEncoder.encode("http://ex.com/a.png", "UTF-8"),
                ImageSearch.Pure.lensWebUrl("http://ex.com/a.png"));
        eq("렌즈 웹 주소 — 앞뒤 공백 뗌",
                ImageSearch.Pure.lensWebUrl("https://ex.com/a.png"), ImageSearch.Pure.lensWebUrl("  https://ex.com/a.png "));
        eq("렌즈 웹 주소 — 한글 주소 인코딩",
                "https://www.google.com/searchbyimage?image_url="
                        + java.net.URLEncoder.encode("https://ex.com/사진.jpg", "UTF-8"),
                ImageSearch.Pure.lensWebUrl("https://ex.com/사진.jpg"));
        eq("렌즈 웹 주소 — data:는 없음", null, ImageSearch.Pure.lensWebUrl("data:image/png;base64,AAAA"));
        eq("렌즈 웹 주소 — blob:은 없음", null, ImageSearch.Pure.lensWebUrl("blob:https://x.com/1"));
        eq("렌즈 웹 주소 — null", null, ImageSearch.Pure.lensWebUrl(null));
        eq("렌즈 웹 주소 — 빈 주소", null, ImageSearch.Pure.lensWebUrl("  "));
        eq("렌즈 웹 주소는 https", true,
                ImageSearch.Pure.lensWebUrl("https://x.com/a.jpg").startsWith("https://www.google.com/searchbyimage?image_url="));
        eq("렌즈 웹 주소에 404 나던 uploadbyurl이 없음", false,
                ImageSearch.Pure.lensWebUrl("https://x.com/a.jpg").contains("lens.google.com"));
        eq("렌즈 웹 주소에 사진 주소가 통째로 들어감", true,
                ImageSearch.Pure.lensWebUrl("https://x.com/a.jpg").endsWith("image_url=" + java.net.URLEncoder.encode("https://x.com/a.jpg", "UTF-8")));

        System.out.println(pass + "/" + (pass + fail) + " 통과");
        System.exit(fail == 0 ? 0 : 1);
    }
}
