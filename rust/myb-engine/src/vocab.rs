//! 유튜브 이중 자막·단어 사전 엔진 — 자막 낱말 다듬기와 단어장 키 맞추기.
//!
//! 안드로이드 `YtVocabStore.Pure`의 `clean`/`key`/`has`를 그대로 옮겼다:
//!  - `clean`(문장부호 떼기): 낱말 앞뒤의 `A-Za-z 가-힣 0-9 '`가 아닌 글자를 뗀다.
//!  - `key`(비교용): 앞뒤 공백을 떼고 소문자로.
//!  - 단어장은 `key`(소문자)만 모은 해시 집합으로 들고, 자막 낱말이 담긴 단어인지 바로 본다.

use std::collections::HashSet;

/// `clean`이 남기는 글자 — 영문·한글·숫자·어퍼스트로피 (자바 정규식 `[^A-Za-z가-힣0-9']`의 반대)
fn keep(c: char) -> bool {
    c.is_ascii_alphabetic()
        || ('가'..='힣').contains(&c)
        || c.is_ascii_digit()
        || c == '\''
}

/// 낱말 앞뒤의 문장부호를 뗀다 (`"“Hello,”"` → `Hello`)
pub fn clean(raw: &str) -> String {
    let chars: Vec<char> = raw.chars().collect();
    let mut a = 0;
    let mut b = chars.len();
    while a < b && !keep(chars[a]) {
        a += 1;
    }
    while b > a && !keep(chars[b - 1]) {
        b -= 1;
    }
    chars[a..b].iter().collect()
}

/// 비교용 키 — 앞뒤 공백을 떼고 소문자로 (자바 `trim().toLowerCase(Locale.ROOT)`)
pub fn key(word: &str) -> String {
    word.trim().to_lowercase()
}

/// 자막 낱말 하나 → 단어장 키 (`key(clean(token))`)
pub fn key_of(raw: &str) -> String {
    key(&clean(raw))
}

/// 단어장 키 집합 — 담은 단어의 소문자 키만 들고 있다.
#[derive(Default)]
pub struct VocabSet {
    keys: HashSet<String>,
    /// 목록을 한 번이라도 넣었는지 — 아직이면 "모른다"(-1)로 답해 앱이 자바 코드로 간다
    loaded: bool,
}

impl VocabSet {
    pub fn new() -> Self {
        VocabSet::default()
    }

    /// 키 목록을 새로 채운다. 돌려주는 값은 담긴 키 수.
    pub fn load(&mut self, keys: Vec<String>) -> usize {
        let mut set: HashSet<String> = HashSet::with_capacity(keys.len());
        for k in keys {
            if !k.is_empty() {
                set.insert(k);
            }
        }
        self.keys = set;
        self.loaded = true;
        self.keys.len()
    }

    pub fn loaded(&self) -> bool {
        self.loaded
    }

    pub fn len(&self) -> usize {
        self.keys.len()
    }

    /// 이 낱말이 단어장에 있는지 (문장부호를 떼고 소문자로 본다)
    pub fn has_token(&self, token: &str) -> bool {
        let k = key_of(token);
        !k.is_empty() && self.keys.contains(&k)
    }
}

/// `YtVocabStore.Pure.writeKeys`가 만든 JSON 배열(`["hello","world"]`)을 키 목록으로 읽는다.
///
/// 앱이 쓰는 형식만 읽는다 — 따옴표·역슬래시·`\n`·`\uXXXX`만 풀고, 깨진 값은 읽은 데까지 돌려준다
/// (단어장을 읽다 실패해도 앱이 멈추지 않게).
pub fn parse_keys(json: &str) -> Vec<String> {
    let chars: Vec<char> = json.chars().collect();
    let mut out = Vec::new();
    let mut i = 0;
    while i < chars.len() && chars[i] != '[' {
        i += 1;
    }
    i += 1;
    while i < chars.len() {
        match chars[i] {
            ']' => break,
            '"' => {
                let (s, next) = read_json_string(&chars, i);
                out.push(s);
                i = next;
            }
            _ => i += 1,
        }
    }
    out
}

/// `"…"` 하나 읽기 — 시작 따옴표 위치를 받아 (값, 다음 위치)를 돌려준다.
fn read_json_string(s: &[char], start: usize) -> (String, usize) {
    let mut out = String::new();
    let mut i = start;
    if i < s.len() && s[i] == '"' {
        i += 1;
    }
    while i < s.len() {
        let c = s[i];
        i += 1;
        if c == '"' {
            break;
        }
        if c == '\\' && i < s.len() {
            let e = s[i];
            i += 1;
            match e {
                'n' => out.push('\n'),
                'r' => out.push('\r'),
                't' => out.push('\t'),
                'b' => out.push('\u{0008}'),
                'f' => out.push('\u{000C}'),
                'u' if i + 4 <= s.len() => {
                    let hex: String = s[i..i + 4].iter().collect();
                    if let Ok(v) = u32::from_str_radix(&hex, 16) {
                        if let Some(ch) = char::from_u32(v) {
                            out.push(ch);
                        }
                    }
                    i += 4;
                }
                other => out.push(other),
            }
            continue;
        }
        out.push(c);
    }
    (out, i)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn 문장부호를_뗀다() {
        assert_eq!(clean("“Hello,”"), "Hello");
        assert_eq!(clean("...word!"), "word");
        assert_eq!(clean("(안녕)"), "안녕");
        assert_eq!(clean("don't"), "don't");
        assert_eq!(clean(""), "");
        assert_eq!(clean("?!?"), "");
        assert_eq!(clean("  hi  "), "hi");
    }

    #[test]
    fn 키는_소문자_공백제거() {
        assert_eq!(key("  Hello "), "hello");
        assert_eq!(key_of("“Hello,”"), "hello");
        assert_eq!(key("안녕"), "안녕");
    }

    #[test]
    fn 키_목록을_읽는다() {
        assert_eq!(parse_keys("[\"hello\",\"world\"]"), vec!["hello", "world"]);
        assert_eq!(parse_keys("[]"), Vec::<String>::new());
        assert_eq!(parse_keys("\"a\\\"b\""), Vec::<String>::new());
        assert_eq!(parse_keys("[\"a\\\"b\",\"안녕\"]"), vec!["a\"b", "안녕"]);
        assert_eq!(parse_keys("["), Vec::<String>::new());
    }

    #[test]
    fn 단어장에서_찾는다() {
        let mut v = VocabSet::new();
        assert_eq!(v.load(vec!["hello".into(), "world".into(), "".into()]), 2);
        assert!(v.has_token("Hello,"));
        assert!(v.has_token("world."));
        assert!(!v.has_token("hell"));
        assert!(!v.has_token(""));
    }
}
