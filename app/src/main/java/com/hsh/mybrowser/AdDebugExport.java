package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 1.0.2 — 「광고 데이터 추출」 버튼: 한 번 누르면 지금 페이지·최근 요청·DOM 광고 의심 요소를 한 글(.txt)로 모아
 * 클립보드에 바로 복사하고, [클립보드 복사]·[파일 저장/공유] 카드를 띄운다.
 *
 * <p>흐름(모두 UI 스레드):
 * <ol>
 *   <li>기본 정보(시각 KST·버전·주소·제목·광고 차단 상태·필터 목록·코스메틱 CSS)를 모은다.</li>
 *   <li>{@code web.evaluateJavascript}(UI 스레드)로 페이지의 iframe·광고 의심 DOM·코스메틱 style 태그를 JSON으로 받는다.
 *       응답이 늦거나 없으면 1.5초 뒤 DOM 없이 그래도 내보낸다(요청 기록만으로도 쓸모 있다).</li>
 *   <li>{@link AdDebugLog#buildReport}로 글을 만들고 → 클립보드 복사 → 요약 카드.</li>
 * </ol>
 * 공유는 기존 {@link ShareProvider}(cacheDir/share/)의 content:// 주소 + ACTION_SEND — 파일(.txt)과 글을 함께 보낸다.
 * 요청 기록은 {@code BrowserWebView.shouldInterceptRequest}(IO 스레드)가 {@link AdDebugLog#record}로 남긴 것.
 *
 * <p>이 클래스는 Feature가 아니다 — {@link MenuDialogs#handle}이 버튼을 눌렀을 때 {@link #start}만 부른다
 * (MainActivity 필드를 만들면 static_checks가 기능 도우미로 보고 features 목록을 요구한다).
 */
final class AdDebugExport {

    static final int TIMEOUT_MS = 1500;

    private AdDebugExport() {
    }

    /**
     * 페이지 안에서 도는 스냅샷 스크립트 — 결과는 JSON 글(JSON.stringify, 한 줄에 1칸 들여쓰기).
     * · 주소는 Java {@code AdDebugLog.Pure.cleanUrl}과 같은 규칙으로 값·#조각·아이디:비밀번호를 지운다.
     * · iframe 최대 30개 + 의심 요소와 합쳐 최대 80개.
     * · 광고 패턴: ad·ads·advert·banner·sponsor·popup·floating·coupang·kakao·adsbygoogle·taboola·outbrain·mgid·
     *   criteo·doubleclick·googlesyndication·dfp·nam·adfit·adpopcorn (짧은 말은 낱말이 정확히 같을 때만).
     * · 1.0.3 — 유튜브 스크럽 스크립트(yt_ad_scrub.js)가 있으면 out.ytAd 에 스크럽 횟수·지금 광고 여부
     *   (window.__mybYtAdScrubInfo)를 적는다 — 다음 로그에서 무엇이 남았는지 가린다.
     * · 1.0.6 — out.ytAd 에 지연 계측도 함께 실린다: timings(최근 20건 fetch 구간 시간 netMs·textMs·scrubMs·bytes·fields) ·
     *   videoEvents(최근 25건 &lt;video&gt; 수명주기 rs·ns·ct·dur·paused·muted). __mybYtAdScrubInfo() 결과를 잘라내지 않고
     *   그대로 직렬화한다(AdDebugLog.buildReport 도 DOM 스냅샷 글을 그대로 붙인다).
     */
    static final String SNAPSHOT_JS =
            "(function(){try{"
            + "function cu(u){if(!u)return '';u=String(u);"
            + "if(/^(data|blob|javascript):/i.test(u))return u.slice(0,8)+'…';"
            + "var h=u.indexOf('#');if(h>=0)u=u.slice(0,h);"
            + "var s='';var i=u.indexOf('://');var rest=u;"
            + "if(i>=0){s=u.slice(0,i+3).toLowerCase();rest=u.slice(i+3);}"
            + "var q=rest.indexOf('?');var sl=rest.indexOf('/');"
            + "var auth,pq='';"
            + "if(sl<0&&q<0){auth=rest;}"
            + "else if(sl<0){auth=rest.slice(0,q);pq=rest.slice(q);}"
            + "else if(q<0||sl<q){auth=rest.slice(0,sl);pq=rest.slice(sl);}"
            + "else{auth=rest.slice(0,q);pq=rest.slice(q);}"
            + "var at=auth.lastIndexOf('@');if(at>=0)auth=auth.slice(at+1);"
            + "auth=auth.toLowerCase();"
            + "var path='',keys=[];"
            + "if(pq){var qq=pq.indexOf('?');path=qq<0?pq:pq.slice(0,qq);"
            + "if(qq>=0){var parts=pq.slice(qq+1).split('&');"
            + "for(var k=0;k<parts.length&&keys.length<8;k++){var key=parts[k].split('=')[0];if(key)keys.push(key);}}}"
            + "var out=s+auth+path;if(keys.length)out+='?'+keys.join('&');"
            + "if(out.length>200)out=out.slice(0,200)+'…';return out;}"
            + "function host(u){if(!u)return '';u=String(u);var i=u.indexOf('://');var rest=i>=0?u.slice(i+3):u;"
            + "var e=rest.search(/[\\/?#]/);if(e>=0)rest=rest.slice(0,e);"
            + "var at=rest.lastIndexOf('@');if(at>=0)rest=rest.slice(at+1);"
            + "var c=rest.indexOf(':');if(c>=0)rest=rest.slice(0,c);return rest.toLowerCase();}"
            + "var SHORT={ad:1,ads:1,advert:1,dfp:1,nam:1};"
            + "var LONG=['advert','banner','sponsor','popup','floating','coupang','kakao','adsbygoogle','taboola',"
            + "'outbrain','mgid','criteo','doubleclick','googlesyndication','adfit','adpopcorn'];"
            + "function hit(s){var t=String(s||'').toLowerCase().split(/[^a-z0-9]+/);"
            + "for(var i=0;i<t.length;i++){if(!t[i])continue;if(SHORT[t[i]])return true;"
            + "for(var j=0;j<LONG.length;j++){if(t[i].indexOf(LONG[j])>=0)return true;}}return false;}"
            + "function suspect(tag,id,cls,src,href){if(hit(id)||hit(cls))return true;"
            + "if(src&&hit(host(src)+'/'+String(src).split(/[?#]/)[0]))return true;"
            + "if(href&&hit(host(href)+'/'+String(href).split(/[?#]/)[0]))return true;return false;}"
            + "function size(el){try{var r=el.getBoundingClientRect();return {w:Math.round(r.width),h:Math.round(r.height)};}catch(e){return {w:0,h:0};}}"
            + "function visible(el){try{var r=el.getBoundingClientRect();if(r.width<=0||r.height<=0)return false;"
            + "var st=window.getComputedStyle(el);if(st.display==='none'||st.visibility==='hidden')return false;"
            + "if(parseFloat(st.opacity||'1')<=0)return false;return true;}catch(e){return false;}}"
            + "var out={url:cu(location.href),title:String(document.title||'').slice(0,200),"
            + "counts:{elements:0,scripts:0,images:0,iframes:0},iframes:[],suspects:[],"
            + "cosmetic:{found:false,length:0,selectors:0}};"
            + "try{out.counts.elements=document.getElementsByTagName('*').length;}catch(e){}"
            + "try{out.counts.scripts=document.scripts?document.scripts.length:0;}catch(e){}"
            + "try{out.counts.images=document.images?document.images.length:0;}catch(e){}"
            + "var MAX=80;var ifr=document.getElementsByTagName('iframe');out.counts.iframes=ifr.length;"
            + "for(var i=0;i<ifr.length&&out.iframes.length<30;i++){var e=ifr[i];var sz=size(e);"
            + "out.iframes.push({src:cu(e.src||e.getAttribute('src')||''),id:String(e.id||'').slice(0,80),"
            + "cls:String(typeof e.className==='string'?e.className:'').slice(0,80),w:sz.w,h:sz.h,visible:visible(e)});}"
            + "var all=document.querySelectorAll('script,img,a,div,ins,aside');var limit=MAX-out.iframes.length;"
            + "for(var n=0;n<all.length&&out.suspects.length<limit;n++){var el=all[n];"
            + "var id=el.id||'';var cls=typeof el.className==='string'?el.className:'';"
            + "var src=el.getAttribute('src')||'';var href=el.getAttribute('href')||'';"
            + "if(!suspect(el.tagName,id,cls,src,href))continue;var b=size(el);"
            + "out.suspects.push({tag:String(el.tagName||'').toLowerCase(),id:String(id).slice(0,80),"
            + "cls:String(cls).slice(0,80),src:cu(src),href:cu(href),w:b.w,h:b.h,visible:visible(el)});}"
            + "var st=document.getElementById('myb-adblock-css');"
            + "if(st){var css=st.textContent||'';var head=css.split('{')[0];"
            + "out.cosmetic={found:true,length:css.length,selectors:head?head.split(',').length:0};}"
            + "try{if(typeof window.__mybYtAdScrubInfo==='function'){out.ytAd=window.__mybYtAdScrubInfo();}}catch(e){}"
            + "return JSON.stringify(out,null,1);"
            + "}catch(err){return JSON.stringify({error:String(err)});}})()";

    /** 버튼을 눌렀을 때 — UI 스레드에서 부른다 */
    static void start(final MainActivity a) {
        if (a == null || a.isFinishing() || a.isDestroyed() || a.web == null) return;
        final long now = System.currentTimeMillis();
        String pageUrl = a.currentUrl;
        String title = "";
        try {
            String u = a.web.getUrl();
            if (u != null && !u.isEmpty()) pageUrl = u;
            String t = a.web.getTitle();
            if (t != null) title = t;
        } catch (RuntimeException ignored) {
        }

        final AdDebugLog.Meta meta = new AdDebugLog.Meta();
        meta.timeKst = AdDebugLog.kst(now) + " KST";
        meta.appVersion = versionText(a);
        meta.packageName = a.getPackageName();
        meta.pageUrl = AdDebugLog.Pure.cleanUrl(pageUrl);
        meta.pageTitle = title;
        meta.adblockOn = a.adblockOn;
        meta.filterStatus = a.adblock.debugFilterStatus();
        meta.cosmeticStatus = a.adblock.debugCosmeticStatus();
        meta.blockedOnPage = a.adblock.blockedOnPage.get();
        meta.blockedTotal = a.adblock.blockedTotal.get();

        final boolean[] done = {false};
        final String[] snap = {null};
        final Runnable complete = new Runnable() {
            @Override
            public void run() {
                if (done[0]) return;
                done[0] = true;
                String report = AdDebugLog.buildReport(meta, snap[0]);
                deliver(a, report, snap[0], now);
            }
        };
        // 응답이 늦거나 없으면 DOM 없이 그래도 내보낸다 — 사용자가 버튼을 눌렀는데 아무 일도 없으면 안 된다
        a.ui.postDelayed(complete, TIMEOUT_MS);
        try {
            a.web.evaluateJavascript(SNAPSHOT_JS, value -> {
                snap[0] = decodeSnapshot(value);
                a.ui.post(complete);
            });
        } catch (RuntimeException e) {
            snap[0] = null;
            a.ui.post(complete);
        }
    }

    /** evaluateJavascript는 JS 문자열을 JSON 문자열 리터럴로 감싸 돌려준다 → 풀어서 JSON 글만 꺼낸다 */
    static String decodeSnapshot(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return null;
        try {
            Object o = new JSONTokener(value).nextValue();
            if (o instanceof String) {
                String s = (String) o;
                return s.trim().isEmpty() ? null : s;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String versionText(MainActivity a) {
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            long code;
            if (android.os.Build.VERSION.SDK_INT >= 28) code = pi.getLongVersionCode();
            else code = pi.versionCode;
            return (pi.versionName == null ? "?" : pi.versionName) + " (versionCode " + code + ")";
        } catch (Exception e) {
            return "?";
        }
    }

    private static String domSummary(String snapshot) {
        if (snapshot == null) return "DOM 스냅샷 없음";
        try {
            JSONObject o = new JSONObject(snapshot);
            if (o.has("error")) return "DOM 스냅샷 오류: " + o.optString("error");
            int iframes = o.optJSONArray("iframes") == null ? 0 : o.optJSONArray("iframes").length();
            int suspects = o.optJSONArray("suspects") == null ? 0 : o.optJSONArray("suspects").length();
            JSONObject cos = o.optJSONObject("cosmetic");
            String css = cos != null && cos.optBoolean("found")
                    ? " · 광고 숨김 스타일 " + cos.optInt("selectors") + "개 선택자" : " · 광고 숨김 스타일 없음";
            return "iframe " + iframes + "개 · 의심 요소 " + suspects + "개" + css;
        } catch (Exception e) {
            return "DOM 스냅샷 포함";
        }
    }

    /** 클립보드에 바로 복사하고 요약 카드([클립보드 복사]·[파일 저장/공유])를 띄운다 */
    private static void deliver(final MainActivity a, final String report, String snapshot, final long now) {
        if (a.isFinishing() || a.isDestroyed()) return;
        ClipboardManager cb = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("광고 데이터", report));
        a.toast("광고 데이터를 클립보드에 복사했어요");

        String msg = "최근 요청 " + AdDebugLog.total() + "건 (막음 " + AdDebugLog.blocked()
                + " · 통과 " + AdDebugLog.allowed() + ")\n"
                + domSummary(snapshot) + "\n"
                + "내보낸 글 " + report.length() + "자\n\n"
                + "클립보드에 복사했어요.\n광고가 뜬 화면에서 뽑은 이 내용을 그대로 보내 주세요.";

        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "광고 데이터 추출", 17));
        TextView body = SheetUi.askText(a, msg);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = a.dp(10);
        card.addView(body, blp);

        LinearLayout row = SheetUi.buttons(a, "클립보드 복사", v -> {
                    ClipboardManager c = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (c != null) c.setPrimaryClip(ClipData.newPlainText("광고 데이터", report));
                    a.toast("복사했어요");
                },
                "파일 저장/공유", a.accent(), a.onAccent(), v -> share(a, report, now));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        card.addView(row, rlp);

        Dialog d = SheetUi.cardDialog(a, card);
        d.show();
    }

    /** cacheDir/share/ad-debug-…txt 로 저장하고 ACTION_SEND(파일 + 글)로 고르기 창 */
    static void share(MainActivity a, String report, long now) {
        File f = save(a, report, now);
        if (f == null) {
            a.share(report);   // 파일을 못 쓰면 글만 공유
            return;
        }
        Uri uri = Uri.parse("content://" + ShareProvider.authority(a) + "/" + f.getName());
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TEXT, report);
        send.putExtra(Intent.EXTRA_SUBJECT, "MyBrowser Anti AdBlock 광고 데이터");
        send.setClipData(new ClipData("광고 데이터", new String[]{"text/plain"}, new ClipData.Item(uri)));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(send, "광고 데이터 보내기"));
        } catch (ActivityNotFoundException e) {
            a.toast("공유할 앱이 없어요 — 클립보드를 써 주세요");
        }
    }

    /** cacheDir/share/에 UTF-8 .txt로 저장 (예전 ad-debug-*.txt는 지우고 하나만 남김) */
    static File save(MainActivity a, String report, long now) {
        try {
            File dir = new File(a.getCacheDir(), ImageSearch.DIR);
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File[] old = dir.listFiles();
            if (old != null) {
                for (File o : old) {
                    String n = o.getName();
                    if (n.startsWith("ad-debug-") && n.endsWith(".txt")) o.delete();
                }
            }
            String stamp = AdDebugLog.kst(now).replace("-", "").replace(" ", "-").replace(":", "");
            String name = "ad-debug-" + stamp + ".txt";   // ad-debug-20261222-083800.txt
            if (!ImageSearch.Pure.isSafeName(name)) return null;
            File f = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(report.getBytes(StandardCharsets.UTF_8));
            }
            return f;
        } catch (Exception e) {
            return null;
        }
    }
}
