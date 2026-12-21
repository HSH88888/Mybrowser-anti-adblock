/* voice_fill.js — 말로 현재 페이지 입력칸에 글자 넣기 (1.0.95)
 *
 * 부르는 곳: VoiceCommand(자바) — 확인 카드에서 [입력]/[검색]을 누르면
 *   __mybFill('아이유', true)  →  'ok' | 'nosearch'
 *
 * 칸 고르기 (위에서부터 처음 보이는 것):
 *   1) 지금 커서가 들어가 있는 입력칸
 *   2) input[type=search] · name=q|query|keyword|search|s|wd · placeholder/aria-label에 '검색'·'Search'
 *   3) form[role=search]·[role=search] 안의 input
 *   4) 화면에 보이는 input[type=text] · input(타입 없음) · textarea → 마지막으로 contenteditable
 *
 * 값 넣기: HTMLInputElement.prototype의 value setter로 넣고 input·change 이벤트를 직접 보낸다.
 *   (React·유튜브 같은 SPA는 el.value = '…' 만 하면 화면 값이 안 바뀌므로 프로토타입 setter를 쓴다)
 * 검색이면 form.requestSubmit() → form이 없거나 실패하면 Enter 키 이벤트.
 */
(function () {
  if (window.__mybFill) return;

  var PICK = [
    'input[type=search]',
    'input[name=q]', 'input[name=query]', 'input[name=keyword]', 'input[name=search]',
    'input[name=s]', 'input[name=wd]', 'input[name=word]',
    'input[placeholder*="검색"]', 'input[placeholder*="Search"]', 'input[placeholder*="search"]',
    'input[aria-label*="검색"]', 'input[aria-label*="Search"]',
    '[role=search] input', 'form[role=search] input',
    'input[type=text]', 'input:not([type])', 'textarea'
  ];

  function shown(el) {
    if (!el || el.disabled || el.readOnly) return false;
    var t = (el.getAttribute && el.getAttribute('type') || '').toLowerCase();
    if (t === 'hidden' || t === 'submit' || t === 'button' || t === 'checkbox' || t === 'radio'
        || t === 'file' || t === 'image' || t === 'range' || t === 'color') return false;
    var r = el.getBoundingClientRect();
    if (!r || r.width < 8 || r.height < 8) return false;
    var st = null;
    try { st = window.getComputedStyle(el); } catch (e) { st = null; }
    if (st && (st.visibility === 'hidden' || st.display === 'none' || st.opacity === '0')) return false;
    return true;
  }

  function editable(el) {
    return el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable === true);
  }

  function pick() {
    var a = document.activeElement;
    if (editable(a) && shown(a)) return a;
    var i, j, list;
    for (i = 0; i < PICK.length; i++) {
      list = document.querySelectorAll(PICK[i]);
      for (j = 0; j < list.length; j++) if (shown(list[j])) return list[j];
    }
    list = document.querySelectorAll('[contenteditable=true],[contenteditable=""]');
    for (j = 0; j < list.length; j++) if (shown(list[j])) return list[j];
    return null;
  }

  function fire(el, name) {
    var e;
    try {
      e = new Event(name, { bubbles: true });
    } catch (err) {
      e = document.createEvent('Event');
      e.initEvent(name, true, false);
    }
    el.dispatchEvent(e);
  }

  function set(el, text) {
    try { el.focus(); } catch (e) { /* 안 보이는 칸이면 무시 */ }
    if (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA') {
      var proto = el.tagName === 'TEXTAREA'
        ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
      var d = Object.getOwnPropertyDescriptor(proto, 'value');
      if (d && d.set) d.set.call(el, text); else el.value = text;
    } else {
      el.textContent = text;      // contenteditable
    }
    fire(el, 'input');
    fire(el, 'change');
  }

  function send(el) {
    var form = el.form || (el.closest && el.closest('form'));
    if (form) {
      try {
        if (form.requestSubmit) { form.requestSubmit(); return; }
        form.submit();
        return;
      } catch (e) { /* 아래 Enter 키로 */ }
    }
    var keys = ['keydown', 'keypress', 'keyup'];
    for (var i = 0; i < keys.length; i++) {
      var ev;
      try {
        ev = new KeyboardEvent(keys[i], {
          key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true
        });
      } catch (e) {
        ev = document.createEvent('Event');
        ev.initEvent(keys[i], true, true);
      }
      el.dispatchEvent(ev);
    }
  }

  window.__mybFill = function (text, submit) {
    var t = text == null ? '' : String(text);
    var el = pick();
    if (!el) return 'nosearch';
    set(el, t);
    if (submit) send(el);
    return 'ok';
  };
})();
