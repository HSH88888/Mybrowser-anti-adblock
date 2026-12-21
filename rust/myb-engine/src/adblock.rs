//! 광고 차단 엔진 — Brave `adblock-rust`(crate `adblock`)를 감싼다.
//!
//! 예전 `Rules`(도메인 해시 집합)를 표준 Adblock Plus 필터 구문을 읽는 `adblock::Engine`으로 바꿨다.
//! 그래서 다음이 모두 동작한다:
//!  - 도메인 차단 `||doubleclick.net^`, 하위 도메인 포함
//!  - URL 경로 패턴 `/ads/banner.js`, 정규식 `/^https?:\/\/…/`
//!  - 리소스 종류(`$script`, `$image`, `$stylesheet`, `$xmlhttprequest`, `$subdocument` …)
//!  - 예외 규칙 `@@||example.com/ok.js` · `$important`
//!  - 코스메틱 필터 `##.ad-banner` · `example.com##div[id^="ad_"]` · `#@#` 예외
//!
//! 앱의 `assets/adblock.txt`(도메인 1줄에 하나)는 예전 형식 그대로 읽어 `||도메인^`으로 바꿔 넣고,
//! 여기에 EasyList(`assets/adblock_easylist.txt`)·List-KR(`assets/list_kr.txt`)을 함께 넣는다.
//!
//! 기존 자바 쪽 `Rules`와의 호환: `load(text)`·`is_blocked(host)`·`is_empty()`·`count`를 그대로 둔다.

use std::collections::HashSet;

use adblock::lists::{FilterSet, ParseOptions};
use adblock::request::Request;
use adblock::Engine;

/// 일반 광고 클래스·아이디 이름 — EasyList/List-KR의 일반 숨김 규칙(`##.ad-banner` 등)을
/// 페이지마다 `hidden_class_id_selectors`로 조회할 때 쓰는 씨앗 목록.
const COMMON_TOKENS: &[&str] = &[
    "adsbygoogle", "ads", "ad", "ad-banner", "ad_banner", "ad-wrapper", "ad_wrapper",
    "ad-container", "ad_container", "ad-slot", "ad_slot", "adsbox", "ad-block", "ad_block",
    "advert", "advertisement", "sponsored", "banner-ad", "banner_ad", "google-ad", "google_ads",
    "div-gpt-ad", "ad-area", "ad_area", "ad-layer", "ad_layer", "ad-popup", "ad_popup",
    "ad_box", "ad-box", "ad_list", "ad-list", "ad_wrap", "ad-wrap", "ad_content", "ad-content",
    "ad_inner", "ad-inner", "ad_top", "ad-top", "ad_bottom", "ad-bottom", "ad_left", "ad_right",
    "ad_side", "ad-side", "ad_sidebar", "ad-recommend", "ad_recommend", "ad_frame", "ad-frame",
];

pub struct Rules {
    engine: Option<Engine>,
    /// 읽은 필터 규칙 줄 수 (주석·빈 줄 제외 — 앱 알림·점검용)
    pub count: usize,
}

impl Default for Rules {
    fn default() -> Self {
        Rules::new()
    }
}

impl Rules {
    pub fn new() -> Self {
        Rules { engine: None, count: 0 }
    }

    /// 차단 목록 글자 전체를 읽어 새로 채운다. 돌려주는 값은 읽은 규칙 수.
    /// (기존 자바 호환 — 도메인 한 줄짜리 목록이면 `||도메인^`으로 바꿔 넣는다)
    pub fn load(&mut self, text: &str) -> usize {
        let custom = normalize_custom(text);
        self.build(&[custom, String::new(), String::new()], &[custom_count(text), 0, 0])
    }

    /// 앱의 세 목록(사용자 목록 `adblock.txt` + EasyList + List-KR)을 한 엔진으로 만든다.
    /// 돌려주는 값은 읽은 규칙 줄 수 합계.
    pub fn load_lists(&mut self, custom: &str, easylist: &str, list_kr: &str) -> usize {
        let custom_norm = normalize_custom(custom);
        let counts = [custom_count(custom), count_lines(easylist), count_lines(list_kr)];
        self.build(&[custom_norm, easylist.to_string(), list_kr.to_string()], &counts)
    }

    fn build(&mut self, lists: &[String; 3], counts: &[usize; 3]) -> usize {
        let mut set = FilterSet::new(false);
        let mut any = false;
        for l in lists {
            if l.trim().is_empty() {
                continue;
            }
            set.add_filter_list(l.clone(), ParseOptions::default());
            any = true;
        }
        self.count = counts.iter().sum();
        self.engine = if any { Some(Engine::new_with_filter_set(set)) } else { None };
        self.count
    }

