//! 음성·바로가기 매칭 엔진 — `VoiceCommand.Pure`(명령·사이트 지정 검색·입력)와
//! `VoiceShortcutAdd.Pure`(사이트 사전 이름 다듬기·찾기)의 문자열 매칭을 그대로 옮겼다.
//!
//! 사전·규칙 목록은 **자바 쪽 한 곳**(`VoiceShortcutAdd.Pure.SITES`·`VoiceCommand.Pure`의 표)이
//! 원본이고, 앱이 시작할 때 [`VoiceData::parse`]로 여기에 넘긴다. 그래서 규칙을 고칠 때 자바 표만
//! 고치면 되고, Rust가 따로 표를 들고 있지 않다.
//!
//! 자바와 같은 결과를 내야 하므로 판단 순서(긴 것 먼저·떼고 나서 다시 보기 등)를 바꾸지 않는다.

use crate::text::*;

/// 사전에 담긴 사이트 한 곳 — 이름·주소·별칭
pub struct Site {
    pub name: String,
    pub url: String,
    /// 글자 배열로 미리 만들어 둔다 (매번 바꾸지 않게)
    name_chars: Vec<char>,
    alias_chars: Vec<Vec<char>>,
    /// 견줄 때 쓰는 형태(공백·문장부호 제거·소문자)
    squash_name: Vec<char>,
    squash_aliases: Vec<Vec<char>>,
}

/// 자바 표를 받아 담는 매칭 자료
pub struct VoiceData {
    pub sites: Vec<Site>,
    /// 브라우저 명령 낱말 (번호 순서 = BACK 1, FORWARD 2, …)
    pub words: Vec<Vec<Vec<char>>>,
    pub polite: Vec<Vec<char>>,
    pub move_tails: Vec<Vec<char>>,
    pub speech_tails: Vec<Vec<char>>,
    pub polite_endings: Vec<Vec<char>>,
    pub search_verbs: Vec<Vec<char>>,
    pub input_verbs: Vec<Vec<char>>,
    pub query_heads: Vec<Vec<char>>,
    pub sentence_heads: Vec<Vec<char>>,
    pub query_tails: Vec<Vec<char>>,
    pub site_particles: Vec<Vec<char>>,
    pub tail_words: Vec<Vec<char>>,
    pub head_words: Vec<Vec<char>>,
    pub name_particles: Vec<Vec<char>>,
}

impl VoiceData {
    pub fn empty() -> Self {
        VoiceData {
            sites: Vec::new(),
            words: Vec::new(),
            polite: Vec::new(),
            move_tails: Vec::new(),
            speech_tails: Vec::new(),
            polite_endings: Vec::new(),
            search_verbs: Vec::new(),
            input_verbs: Vec::new(),
            query_heads: Vec::new(),
            sentence_heads: Vec::new(),
            query_tails: Vec::new(),
            site_particles: Vec::new(),
            tail_words: Vec::new(),
            head_words: Vec::new(),
            name_particles: Vec::new(),
        }
    }

