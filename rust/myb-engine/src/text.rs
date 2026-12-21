//! 자바 문자열 규칙을 그대로 옮긴 작은 도우미들.
//!
//! 안드로이드 쪽 `Java`는 UTF-16 `char` 단위로 글자를 다룬다. 같은 결과를 내려면 여기서도
//! "글자 하나 = char 하나"로 다루는 편이 안전하고 읽기 쉽다. 말·사전 매칭은 하루에 몇 번뿐이라
//! `Vec<char>`로 바꾸는 비용은 문제되지 않는다 (광고 차단·자막 키처럼 잦은 곳은 `&str` 그대로 쓴다).

/// 자바 `Character.isLetterOrDigit`의 근사 — 글자(알파벳·한글 등)이거나 숫자.
pub fn is_letter_or_digit(c: char) -> bool {
    c.is_alphabetic() || c.is_numeric()
}

/// 자바 `Character.isWhitespace`와 같은 판정 (줄바꿈·탭·유니코드 공백, 줄바꿈 없는 공백 NBSP는 제외).
pub fn is_ws(c: char) -> bool {
    match c {
        '\u{0009}' | '\u{000A}' | '\u{000B}' | '\u{000C}' | '\u{000D}' | '\u{001C}' | '\u{001D}'
        | '\u{001E}' | '\u{001F}' | '\u{0020}' => true,
        '\u{00A0}' | '\u{2007}' | '\u{202F}' => false,
        _ => c.is_whitespace(),
    }
}

/// 자바 정규식 `\s`(ASCII 공백)인지 — `replaceAll("\\s+", " ")`가 보는 문자.
fn is_ascii_ws(c: char) -> bool {
    matches!(c, ' ' | '\t' | '\n' | '\u{000B}' | '\u{000C}' | '\r')
}

/// 자바 `String.toLowerCase()`처럼 글자 하나를 소문자로 (여러 글자로 늘어나는 경우는 첫 글자만).
pub fn lower_char(c: char) -> char {
    c.to_lowercase().next().unwrap_or(c)
}

/// 문자열 → 글자 배열 (자바 UTF-16 char 대신 유니코드 스칼라 — 한글·영문에서는 같다).
pub fn chars(s: &str) -> Vec<char> {
    s.chars().collect()
}

/// 글자 배열 → 문자열
pub fn to_string(v: &[char]) -> String {
    v.iter().collect()
}

/// 자바 `String.trim()` — 앞뒤의 `\u0020` 이하 글자를 뗀다.
pub fn trim(v: &[char]) -> &[char] {
    let mut a = 0;
    let mut b = v.len();
    while a < b && v[a] <= ' ' {
        a += 1;
    }
    while b > a && v[b - 1] <= ' ' {
        b -= 1;
    }
    &v[a..b]
}

pub fn trim_vec(v: &[char]) -> Vec<char> {
    trim(v).to_vec()
}

pub fn starts_with(v: &[char], s: &[char]) -> bool {
    v.len() >= s.len() && &v[..s.len()] == s
}

pub fn ends_with(v: &[char], s: &[char]) -> bool {
    v.len() >= s.len() && &v[v.len() - s.len()..] == s
}

/// 자바 `String.lastIndexOf(str)` — 없으면 None
pub fn find_last(v: &[char], s: &[char]) -> Option<usize> {
    if s.len() > v.len() {
        return None;
    }
    (0..=v.len() - s.len()).rev().find(|&i| &v[i..i + s.len()] == s)
}

/// 자바 `replaceAll("\\s+", " ")` + `trim()`
pub fn collapse_ws(v: &[char]) -> Vec<char> {
    let mut out = Vec::with_capacity(v.len());
    let mut in_ws = false;
    for &c in v {
        if is_ascii_ws(c) {
            in_ws = true;
            continue;
        }
        if in_ws && !out.is_empty() {
            out.push(' ');
        }
        in_ws = false;
        out.push(c);
    }
    out
}

/// 글자·숫자·공백·마침표만 남기고 나머지는 공백으로 (말 다듬기의 첫 단계)
pub fn keep_readable(v: &[char]) -> Vec<char> {
    v.iter()
        .map(|&c| if is_letter_or_digit(c) || is_ws(c) || c == '.' { c } else { ' ' })
        .collect()
}

/// 끝이 마침표면 계속 떼고 앞뒤 공백을 다듬는다 (자바 `while (s.endsWith(".")) …trim()`)
pub fn strip_trailing_dots(v: &[char]) -> Vec<char> {
    let mut s = v.to_vec();
    while s.last() == Some(&'.') {
        s.pop();
        s = trim_vec(&s);
    }
    s
}