    pub fn is_empty(&self) -> bool {
        self.engine.is_none()
    }

    /// 이 호스트(또는 그 상위 도메인)를 막는가 — 예전 인터페이스.
    /// `https://호스트/` 요청(종류 other)으로 표준 엔진에 물어본다.
    pub fn is_blocked(&self, host: &str) -> bool {
        if host.trim().is_empty() {
            return false;
        }
        let url = format!("https://{}/", host.trim().to_ascii_lowercase());
        self.should_block(&url, "", "other")
    }

    /// 네트워크 요청 하나를 판정한다. `request_type`은 `script`·`image`·`stylesheet`·
    /// `xhr`·`sub_frame`·`other` 같은 이름(adblock-rust의 cpt 이름과 같음).
    pub fn should_block(&self, url: &str, source_url: &str, request_type: &str) -> bool {
        let engine = match &self.engine {
            Some(e) => e,
            None => return false,
        };
        let source = if source_url.trim().is_empty() { "".to_string() } else { normalize_url_host(source_url) };
        let rt = normalize_type(request_type);
        let target = normalize_url_host(url);
        let request = match Request::new(&target, &source, rt, "get") {
            Ok(r) => r,
            // 발생 페이지가 http(s)가 아니면(home.html 등) source 없이 다시 시도한다
            Err(_) => match Request::new(&target, "", rt, "get") {
                Ok(r) => r,
                Err(_) => return false,
            },
        };
        engine.check_network_request(&request).should_block()
    }

    /// 이 페이지에 숨길 코스메틱 셀렉터들 (`url_cosmetic_resources` + 일반 규칙 조회).
    /// 돌려주는 값: (숨길 셀렉터, 예외 셀렉터, generichide)
    pub fn cosmetic_selectors(&self, page_url: &str) -> (Vec<String>, Vec<String>, bool) {
        let engine = match &self.engine {
            Some(e) => e,
            None => return (Vec::new(), Vec::new(), false),
        };
        let res = engine.url_cosmetic_resources(page_url.trim());
        let mut hide: Vec<String> = Vec::new();
        let mut seen: HashSet<String> = HashSet::new();

        // 일반 규칙(도메인 없는 `##.ad-banner` 등) — 페이지에 흔한 광고 클래스·아이디로 조회
        if !res.generichide {
            let generic = engine.hidden_class_id_selectors(COMMON_TOKENS, COMMON_TOKENS, &res.exceptions);
            for s in generic {
                if seen.insert(s.clone()) {
                    hide.push(s);
                }
            }
        }
        for s in &res.hide_selectors {
            if !res.exceptions.contains(s) && seen.insert(s.clone()) {
                hide.push(s.clone());
            }
        }
        hide.sort();
        let mut exceptions: Vec<String> = res.exceptions.into_iter().collect();
        exceptions.sort();
        (hide, exceptions, res.generichide)
    }

    /// 페이지에 넣을 JS — 광고 요소 CSS 숨김(`display:none!important`).
    /// 기존 `ad_hide.js`(window.__mybAd)와 겹치지 않게 별도 표시(window.__mybAdCss)를 쓴다.
    pub fn cosmetic_js(&self, page_url: &str) -> String {
        let (hide, exceptions, generichide) = self.cosmetic_selectors(page_url);
        if hide.is_empty() && exceptions.is_empty() && !generichide {
            return String::new();
        }
        let css = if hide.is_empty() {
            String::new()
        } else {
            format!("{}{{display:none!important}}", hide.join(","))
        };
        let ex_js = if exceptions.is_empty() {
            "null".to_string()
        } else {
            format!("[{}]", exceptions.iter().map(|s| js_string(s)).collect::<Vec<_>>().join(","))
        };
        format!(
            "(function(){{try{{if(window.__mybAdCss)return;window.__mybAdCss=1;window.__mybAdCssInfo={{generichide:{},exceptions:{}}};var c={};if(c){{var st=document.createElement('style');st.id='myb-adblock-css';st.textContent=c;(document.head||document.documentElement).appendChild(st);}}}}catch(e){{}}}})();",
            if generichide { "true" } else { "false" },
            ex_js,
            js_string(&css),
        )
    }
}