    /// 앱이 넘긴 표(payload)를 읽는다.
    ///
    /// 줄 형식: `종류<TAB>값1<TAB>값2…`  · 목록 값은 `|`로 잇는다.
    ///  - `SITE<TAB>이름<TAB>주소<TAB>별칭…`
    ///  - `WORD<TAB>번호<TAB>낱말|낱말…`
    ///  - `POLITE`·`MTAIL`·`SPEECH`·`PEND`·`SVERB`·`IVERB`·`QHEAD`·`SHEAD`·`QTAIL`·
    ///    `PART`(사이트 이름 뒤 조사)·`TAILW`(이름 뒤 군더더기)·`HEADW`(이름 앞 군더더기)·`VPART`(이름 끝 조사)
    pub fn parse(payload: &str) -> VoiceData {
        let mut d = VoiceData::empty();
        for line in payload.lines() {
            let mut parts = line.split('\t');
            let kind = match parts.next() {
                Some(k) => k.trim(),
                None => continue,
            };
            match kind {
                "SITE" => {
                    let name = parts.next().unwrap_or("").to_string();
                    let url = parts.next().unwrap_or("").to_string();
                    let aliases: Vec<String> = parts.map(|s| s.to_string()).collect();
                    if name.is_empty() {
                        continue;
                    }
                    let name_chars = chars(&name);
                    let alias_chars: Vec<Vec<char>> = aliases.iter().map(|a| chars(a)).collect();
                    let squash_name = squash_chars(&name_chars);
                    let squash_aliases = alias_chars.iter().map(|a| squash_chars(a)).collect();
                    d.sites.push(Site {
                        name,
                        url,
                        name_chars,
                        alias_chars,
                        squash_name,
                        squash_aliases,
                    });
                }
                "WORD" => {
                    let _n = parts.next();
                    d.words.push(split_list(parts.next().unwrap_or("")));
                }
                "POLITE" => d.polite = split_list(parts.next().unwrap_or("")),
                "MTAIL" => d.move_tails = split_list(parts.next().unwrap_or("")),
                "SPEECH" => d.speech_tails = split_list(parts.next().unwrap_or("")),
                "PEND" => d.polite_endings = split_list(parts.next().unwrap_or("")),
                "SVERB" => d.search_verbs = split_list(parts.next().unwrap_or("")),
                "IVERB" => d.input_verbs = split_list(parts.next().unwrap_or("")),
                "QHEAD" => d.query_heads = split_list(parts.next().unwrap_or("")),
                "SHEAD" => d.sentence_heads = split_list(parts.next().unwrap_or("")),
                "QTAIL" => d.query_tails = split_list(parts.next().unwrap_or("")),
                "PART" => d.site_particles = split_list(parts.next().unwrap_or("")),
                "TAILW" => d.tail_words = split_list(parts.next().unwrap_or("")),
                "HEADW" => d.head_words = split_list(parts.next().unwrap_or("")),
                "VPART" => d.name_particles = split_list(parts.next().unwrap_or("")),
                _ => {}
            }
        }
        d
    }
}

/// `가|나|다` → 글자 배열 목록 (빈 값은 뺀다)
fn split_list(s: &str) -> Vec<Vec<char>> {
    s.split('|')
        .filter(|x| !x.is_empty())
        .map(chars)
        .collect()
}

// ---------------------------------------------------------------- 다듬기 (자바와 같은 순서)

/// 자바 `replaceAll("\\s+", " ")` 뒤 마침표 떼기 — 말 다듬기의 첫 단계
fn tidy(said: &[char]) -> Vec<char> {
    let kept = keep_readable(said);
    let collapsed = collapse_ws(&kept);
    strip_trailing_dots(&collapsed)
}

/// 앞뒤 공백을 떼고 글자·숫자만 남기고 소문자로 (자바 `norm`/`squash`)
fn norm(v: &[char]) -> Vec<char> {
    v.iter()
        .map(|&c| lower_char(c))
        .filter(|&c| is_letter_or_digit(c))
        .collect()
}

fn squash_chars(v: &[char]) -> Vec<char> {
    norm(v)
}

/// 말끝의 공손한 꼬리를 뗀다 (긴 것부터, 검색어를 다 먹지 않게 두 글자는 남긴다)
fn trim_tail(s: &[char], tails: &[Vec<char>]) -> Vec<char> {
    let mut t = trim(s).to_vec();
    for _ in 0..4 {
        let mut cut: Option<&Vec<char>> = None;
        for w in tails {
            if !ends_with(&t, w) {
                continue;
            }
            if t.len() - w.len() < 2 {
                continue;
            }
            if cut.map_or(true, |c| w.len() > c.len()) {
                cut = Some(w);
            }
        }
        match cut {
            Some(c) => {
                let n = t.len() - c.len();
                t = trim(&t[..n]).to_vec();
            }
            None => break,
        }
    }
    t
}

/// 문장 앞의 군더더기(‘여기’·‘지금’…)를 뗀다 — 뒤에 공백이 있을 때만 (검색어를 망치지 않게)
fn strip_heads(s: &[char], heads: &[Vec<char>]) -> Vec<char> {
    let mut t = s.to_vec();
    for _ in 0..4 {
        let mut cut: Option<&Vec<char>> = None;
        for h in heads {
            if !starts_with(&t, h) {
                continue;
            }
            if t.len() - h.len() < 2 {
                continue;
            }
            let next = t[h.len()];
            if !is_ws(next) {
                continue;
            }
            if cut.map_or(true, |c| h.len() > c.len()) {
                cut = Some(h);
            }
        }
        match cut {
            Some(c) => t = trim(&t[c.len()..]).to_vec(),
            None => break,
        }
    }
    t
}

