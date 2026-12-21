//! 마이브라우저 안티 두뇌 — 안드로이드가 부르는 JNI 껍데기.
//!
//! 앱(`com.hsh.mybrowser.Engine`)이 `System.loadLibrary("mybengine")`으로 이 `.so`를 열고,
//! 아래 `native…` 함수를 부른다. 함수 이름은 `Java_<패키지>_<클래스>_<메서드>` 규칙이라
//! **클래스 이름(`Engine`)과 메서드 이름을 바꾸면 부르지 못한다** — R8 규칙(`proguard-rules.pro`)이
//! `Engine`을 지킨다. 실패하면 앱은 조용히 자바 쪽 원래 코드로 넘어간다(`Engine.ready() == false`).
//!
//! 돌려주는 값 규칙 — 자바 쪽이 "엔진이 없음"과 "결과가 없음"을 구분할 수 있게:
//!  - `int`: `-1` = 엔진이 아직 없다(자바 코드로 넘어감), `0` 이상 = 실제 결과
//!  - `String[]`: `null` = 엔진이 없다, 빈 배열 = 찾은 것 없음, 값 = 결과
//!  - `String`: `null` = 엔진이 없다

mod adblock;
mod state;
mod text;
mod vocab;
mod voice;

use std::panic::{catch_unwind, AssertUnwindSafe};