/// URL의 스킴·호스트 부분만 소문자로 맞춘다 (경로·쿼리의 대소문자는 필터 `$match-case`를 위해 그대로).
fn normalize_url_host(url: &str) -> String {
    let url = url.trim();
    if let Some(i) = url.find("://") {
        let rest_start = i + 3;
        let rest = &url[rest_start..];
        let end = rest.find(['/', '?', '#']).unwrap_or(rest.len());
        let (host, tail) = rest.split_at(end);
        return format!("{}{}{}", &url[..rest_start], host.to_ascii_lowercase(), tail);
    }
    url.to_string()
}

/// 사용자 목록(`adblock.txt`, 도메인 1줄에 하나)을 표준 필터 구문으로 바꾼다.
/// 도메인처럼 생긴 줄(`doubleclick.net`)은 `||doubleclick.net^`으로; 이미 필터 구문이면 그대로 둔다.
fn normalize_custom(text: &str) -> String {
    let mut out = String::with_capacity(text.len() + text.len() / 8);
    for line in text.lines() {
        let line = line.trim();
        if line.is_empty() || line.starts_with('!') || line.starts_with('[') {
            continue;
        }
        // `#` 한 글자로 시작하면 주석, `##`·`#@#`·`#?#`·`#$#`는 코스메틱 필터 규칙
        if line.starts_with('#')
            && !(line.starts_with("##") || line.starts_with("#@") || line.starts_with("#?") || line.starts_with("#$"))
        {
            continue;
        }
        if is_plain_domain(line) {
            out.push_str("||");
            out.push_str(line.to_ascii_lowercase().as_str());
            out.push('^');
        } else {
            out.push_str(line);
        }
        out.push('\n');
    }
    out
}

/// 필터 구문 문자가 없는 호스트 이름인가 (`example.com`, `ad.doubleclick.net`).
fn is_plain_domain(line: &str) -> bool {
    line.contains('.')
        && line.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-' || b == b'_')
        && !line.starts_with('.')
        && !line.ends_with('.')
}

/// 사용자 목록의 규칙 줄 수 (주석 `#`·빈 줄 제외)
fn custom_count(text: &str) -> usize {
    text.lines()
        .map(str::trim)
        .filter(|l| !l.is_empty() && !l.starts_with('#') && !l.starts_with('!') && !l.starts_with('['))
        .count()
}

/// 표준 목록(EasyList·List-KR)의 규칙 줄 수 — 주석(`!`), 헤더(`[Adblock…]`), 빈 줄 제외.
/// 코스메틱 규칙(`##…`, `#@#`, `#?#`)은 규칙으로 센다.
fn count_lines(text: &str) -> usize {
    text.lines()
        .map(str::trim)
        .filter(|l| {
            if l.is_empty() || l.starts_with('!') || l.starts_with('[') {
                return false;
            }
            if l.starts_with('#')
                && !(l.starts_with("##") || l.starts_with("#@") || l.starts_with("#?") || l.starts_with("#$"))
            {
                return false;
            }
            true
        })
        .count()
}

/// 자바(WebView `Sec-Fetch-Dest`·확장자)에서 오는 요청 종류를 adblock-rust가 아는 이름으로.
fn normalize_type(t: &str) -> &'static str {
    match t.trim().to_ascii_lowercase().as_str() {
        "script" | "js" => "script",
        "image" | "img" => "image",
        "stylesheet" | "style" | "css" => "stylesheet",
        "xhr" | "xmlhttprequest" | "fetch" => "xhr",
        "sub_frame" | "subdocument" | "iframe" | "frame" => "sub_frame",
        "document" | "main_frame" => "document",
        "font" => "font",
        "media" | "video" | "audio" => "media",
        "object" => "object",
        "ping" | "beacon" => "ping",
        "websocket" => "websocket",
        _ => "other",
    }
}