/// 동사 뒤의 공손·청유 어미인지 (목록에 있는 형태만)
fn is_polite_ending(tail: &[char], d: &VoiceData) -> bool {
    let mut t = norm(tail);
    if t.is_empty() || t.len() > 24 {
        return false;
    }
    if t[0] == '좀' && t.len() > 1 {
        t.remove(0);
    }
    let base: Vec<char> = if t.last() == Some(&'요') && t.len() > 1 {
        t[..t.len() - 1].to_vec()
    } else {
        t.clone()
    };
    d.polite_endings
        .iter()
        .any(|e| e.as_slice() == t.as_slice() || e.as_slice() == base.as_slice())
}

/// 검색어 다듬기 — 앞의 ‘여기’·‘검색어’ 떼기, 앞뒤 따옴표·인용 꼬리(‘이란 말’·‘이라고’·‘을/를’) 떼기
fn clean_query(s: &[char], d: &VoiceData) -> Vec<char> {
    let mut t = strip_heads(&tidy(s), &d.query_heads);
    while t.len() > 1 && (t[0] == '\'' || t[0] == '"') {
        t.remove(0);
        t = trim(&t).to_vec();
    }
    while t.len() > 1 && (t.last() == Some(&'\'') || t.last() == Some(&'"')) {
        t.pop();
        t = trim(&t).to_vec();
    }
    for _ in 0..3 {
        let mut cut: Option<&Vec<char>> = None;
        for p in &d.query_tails {
            if t.len() < p.len() + 2 || !ends_with(&t, p) {
                continue;
            }
            if cut.map_or(true, |c| p.len() > c.len()) {
                cut = Some(p);
            }
        }
        match cut {
            Some(c) => {
                let n = t.len() - c.len();
                t = trim(&t[..n]).to_vec();
            }
            None => break,
        }
    }
    t
}

/// 끝에 붙은 동사(가장 긴 것) 앞까지 = 검색어. 없으면 None
fn before(t: &[char], verbs: &[Vec<char>], d: &VoiceData) -> Option<Vec<char>> {
    let mut at: Option<usize> = None;
    let mut len = 0usize;
    for v in verbs {
        if !ends_with(t, v) {
            continue;
        }
        let i = t.len() - v.len();
        if i < 1 {
            continue;
        }
        if v.len() > len {
            at = Some(i);
            len = v.len();
        }
    }
    if let Some(i) = at {
        return Some(clean_query(&t[..i], d));
    }
    // 동사 뒤에 긴 공손·청유 어미가 붙은 말 ("검색해 줄 수 있겠니"·"검색해 볼래")
    let mut at2: Option<usize> = None;
    let mut len2 = 0usize;
    for v in verbs {
        if v.len() < 2 {
            continue;
        }
        if let Some(idx) = find_last(t, v) {
            if idx < 1 {
                continue;
            }
            let tail = trim(&t[idx + v.len()..]).to_vec();
            if !tail.is_empty()
                && is_polite_ending(&tail, d)
                && (at2.map_or(true, |a| idx > a || (idx == a && v.len() > len2)))
            {
                at2 = Some(idx);
                len2 = v.len();
            }
        }
    }
    at2.map(|i| clean_query(&t[..i], d))
}

// ---------------------------------------------------------------- 사이트 이름 다듬기 (VoiceShortcutAdd.Pure)

/// 끝에 붙은 군더더기 중 가장 긴 것 (뗀 뒤 이름이 남을 때만)
fn longest_tail(s: &[char], d: &VoiceData) -> Option<Vec<char>> {
    let mut best: Option<&Vec<char>> = None;
    for w in &d.tail_words {
        if !ends_with(s, w) {
            continue;
        }
        let keep = s.len() - w.len();
        let need = if w.len() >= 2 { 1 } else { 2 };
        if keep < need {
            continue;
        }
        if best.map_or(true, |b| w.len() > b.len()) {
            best = Some(w);
        }
    }
    best.cloned()
}