use jni::objects::{JClass, JObject, JString};
use jni::sys::{jboolean, jint, jobjectArray, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

/// 엔진 판(올릴 때마다 1씩) — 앱이 "정말 이 .so가 붙었는지" 확인하는 값
/// 2: 광고 차단을 Brave adblock-rust로 올림 (URL·종류·예외·코스메틱)
const ENGINE_VERSION: jint = 2;

/// 자바 문자열 → Rust 문자열 (실패하면 None → 자바가 원래 코드로 넘어간다)
fn read(env: &mut JNIEnv, s: &JString) -> Option<String> {
    env.get_string(s).ok().map(|v| v.into())
}

/// Rust 문자열 → 자바 문자열
fn back(env: &mut JNIEnv, s: &str) -> jstring {
    match env.new_string(s) {
        Ok(js) => js.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

/// Rust 문자열 목록 → 자바 `String[]` (`None`이면 null)
fn back_array(env: &mut JNIEnv, items: Option<Vec<String>>) -> jobjectArray {
    let items = match items {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let arr = match env.new_object_array(items.len() as i32, "java/lang/String", JObject::null()) {
        Ok(a) => a,
        Err(_) => return std::ptr::null_mut(),
    };
    for (i, s) in items.iter().enumerate() {
        if let Ok(js) = env.new_string(s) {
            let _ = env.set_object_array_element(&arr, i as i32, &JObject::from(js));
        }
    }
    arr.into_raw()
}

/// panic이 앱을 죽이지 않게 감싼다 (경계를 넘는 panic은 프로세스를 끝낸다)
macro_rules! guard {
    ($default:expr, $body:block) => {
        match catch_unwind(AssertUnwindSafe(|| $body)) {
            Ok(v) => v,
            Err(_) => $default,
        }
    };
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVersion(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    ENGINE_VERSION
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    payload: JString,
) -> jboolean {
    guard!(JNI_FALSE, {
        match read(&mut env, &payload) {
            Some(p) => {
                if state::init(&p) {
                    JNI_TRUE
                } else {
                    JNI_FALSE
                }
            }
            None => JNI_FALSE,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlockLoad(
    mut env: JNIEnv,
    _class: JClass,
    rules: JString,
) -> jint {
    guard!(-1, {
        match read(&mut env, &rules) {
            Some(text) => state::adblock_load(&text),
            None => -1,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlockLoadLists(
    mut env: JNIEnv,
    _class: JClass,
    custom: JString,
    easylist: JString,
    list_kr: JString,
) -> jint {
    guard!(-1, {
        let c = read(&mut env, &custom);
        let e = read(&mut env, &easylist);
        let k = read(&mut env, &list_kr);
        match (c, e, k) {
            (Some(c), Some(e), Some(k)) => state::adblock_load_lists(&c, &e, &k),
            _ => -1,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlocked(
    mut env: JNIEnv,
    _class: JClass,
    host: JString,
) -> jint {
    guard!(-1, {
        match read(&mut env, &host) {
            Some(h) => state::adblocked(&h),
            None => -1,
        }
    })
}

/// URL + 발생 페이지 + 요청 종류로 판정 (1 막음 / 0 통과 / -1 엔진 없음)
#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlockedRequest(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    source: JString,
    request_type: JString,
) -> jint {
    guard!(-1, {
        let u = read(&mut env, &url);
        let s = read(&mut env, &source);
        let t = read(&mut env, &request_type);
        match (u, s, t) {
            (Some(u), Some(s), Some(t)) => state::adblocked_request(&u, &s, &t),
            (Some(u), None, Some(t)) => state::adblocked_request(&u, "", &t),
            (Some(u), Some(s), None) => state::adblocked_request(&u, &s, "other"),
            (Some(u), None, None) => state::adblocked_request(&u, "", "other"),
            _ => -1,
        }
    })
}

/// 페이지에 넣을 코스메틱 숨김 JS (null = 엔진 없음 → 앱은 기존 ad_hide.js만)
#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlockCosmetic(
    mut env: JNIEnv,
    _class: JClass,
    page_url: JString,
) -> jstring {
    guard!(std::ptr::null_mut(), {
        match read(&mut env, &page_url) {
            Some(u) => match state::adblock_cosmetic(&u) {
                Some(js) => back(&mut env, &js),
                None => std::ptr::null_mut(),
            },
            None => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeAdBlockCount(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    guard!(-1, { state::adblock_count() })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeCommand(
    mut env: JNIEnv,
    _class: JClass,
    said: JString,
) -> jint {
    guard!(-1, {
        match (read(&mut env, &said), state::get()) {
            (Some(s), Some(st)) => voice::command(&s, &st.voice),
            // 0은 "명령 아님"이라는 진짜 결과라, 엔진이 없을 때는 -1로 알린다
            _ => -1,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeSiteQuery(
    mut env: JNIEnv,
    _class: JClass,
    said: JString,
) -> jstring {
    guard!(std::ptr::null_mut(), {
        match (read(&mut env, &said), state::get()) {
            (Some(s), Some(st)) => {
                let out = voice::site_query(&s, &st.voice);
                back(&mut env, &out)
            }
            _ => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeLookup(
    mut env: JNIEnv,
    _class: JClass,
    said: JString,
) -> jobjectArray {
    guard!(std::ptr::null_mut(), {
        match (read(&mut env, &said), state::get()) {
            (Some(s), Some(st)) => match voice::lookup(&s, &st.voice) {
                Some((name, url)) => back_array(&mut env, Some(vec![name, url])),
                None => back_array(&mut env, Some(Vec::new())),
            },
            _ => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeSiteSearch(
    mut env: JNIEnv,
    _class: JClass,
    said: JString,
) -> jobjectArray {
    guard!(std::ptr::null_mut(), {
        match (read(&mut env, &said), state::get()) {
            (Some(s), Some(st)) => match voice::site_search(&s, &st.voice) {
                Some((site, query)) => back_array(&mut env, Some(vec![site, query])),
                None => back_array(&mut env, Some(Vec::new())),
            },
            _ => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeFill(
    mut env: JNIEnv,
    _class: JClass,
    said: JString,
) -> jobjectArray {
    guard!(std::ptr::null_mut(), {
        match (read(&mut env, &said), state::get()) {
            (Some(s), Some(st)) => match voice::fill(&s, &st.voice) {
                Some((query, submit)) => {
                    let flag = if submit { "1" } else { "0" }.to_string();
                    back_array(&mut env, Some(vec![query, flag]))
                }
                None => back_array(&mut env, Some(Vec::new())),
            },
            _ => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVocabLoad(
    mut env: JNIEnv,
    _class: JClass,
    keys_json: JString,
) -> jint {
    guard!(-1, {
        match read(&mut env, &keys_json) {
            Some(j) => state::vocab_load(&j),
            None => -1,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVocabHas(
    mut env: JNIEnv,
    _class: JClass,
    token: JString,
) -> jint {
    guard!(-1, {
        match read(&mut env, &token) {
            Some(t) => state::vocab_has(&t),
            None => -1,
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVocabClean(
    mut env: JNIEnv,
    _class: JClass,
    raw: JString,
) -> jstring {
    guard!(std::ptr::null_mut(), {
        match read(&mut env, &raw) {
            Some(s) => {
                let out = vocab::clean(&s);
                back(&mut env, &out)
            }
            None => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVocabKey(
    mut env: JNIEnv,
    _class: JClass,
    word: JString,
) -> jstring {
    guard!(std::ptr::null_mut(), {
        match read(&mut env, &word) {
            Some(s) => {
                let out = vocab::key(&s);
                back(&mut env, &out)
            }
            None => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_hsh_mybrowser_Engine_nativeVocabSize(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    guard!(-1, { state::vocab_size() })
}
