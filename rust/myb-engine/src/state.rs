//! 엔진 상태 — 앱이 시작할 때 한 번 적재하고, 그 뒤로는 읽기만 한다.
//!
//! 광고 차단 규칙은 앱이 목록을 읽을 때마다(`adblockLoad`) 새로 채우고, 단어장 키는 담을 때마다
//! (`vocabLoad`) 새로 채운다. 여러 스레드(웹뷰 요청 스레드·화면 스레드)가 함께 부를 수 있어
//! 바뀌는 두 가지는 `Mutex`로 감싼다.

use std::sync::{Mutex, MutexGuard, OnceLock};

use crate::adblock::Rules;
use crate::vocab::VocabSet;
use crate::voice::VoiceData;

pub struct State {
    rules: Mutex<Rules>,
    pub voice: VoiceData,
    vocab: Mutex<VocabSet>,
}

static STATE: OnceLock<State> = OnceLock::new();

/// 잠금이 깨져도(panic) 앱을 멈추지 않고 안의 값을 그대로 쓴다.
fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|e| e.into_inner())
}

/// 표를 적재한다. 이미 적재했으면 true(다시 하지 않음).
pub fn init(payload: &str) -> bool {
    if STATE.get().is_some() {
        return true;
    }
    let state = State {
        rules: Mutex::new(Rules::new()),
        voice: VoiceData::parse(payload),
        vocab: Mutex::new(VocabSet::new()),
    };
    STATE.set(state).is_ok()
}

pub fn get() -> Option<&'static State> {
    STATE.get()
}

pub fn adblock_load(text: &str) -> i32 {
    match get() {
        Some(s) => {
            // 엔진 만드는 동안(목록 파싱·최적화)은 잠금을 잡지 않는다 — 웹뷰 요청 스레드가 기다리지 않게
            let mut fresh = Rules::new();
            let n = fresh.load(text);
            *lock(&s.rules) = fresh;
            n as i32
        }
        None => -1,
    }
}

/// 앱의 세 목록(사용자 목록 + EasyList + List-KR)을 새 엔진으로 만든 뒤 한 번에 바꿔 끼운다.
pub fn adblock_load_lists(custom: &str, easylist: &str, list_kr: &str) -> i32 {
    match get() {
        Some(s) => {
            let mut fresh = Rules::new();
            let n = fresh.load_lists(custom, easylist, list_kr);
            *lock(&s.rules) = fresh;
            n as i32
        }
        None => -1,
    }
}

pub fn adblocked(host: &str) -> i32 {
    match get() {
        // 규칙이 아직 없으면(목록을 못 읽음) 판단하지 않고 -1 — 앱이 자바 코드로 넘어간다
        Some(s) => {
            let rules = lock(&s.rules);
            if rules.is_empty() {
                return -1;
            }
            if rules.is_blocked(host) {
                1
            } else {
                0
            }
        }
        None => -1,
    }
}

/// URL 하나를 리소스 종류·발생 페이지와 함께 판정한다 (1 막음 / 0 통과 / -1 엔진 없음).
pub fn adblocked_request(url: &str, source_url: &str, request_type: &str) -> i32 {
    match get() {
        Some(s) => {
            let rules = lock(&s.rules);
            if rules.is_empty() {
                return -1;
            }
            if rules.should_block(url, source_url, request_type) {
                1
            } else {
                0
            }
        }
        None => -1,
    }
}

/// 페이지에 넣을 코스메틱 숨김 JS (엔진이 없으면 null → 자바가 넘어가지 않고 빈 문자열로 처리).
pub fn adblock_cosmetic(page_url: &str) -> Option<String> {
    match get() {
        Some(s) => {
            let rules = lock(&s.rules);
            if rules.is_empty() {
                return None;
            }
            Some(rules.cosmetic_js(page_url))
        }
        None => None,
    }
}

pub fn adblock_count() -> i32 {
    match get() {
        Some(s) => lock(&s.rules).count as i32,
        None => -1,
    }
}

pub fn vocab_load(keys_json: &str) -> i32 {
    match get() {
        Some(s) => lock(&s.vocab).load(crate::vocab::parse_keys(keys_json)) as i32,
        None => -1,
    }
}

pub fn vocab_has(token: &str) -> i32 {
    match get() {
        // 목록을 아직 넣지 않았으면 판단하지 않고 -1 — 앱이 자바 코드로 넘어간다
        Some(s) => {
            let vocab = lock(&s.vocab);
            if !vocab.loaded() {
                return -1;
            }
            if vocab.has_token(token) {
                1
            } else {
                0
            }
        }
        None => -1,
    }
}

pub fn vocab_size() -> i32 {
    match get() {
        Some(s) => lock(&s.vocab).len() as i32,
        None => -1,
    }
}