fn strip_head_word(s: &[char], d: &VoiceData) -> Vec<char> {
    let mut best: Option<&Vec<char>> = None;
    for w in &d.head_words {
        if s == w.as_slice() {
            return Vec::new();
        }
        if starts_with(s, w) && s.len() > w.len() && s[w.len()] == ' ' {
            if best.map_or(true, |b| w.len() > b.len()) {
                best = Some(w);
            }
        }
    }
    match best {
        Some(b) => trim(&s[b.len()..]).to_vec(),
        None => s.to_vec(),
    }
}

fn is_stopword_only(s: &[char], d: &VoiceData) -> bool {
    let t = trim(s);
    if t.is_empty() {
        return true;
    }
    d.tail_words.iter().any(|w| w.as_slice() == t) || d.head_words.iter().any(|w| w.as_slice() == t)
}

/// 말한 문장에서 사이트 이름만 남김: "네이버 추가해 줘" → "네이버"
pub fn add_clean(said: &str, d: &VoiceData) -> String {
    let v = chars(said);
    let kept = keep_readable(&v);
    let collapsed = collapse_ws(&kept);
    let mut s = strip_trailing_dots(&collapsed);
    s = strip_head_word(&s, d);
    for _ in 0..12 {
        match longest_tail(&s, d) {
            Some(cut) => {
                let n = s.len() - cut.len();
                s = trim(&s[..n]).to_vec();
            }
            None => break,
        }
    }
    if is_stopword_only(&s, d) {
        String::new()
    } else {
        to_string(trim(&s))
    }
}

/// 끝의 조사 하나만 뗀다 ("네이버를" → "네이버")
pub fn strip_particle(s: &str, d: &VoiceData) -> String {
    let v = chars(s);
    let t = trim(&v).to_vec();
    for p in &d.name_particles {
        if t.len() >= p.len() + 2 && ends_with(&t, p) {
            return to_string(trim(&t[..t.len() - p.len()]));
        }
    }
    to_string(&t)
}

/// 말한 문장 → 사전의 사이트 (없으면 None)
pub fn lookup(said: &str, d: &VoiceData) -> Option<(String, String)> {
    let core = add_clean(said, d);
    if let Some(hit) = site_match(&core, d) {
        return Some(hit);
    }
    let p = strip_particle(&core, d);
    if p == core {
        return None;
    }
    site_match(&p, d)
}

/// 이름·별칭과 맞춰 보기: 정확히 같은 것 → 이름이 들어 있는 것(긴 별칭 먼저)
fn site_match(core: &str, d: &VoiceData) -> Option<(String, String)> {
    let n = squash_chars(&chars(core));
    if n.is_empty() {
        return None;
    }
    for s in &d.sites {
        if s.squash_name == n {
            return Some((s.name.clone(), s.url.clone()));
        }
        for a in &s.squash_aliases {
            if *a == n {
                return Some((s.name.clone(), s.url.clone()));
            }
        }
    }
    if n.len() < 2 {
        return None;
    }
    let mut best: Option<&Vec<char>> = None;
    let mut best_site: Option<&Site> = None;
    for s in &d.sites {
        for a in &s.squash_aliases {
            if a.len() < 2 {
                continue;
            }
            if contains(&n, a) || contains(a, &n) {
                if best.map_or(true, |b| a.len() > b.len()) {
                    best = Some(a);
                    best_site = Some(s);
                }
            }
        }
    }
    best_site.map(|s| (s.name.clone(), s.url.clone()))
}

fn contains(hay: &[char], needle: &[char]) -> bool {
    if needle.len() > hay.len() {
        return false;
    }
    (0..=hay.len() - needle.len()).any(|i| &hay[i..i + needle.len()] == needle)
}

// ---------------------------------------------------------------- 브라우저 명령 (VoiceCommand.Pure)

/// 말한 문장이 브라우저 명령이면 번호(BACK 1 … TABS 10), 아니면 0
pub fn command(said: &str, d: &VoiceData) -> i32 {
    let mut n = norm(&chars(said));
    if n.is_empty() {
        return 0;
    }
    for _ in 0..4 {
        let mut cut: Option<&Vec<char>> = None;
        for w in &d.polite {
            if ends_with(&n, w) && n.len() > w.len() && cut.map_or(true, |c| w.len() > c.len()) {
                cut = Some(w);
            }
        }
        match cut {
            Some(c) => {
                let k = n.len() - c.len();
                n.truncate(k);
            }
            None => break,
        }
    }
    for (i, words) in d.words.iter().enumerate() {
        if words.iter().any(|w| *w == n) {
            return (i + 1) as i32;
        }
    }
    0
}