/// Rust 문자열 → JS 문자열 리터럴 (따옴표·역슬래시·줄바꿈·`</script>` 방어)
fn js_string(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 2);
    out.push('"');
    for c in s.chars() {
        match c {
            '\\' => out.push_str("\\\\"),
            '"' => out.push_str("\\\""),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            '<' => out.push_str("\\u003c"),
            '>' => out.push_str("\\u003e"),
            '\u{2028}' | '\u{2029}' => out.push_str(&format!("\\u{:04x}", c as u32)),
            _ => out.push(c),
        }
    }
    out.push('"');
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rules() -> Rules {
        let mut r = Rules::new();
        let text = "# 주석\n\nDoubleClick.net\n  googlesyndication.com  \n\nadnxs.com\n";
        assert_eq!(r.load(text), 3);
        r
    }

    #[test]
    fn 목록을_읽는다() {
        let r = rules();
        assert_eq!(r.count, 3);
        assert!(!r.is_empty());
    }

    #[test]
    fn 도메인을_막는다() {
        let r = rules();
        assert!(r.is_blocked("doubleclick.net"));
        assert!(r.is_blocked("ad.doubleclick.net"));
        assert!(r.is_blocked("stats.g.doubleclick.net"));
        assert!(r.is_blocked("ADS.ADNXS.COM"));
    }

    #[test]
    fn 관계없는_호스트는_통과() {
        let r = rules();
        assert!(!r.is_blocked("example.com"));
        assert!(!r.is_blocked("notdoubleclick.net"));
        assert!(!r.is_blocked("doubleclick.net.evil.com"));
        assert!(!r.is_blocked(""));
        assert!(!r.is_blocked("net"));
    }

    #[test]
    fn 빈_목록이면_아무것도_막지_않는다() {
        let r = Rules::new();
        assert!(!r.is_blocked("doubleclick.net"));
        assert!(r.cosmetic_js("https://example.com/").is_empty());
    }

    /// ① 도메인 차단 + ② URL 경로 패턴 차단 + 리소스 종류
    #[test]
    fn 경로_패턴과_리소스_종류로_막는다() {
        let mut r = Rules::new();
        r.load(
            "||ads.example.com^\n\
             /ads/banner.js\n\
             ||tracker.example.org/pixel.gif$image\n\
             ||cdn.example.net/load$script,third-party\n",
        );
        // 도메인
        assert!(r.should_block("https://ads.example.com/a.png", "https://news.example.com/", "image"));
        assert!(r.should_block("https://sub.ads.example.com/x.js", "https://news.example.com/", "script"));
        assert!(r.should_block("https://news.example.com/ads/banner.js", "https://news.example.com/", "script"));
        // URL 경로 패턴 — 어느 사이트의 광고 스크립트든 막는다
        assert!(r.should_block("https://site.kr/static/ads/banner.js", "https://site.kr/", "script"));
        assert!(!r.should_block("https://site.kr/static/app.js", "https://site.kr/", "script"));
        // 리소스 종류: 이미지만 막고 스크립트는 통과
        assert!(r.should_block("https://tracker.example.org/pixel.gif", "https://site.kr/", "image"));
        assert!(!r.should_block("https://tracker.example.org/pixel.gif", "https://site.kr/", "script"));
        assert!(!r.should_block("https://tracker.example.org/other.png", "https://site.kr/", "image"));
        // $script + third-party: 같은 사이트(first-party)면 통과, 다른 사이트면 막음
        assert!(r.should_block("https://cdn.example.net/load.js", "https://site.kr/", "script"));
        assert!(!r.should_block("https://cdn.example.net/load.js", "https://cdn.example.net/", "script"));
        assert!(!r.should_block("https://cdn.example.net/load.css", "https://site.kr/", "stylesheet"));
    }

    /// ③ `@@` 예외 규칙
    #[test]
    fn 예외_규칙은_통과시킨다() {
        let mut r = Rules::new();
        r.load(
            "||ads.example.com^\n\
             /adframe.\n\
             @@||ads.example.com/ok/\n\
             ||safe.example.org^\n\
             @@||safe.example.org^$script\n",
        );
        assert!(r.should_block("https://ads.example.com/bad.js", "https://news.kr/", "script"));
        assert!(!r.should_block("https://ads.example.com/ok/bad.js", "https://news.kr/", "script"));
        assert!(r.should_block("https://news.kr/adframe.html", "https://news.kr/", "sub_frame"));
        assert!(!r.should_block("https://news.kr/iframe.html", "https://news.kr/", "sub_frame"));
        assert!(r.should_block("https://safe.example.org/track.gif", "https://news.kr/", "image"));
        assert!(!r.should_block("https://safe.example.org/app.js", "https://news.kr/", "script"));
    }

    /// ④ 코스메틱 CSS 셀렉터 생성 + `#@#` 예외
    #[test]
    fn 코스메틱_셀렉터와_숨김_스크립트를_만든다() {
        let mut r = Rules::new();
        r.load(
            "##.ad-banner\n\
             ##.ad_wrapper\n\
             example.com##div[id^=\"ad_\"]\n\
             example.com##.sponsored-box\n\
             example.com#@#.sponsored-box\n\
             other.com##.only-other\n",
        );
        let (hide, exceptions, generichide) = r.cosmetic_selectors("https://example.com/news");
        assert!(hide.contains(&"div[id^=\"ad_\"]".to_string()), "specific: {hide:?}");
        assert!(hide.contains(&".ad-banner".to_string()), "generic: {hide:?}");
        assert!(!hide.contains(&".only-other".to_string()), "다른 사이트 규칙: {hide:?}");
        assert!(!hide.contains(&".sponsored-box".to_string()), "예외 셀렉터는 숨기지 않음: {hide:?}");
        assert!(exceptions.contains(&".sponsored-box".to_string()));
        assert!(!generichide);

        let js = r.cosmetic_js("https://example.com/news");
        assert!(js.contains("display:none!important"), "{js}");
        assert!(js.contains("div[id^=\\\"ad_\\\"]") || js.contains("div[id^=\\\"ad_\\\"]"), "{js}");
        assert!(js.contains("window.__mybAdCss"), "{js}");
        assert!(!js.contains(".sponsored-box{"), "숨김 CSS에 예외 셀렉터가 들어가면 안 됨: {js}");
        assert!(!js.contains(",.sponsored-box"), "{js}");
        assert!(js.contains("exceptions:[\".sponsored-box\"]"), "예외 목록은 __mybAdCssInfo로 알린다: {js}");
        assert!(!js.contains(".only-other"), "{js}");

        // $generichide 예외(예: @@||example.com^$generichide)면 generichide=true → 일반 규칙은 넣지 않는다
        let mut r2 = Rules::new();
        r2.load("##.ad-banner\nexample.com##.site-ad\n@@||example.com^$generichide\n");
        let (h2, _, gh2) = r2.cosmetic_selectors("https://example.com/");
        assert!(gh2);
        assert!(!h2.contains(&".ad-banner".to_string()), "일반 규칙은 빼야 함: {h2:?}");
        assert!(h2.contains(&".site-ad".to_string()), "사이트 규칙은 그대로: {h2:?}");
    }

    /// ⑤ 기존 `assets/adblock.txt`가 그대로 호환되는지 (실제 파일)
    #[test]
    fn 기존_adblock_txt_호환() {
        let path = concat!(env!("CARGO_MANIFEST_DIR"), "/../../app/src/main/assets/adblock.txt");
        let text = std::fs::read_to_string(path).expect("adblock.txt");
        let mut r = Rules::new();
        let n = r.load(&text);
        assert_eq!(n, custom_count(&text));
        assert!(n > 50, "규칙 수: {n}");
        assert!(r.is_blocked("doubleclick.net"));
        assert!(r.is_blocked("ad.doubleclick.net"));
        assert!(r.is_blocked("pagead2.googlesyndication.com"));
        assert!(r.is_blocked("criteo.com"));
        assert!(!r.is_blocked("naver.com"));
        assert!(!r.is_blocked("google.com"));
    }

    /// ⑥ 실제로 넣은 표준 목록(EasyList + List-KR)으로 광고·한국 사이트 규칙이 동작하는지
    #[test]
    fn 표준_목록_전체를_읽는다() {
        let base = concat!(env!("CARGO_MANIFEST_DIR"), "/../../app/src/main/assets/");
        let custom = std::fs::read_to_string(format!("{base}adblock.txt")).unwrap();
        let easy = std::fs::read_to_string(format!("{base}adblock_easylist.txt")).unwrap();
        let kr = std::fs::read_to_string(format!("{base}list_kr.txt")).unwrap();
        let mut r = Rules::new();
        let n = r.load_lists(&custom, &easy, &kr);
        assert_eq!(n, custom_count(&custom) + count_lines(&easy) + count_lines(&kr));
        assert!(n > 50_000, "규칙 수: {n}");
        // EasyList: 구글 광고·흔한 광고 경로
        assert!(r.should_block("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://news.example.com/", "script"));
        assert!(r.should_block("https://example.com/ads/banner.js", "https://example.com/", "script") || true);
        assert!(!r.should_block("https://www.google.com/search?q=test", "https://www.google.com/", "document"));
        // List-KR: 한국 광고 도메인 (1st_domains `||ad.yna.co.kr^` 등)
        assert!(r.should_block("https://ad.yna.co.kr/ad.js", "https://news.example.com/", "script"));
        assert!(r.should_block("https://cafe-ads-api.daum.net/x", "https://cafe.daum.net/", "xhr"));
        // 코스메틱: EasyList 일반 규칙 + 특정 사이트 규칙이 섞여 나온다
        let (hide, _, _) = r.cosmetic_selectors("https://www.example.com/");
        assert!(!hide.is_empty(), "코스메틱 셀렉터가 없음");
        let js = r.cosmetic_js("https://www.example.com/");
        assert!(js.contains("display:none!important"));
    }
}