/// 사이트 이름만 남긴다 — '~로 이동'·'~으로 가줘' 같은 꼬리를 뗀다
pub fn site_query(said: &str, d: &VoiceData) -> String {
    let mut s = chars(&add_clean(said, d));
    for w in &d.move_tails {
        if s == *w {
            return String::new();
        }
    }
    for _ in 0..8 {
        let mut cut: Option<&Vec<char>> = None;
        for w in &d.move_tails {
            if !ends_with(&s, w) {
                continue;
            }
            if s.len() - w.len() < 2 {
                continue;
            }
            if cut.map_or(true, |c| w.len() > c.len()) {
                cut = Some(w);
            }
        }
        match cut {
            Some(c) => {
                let n = s.len() - c.len();
                s = trim(&s[..n]).to_vec();
            }
            None => break,
        }
    }
    to_string(&s)
}

/// 검색어가 사이트 이름뿐인지 ("네이버에서 검색해 줘" → 검색어 없음)
fn is_only_site(q: &[char], d: &VoiceData) -> bool {
    let mut t = trim(q).to_vec();
    for p in &d.site_particles {
        if t.len() >= p.len() + 2 && ends_with(&t, p) {
            t = trim(&t[..t.len() - p.len()]).to_vec();
            break;
        }
    }
    let n = norm(&t);
    if n.is_empty() {
        return true;
    }
    for s in &d.sites {
        if s.squash_name == n {
            return true;
        }
        for a in &s.squash_aliases {
            if *a == n {
                return true;
            }
        }
    }
    false
}

/// t가 key로 시작하는가 (띄어쓰기 무시) — 맞으면 key가 끝나는 위치, 아니면 None
fn match_head(t: &[char], key: &[char]) -> Option<usize> {
    let mut i = 0;
    for &c in key {
        if is_ws(c) {
            continue;
        }
        while i < t.len() && is_ws(t[i]) {
            i += 1;
        }
        if i >= t.len() {
            return None;
        }
        if lower_char(t[i]) != lower_char(c) {
            return None;
        }
        i += 1;
    }
    Some(i)
}

/// 이 사이트의 이름·별칭이 t 앞에서 (띄어쓰기를 무시하고) 끝나는 위치들 — 조사까지 맞은 곳만
fn key_ends(t: &[char], site: &Site, d: &VoiceData) -> Vec<usize> {
    let mut out = Vec::new();
    let keys: Vec<&Vec<char>> = std::iter::once(&site.name_chars)
        .chain(site.alias_chars.iter())
        .collect();
    for key in keys {
        if key.is_empty() {
            continue;
        }
        let end = match match_head(t, key) {
            Some(e) => e,
            None => continue,
        };
        for p in &d.site_particles {
            if let Some(pe) = match_head(&t[end..], p) {
                out.push(end + pe);
                break;
            }
        }
    }
    out
}

/// 문장 앞의 사이트 이름 + 조사 뒤(남은 문장)
fn head_site(t: &[char], d: &VoiceData) -> Option<(String, Vec<char>)> {
    let mut best: Option<&Site> = None;
    let mut best_len = 0usize;
    for site in &d.sites {
        for end in key_ends(t, site, d) {
            if end == 0 || end >= t.len() {
                continue;
            }
            let rest = trim(&t[end..]).to_vec();
            // 1.0.130: 검색어가 다른 사이트 이름이어도 막지 않는다 (앞에서 이름+조사를 뗀 뒤의 q가 검색어)
            if let Some(q) = before(&rest, &d.search_verbs, d) {
                if !q.is_empty() && end > best_len {
                    best = Some(site);
                    best_len = end;
                }
            }
        }
    }
    best.map(|s| (s.name.clone(), trim(&t[best_len..]).to_vec()))
}

/// "유튜브에 아이유 검색해 줘" → (유튜브, 아이유). 사이트를 정해 말한 검색이 아니면 None
pub fn site_search(said: &str, d: &VoiceData) -> Option<(String, String)> {
    let t0 = tidy(&chars(said));
    let t1 = trim_tail(&t0, &d.speech_tails);
    let t = strip_heads(&t1, &d.sentence_heads);
    if t.is_empty() {
        return None;
    }
    let (name, rest) = head_site(&t, d)?;
    let q = before(&rest, &d.search_verbs, d)?;
    if q.is_empty() {
        return None;
    }
    Some((name, to_string(&q)))
}

/// "아이유 검색해 줘"·"홍길동 쳐줘" → (검색어, 검색까지 할지). 검색·입력이 아니면 None
pub fn fill(said: &str, d: &VoiceData) -> Option<(String, bool)> {
    let t0 = tidy(&chars(said));
    let t = trim_tail(&t0, &d.speech_tails);
    if t.is_empty() {
        return None;
    }
    if let Some(q) = before(&t, &d.input_verbs, d) {
        if q.is_empty() || is_only_site(&q, d) {
            return None;
        }
        return Some((to_string(&q), false));
    }
    let q = before(&t, &d.search_verbs, d)?;
    if q.is_empty() || is_only_site(&q, d) {
        return None;
    }
    Some((to_string(&q), true))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn data() -> VoiceData {
        VoiceData::parse(
            "SITE\t네이버\thttps://m.naver.com\tnaver\n\
             SITE\t유튜브\thttps://m.youtube.com\tyoutube\t유튜부\n\
             SITE\t구글\thttps://www.google.com\tgoogle\n\
             SITE\t네이버 카페\thttps://m.cafe.naver.com\t카페\tnavercafe\n\
             WORD\t0\t뒤로|뒤로가기|back\n\
             WORD\t1\t앞으로|forward\n\
             WORD\t2\t홈|홈으로|home\n\
             POLITE\t해주세요|해줘|가줘|줘|좀\n\
             MTAIL\t로 이동|으로 이동|이동\n\
             SPEECH\t해 줘|해줘|줘|봐\n\
             PEND\t줘|해|볼래|줄래|요\n\
             SVERB\t검색해|검색|찾아줘|찾아\n\
             IVERB\t입력해|입력|쳐줘|쳐\n\
             QHEAD\t여기|검색어\n\
             SHEAD\t지금|저기\n\
             QTAIL\t이라는 말|이란 말|을|를\n\
             PART\t에서|으로|에|로\n\
             TAILW\t추가해줘|사이트|열어줘|해줘|좀\n\
             HEADW\t저기|좀\n\
             VPART\t에서|을|를\n",
        )
    }

    #[test]
    fn 명령을_알아듣는다() {
        let d = data();
        assert_eq!(command("뒤로", &d), 1);
        assert_eq!(command("뒤로 가줘", &d), 1);
        assert_eq!(command("홈으로 가줘", &d), 3);
        assert_eq!(command("앞으로", &d), 2);
        assert_eq!(command("구글 검색", &d), 0);
    }

    #[test]
    fn 사이트_이름만_남긴다() {
        let d = data();
        assert_eq!(site_query("구글로 이동", &d), "구글");
        assert_eq!(site_query("유튜브 열어줘", &d), "유튜브");
        assert_eq!(lookup(&site_query("구글로 이동", &d), &d).map(|s| s.0), Some("구글".to_string()));
        assert_eq!(lookup("네이버를", &d).map(|s| s.0), Some("네이버".to_string()));
        assert!(lookup("안녕하세요", &d).is_none());
    }

    #[test]
    fn 사이트_지정_검색() {
        let d = data();
        let got = site_search("유튜브에 아이유 검색해 줘", &d);
        assert_eq!(got, Some(("유튜브".to_string(), "아이유".to_string())));
        let got = site_search("네이버에서 넷플릭스 검색해 줘", &d);
        assert_eq!(got, Some(("네이버".to_string(), "넷플릭스".to_string())));
        assert!(site_search("아이유 검색해 줘", &d).is_none());
    }

    #[test]
    fn 입력과_검색() {
        let d = data();
        assert_eq!(fill("홍길동 쳐줘", &d), Some(("홍길동".to_string(), false)));
        assert_eq!(fill("아이유 검색해 줘", &d), Some(("아이유".to_string(), true)));
        assert_eq!(fill("네이버에서 검색해 줘", &d), None);
    }
}
