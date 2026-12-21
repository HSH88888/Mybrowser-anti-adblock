"""정적 검사: MyBrowser-Anti 2.0.40 — 전체화면 자막 겹침·카드 정렬 · 단어 즐겨찾기(색칠)·단어장·맞추기."""
import re

from checks._common import ROOT, JS_DIR, check, log


def check_fs_240():
    """2.0.40 ① — 전체화면에서 유튜브 기본 자막이 뒤로 겹쳐 보이던 것 · 상단 제어 줄 `끄기`가 잘리던 것

    스크린샷 4장(`45801`·`45803`·`45805`·`45807`, 2026-11-25):
      A. 유튜브 기본 자막(큰 흰 글씨)이 앱의 전체화면 자막 바 **뒤에** 두 겹으로 보였다.
         `ext_yt_lr.js`의 `syncCc`가 `!document.fullscreenElement`일 때만 숨겼기 때문 — 전체화면에서는 늘 풀렸다.
         이제 앱의 네이티브 자막 바가 떠 있으면(`window.__mybExtFsSub` ← `ExtensionHub.syncFsSub` → `Pure.fsSubJs`)
         전체화면에서도 숨긴다. `display:none`은 금지 — `.ytp-caption-segment`의 `textContent`(실시간 CC 읽기)가
         비면 자막이 통째로 죽는다. `visibility:hidden` + `opacity:0`만 쓴다.
      B. 상단 제어 줄이 `HorizontalScrollView` 안이라 오른쪽 `끄기`가 잘려 보였고, 카드가 좌우로 치우쳤다
         (`FrameLayout`은 좌우 마진이 다르면 그 차이만큼 밀린다). 이제 알약을 폭에 맞춰 1~2줄로 나누고
         (`flowFsCtrl`), 좌우 여백을 같은 값(`side`)으로 주어 화면 하단 가운데에 앉힌다. 중복 라벨('이중 자막')도 뺐다.
    """
    log("전체화면 자막 겹침 · 제어 줄 잘림 · 카드 가운데 (2.0.40)")
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    hub = (ROOT / "app/src/main/java/com/hsh/mybrowser/ExtensionHub.java").read_text(encoding="utf-8")
    main = (ROOT / "app/src/main/java/com/hsh/mybrowser/MainActivity.java").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")

    # ---- A. 기본 자막 숨김
    check("기본 자막 숨김은 visibility:hidden + opacity:0 (display:none 아님 — 실시간 CC 글자를 계속 읽는다)",
          "'.ytp-caption-window-container,.caption-window,.caption-window-container,.caption-visual-line'" in raw
          and "{visibility:hidden!important;opacity:0!important;pointer-events:none!important;}" in raw
          and "'.ytp-caption-segment{visibility:hidden!important;opacity:0!important;}'" in raw
          and "display:none" not in raw.split("var CC_HIDE_CSS")[1].split(";")[0])
    check("모바일 자막 렌더러(ytm-closed-caption-renderer)와 영상 트랙(::-webkit-media-text-track-display)까지 덮는다",
          "ytm-closed-caption-renderer" in raw and "video::-webkit-media-text-track-display" in raw)
    check("전체화면에서도 숨김을 유지한다 (cardUp || (inFs && fsSubOn))",
          "var inFs = !!document.fullscreenElement;" in raw
          and "var hideNativeCc = haveCaption && (cardUp || (inFs && fsSubOn));" in raw)
    check("전체화면을 드나들면 바로 다시 계산한다 (fullscreenchange · onFsChange)",
          "function onFsChange() {" in raw
          and "document.addEventListener('fullscreenchange', onFsChange, true);" in raw
          and "document.removeEventListener('fullscreenchange', onFsChange, true);" in raw)
    check("앱이 '전체화면 자막 바가 떠 있다'를 알려 주는 입구 (window.__mybExtFsSub)",
          "window.__mybExtFsSub = function (on) {" in raw and "fsSubOn = !!on;" in raw)
    check("페이지를 열 때 시작값을 심고(Pure.fsSubSeed), 상태가 바뀌면 알린다(Pure.fsSubJs)",
          "static String fsSubSeed(boolean on) {" in hub and "Pure.fsSubSeed(isFsOn(id))" in hub
          and "static String fsSubJs(boolean on) {" in hub and "push(Pure.fsSubJs(show));" in hub)

    # ---- B. 제어 줄 · 카드 자리
    check("제어 줄은 더 이상 가로 스크롤 안이 아니다 (끄기까지 다 보이게)",
          "new HorizontalScrollView(" not in hub and "import android.widget.HorizontalScrollView;" not in hub
          and "flowFsCtrl(" in hub)
    check("알약을 폭에 맞춰 1~2줄로 나눈다 (flowFsCtrl · fsCtrlWrap)",
          "private void flowFsCtrl(int maxW) {" in hub and "private LinearLayout fsCtrlWrap;" in hub
          and "private final List<TextView> fsCtrlPills = new ArrayList<>();" in hub
          and "collectFsPills(bar);" in hub)
    check("카드 안쪽 폭으로 줄을 나눈다 (layoutFsSub가 flowFsCtrl(cardW - a.dp(24)))",
          "flowFsCtrl(cardW - a.dp(24));" in hub)
    check("좌우 여백을 같은 값으로 주어 카드가 화면 하단 가운데에 앉는다",
          "int side = Math.max(left, right) + a.dp(10);" in hub
          and "clp.leftMargin = side;" in hub and "clp.rightMargin = side;" in hub)
    check("중복 라벨('이중 자막')을 뺐다", 'tag.setText("이중 자막");' not in hub)
    check("제어 줄은 이전 · 다음 · 다시 · 한 문장씩 · 한글 · 🔊 문장 · 투명 % · 끄기 (끄기가 마지막)",
          'bar.addView(fsPill("이전", v -> cmdYt("prev", null)));' in hub
          and 'bar.addView(fsPill("다음", v -> cmdYt("next", null)));' in hub
          and 'bar.addView(fsPill("🔊 문장", v -> cmdYt("playLine", null)));' in hub
          and 'bar.addView(fsPill("끄기", v -> setFsOn(Pure.EXT_YT_LR, false)));' in hub
          and hub.find('fsPill("이전"') < hub.find('fsPill("끄기"'))
    check("투명도 알약 글자가 짧아도 뜻이 남는다 (85% · 0%)",
          'fsBtnAlpha = fsPill("85%", v -> showFsAlphaList(Pure.EXT_YT_LR));' in hub
          and 'String label = pct == 0 ? "0%" : (pct + "%");' in hub)

    # ---- 손대지 않은 파일 · 문서 · 테스트
    untouched = ["ig_fit.js", "force_zoom.js"]
    marks = [f for f in untouched if "2.0.40" in (JS_DIR / f).read_text(encoding="utf-8")]
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    jmarks = [f for f in ("BrowserBars.java", "ThemeHelper.java", "FullscreenBar.java",
                          "VideoControls.java", "BrowserWebView.java")
              if "2.0.40" in (jd / f).read_text(encoding="utf-8")]
    check("브라우저 본체 파일에 2.0.40 흔적 0", not marks and not jmarks, (marks, jmarks))
    check("MainActivity 0줄 (fsSub·flowFsCtrl·vocab 없음)",
          "fsSub" not in main and "flowFsCtrl" not in main and "vocab" not in main.lower())
    check("웹 테스트가 전체화면 숨김·색칠·단어장을 확인 (test_ext_yt_lr_240)",
          "async def test_ext_yt_lr_240(" in web and "test_ext_yt_lr_240" in web)
    check("VERSIONS에 2.0.40 행이 있다 (전체화면 자막·단어장)",
          "2.0.40" in versions and "단어장" in versions and "전체화면" in versions)
    check("youtube 기능 문서가 2.0.40을 적는다",
          "2.0.40" in docs and "visibility" in docs and "단어장" in docs)


def check_vocab_240():
    """2.0.40 ② — 단어 즐겨찾기(자막 색칠) · 독립 단어장 · 단어 맞추기

    사용자 지시: "단어장은 **확장으로 브라우저와 별개의 구조**"
      · 저장소 `YtVocabStore` — `SharedPreferences("myb_ext_vocab")`(`Prefs`·`dials`와 다른 파일). JSON 배열
        `{word,key,phonetic,ko,enKo,en,savedAt}`. `Pure`는 **org.json을 쓰지 않는다**(JDK 테스트에서 껍데기라
        `RuntimeException: Stub!`) — `ShortcutFolderStore.Pure`처럼 손으로 읽고 쓴다.
      · `Bridge` 5개(`vocabToggle`·`vocabKeys`·`vocabRemove`·`vocabOpen`·`vocabQuiz`) — 전부 확장 켜짐 + 유튜브일 때만.
      · 사전 카드: `☆ 즐겨찾기`/`★ 저장됨` 토글 + `⭐ 단어장`. 담은 단어는 자막(`renderOrigWords` → `.w.sv`)과
        전체화면 네이티브 오버레이(`BackgroundColorSpan`)에서 금빛으로 색칠되고, ★를 끄면 즉시 풀린다.
      · `YtVocabUi` — 단어장(단어·발음기호·뜻·영영 해석·🔊·✕) / 맞추기(4지선다, 4개 미만이면 카드 뒤집기).
        `더보기 › 확장 기능 › ⭐ 단어장`·사전 카드·전체화면 사전 박스에서 연다.
    """
    log("단어 즐겨찾기 · 단어장 · 맞추기 (2.0.40)")
    jd = ROOT / "app/src/main/java/com/hsh/mybrowser"
    store = (jd / "YtVocabStore.java").read_text(encoding="utf-8")
    ui = (jd / "YtVocabUi.java").read_text(encoding="utf-8")
    hub = (jd / "ExtensionHub.java").read_text(encoding="utf-8")
    bridge = (jd / "Bridge.java").read_text(encoding="utf-8")
    prefs = (jd / "Prefs.java").read_text(encoding="utf-8")
    raw = (JS_DIR / "ext_yt_lr.js").read_text(encoding="utf-8")
    main = (jd / "MainActivity.java").read_text(encoding="utf-8")
    versions = (ROOT / "docs/VERSIONS.md").read_text(encoding="utf-8")
    docs = (ROOT / "docs/features/youtube.md").read_text(encoding="utf-8")
    readme = (ROOT / "README.md").read_text(encoding="utf-8")
    map_md = (ROOT / "docs/MAP.md").read_text(encoding="utf-8")
    web = (ROOT / "tests/web/test_youtube.py").read_text(encoding="utf-8")
    chk = (ROOT / "tests/YtVocabCheck.java").read_text(encoding="utf-8")
    checks_py = (ROOT / "tests/static_checks.py").read_text(encoding="utf-8")

    # ---- 저장소 분리
    check("단어장은 브라우저와 다른 파일에 저장한다 (SharedPreferences \"myb_ext_vocab\")",
          'static final String FILE = "myb_ext_vocab";' in store
          and "a.getSharedPreferences(FILE, Context.MODE_PRIVATE)" in store
          and '"myb_ext_vocab"' not in prefs and "VOCAB" not in prefs)
    check("저장 형식은 항목 하나에 word·key·phonetic·ko·enKo·en·savedAt",
          all(('\\"%s\\":' % k) in store
              for k in ("word", "key", "phonetic", "ko", "enKo", "en", "savedAt")))
    check("저장·읽기는 org.json 없이 손으로 (JDK 테스트가 그대로 도는 Pure)",
          "import org.json" not in store and "static List<Item> parse(String raw) {" in store
          and "static String write(List<Item> all) {" in store and "private static String readStr(" in store)
    check("같은 단어는 key(소문자)로 하나만 · 담으면 맨 앞 · 다시 담으면 빠진다",
          "static List<Item> toggle(List<Item> all, Item it) {" in store and "out.add(0, withTime);" in store
          and "static boolean has(List<Item> all, String word) {" in store)
    check("자막 색칠용 키 목록(writeKeys)과 상한(MAX)",
          "static String writeKeys(List<Item> all) {" in store and "static final int MAX = 500;" in store)
    check("맞추기 보기·순서·점수는 순수 로직 (choices·quizOrder·score·meaningOf)",
          "static String[] choices(List<Item> all, Item q, Random rnd) {" in store
          and "static List<Item> quizOrder(List<Item> all, Random rnd) {" in store
          and "static String score(int right, int total) {" in store
          and "static String meaningOf(Item it) {" in store)
    check("4개 미만이면 보기를 만들지 않는다 (화면은 카드 뒤집기로)", "if (others.size() < 3) return null;" in store)

    # ---- Bridge (페이지 → 앱)
    blockers = [m for m in ("vocabToggle", "vocabKeys", "vocabRemove", "vocabOpen", "vocabQuiz")
                if ("public String %s(" % m) not in bridge and ("public void %s(" % m) not in bridge]
    check("Bridge에 단어장 5개 (vocabToggle·vocabKeys·vocabRemove·vocabOpen·vocabQuiz)", not blockers, blockers)
    guard = bridge.split("private boolean vocabOk() {")[1].split("}")[0] if "private boolean vocabOk() {" in bridge else ""
    check("단어장 메서드는 확장 켜짐 + 유튜브일 때만 통과한다 (격리)",
          guard.count("if (!a.extensions.isOn(ExtensionHub.Pure.EXT_YT_LR)) return false;") == 1
          and "matchesUrl(ExtensionHub.Pure.EXT_YT_LR, a.currentUrl)" in guard
          and bridge.count("if (!vocabOk()) return") == 5)
    check("담기 결과는 \"1\"/\"0\" (사전 카드의 ☆/★이 바로 고친다)",
          'return saved ? "1" : "0";' in bridge and 'if (!vocabOk()) return "0";' in bridge)
    check("앱이 저장소를 한 곳으로 (ExtensionHub.vocab())",
          "YtVocabStore vocab() {" in hub and "vocabStore = new YtVocabStore(a);" in hub)

    # ---- 사전 카드 (JS)
    check("사전 카드에 ☆ 즐겨찾기 / ⭐ 단어장 버튼이 있다",
          "var dStar = mkBtn('☆ 즐겨찾기', function () { toggleVocab(); });" in raw
          and "var dVocab = mkBtn('⭐ 단어장'," in raw
          and "df.appendChild(dStar);" in raw)
    check("담긴 단어면 ★ 저장됨으로 바뀐다 (paintStar)", "function paintStar(on) {" in raw
          and "dStar.textContent = on ? '★ 저장됨' : '☆ 즐겨찾기';" in raw)
    check("담을 때 단어·발음기호·뜻·영영 해석을 앱에 넘긴다",
          "window.MyBrowser.vocabToggle(word, r.phonetic || dp.textContent || ''," in raw
          and "r.ko || dm.textContent || '', r.enKo || '', r.en || de.textContent || '')" in raw)
    check("담은 단어는 자막 문장에서 금빛으로 색칠 (.w.sv)",
          "sp.className = isSavedWord(p) ? 'w sv' : 'w';" in raw
          and "'.w.sv{background:#FFE082;color:#3A2B00;}'" in raw
          and ":host(.dark) .w.sv{background:#7A5B00;color:#FFEDB0;}" in raw)
    check("★를 끄면 색칠도 즉시 풀린다 (rerenderLine)", "function rerenderLine() {" in raw
          and "delete vocab[w.toLowerCase()];" in raw and "rerenderLine();" in raw)
    check("앱 단어장이 바뀌면 페이지 색칠도 따라 바뀐다 (__mybExtVocabSync · vocabKeys)",
          "window.__mybExtVocabSync = vocabApply;" in raw and "window.MyBrowser.vocabKeys" in raw
          and "window.__mybExtVocabHas = function (w) { return isSavedWord(w) ? 1 : 0; };" in raw)

    # ---- 전체화면 사전 박스
    check("전체화면 사전 박스에도 ☆ 저장 · ⭐ 단어장 (fsDictStar · refreshFsStar · paintFsStar)",
          "private TextView fsDictStar;" in hub and "fsDictStar = fsPill(\"☆ 저장\", v -> {" in hub
          and "private void refreshFsStar() {" in hub and "private void paintFsStar(boolean on) {" in hub)
    check("전체화면 자막도 담은 단어를 금빛으로 색칠한다 (BackgroundColorSpan)",
          "new BackgroundColorSpan(bg)" in hub and "new ForegroundColorSpan(fg)" in hub
          and "if (savedWord(word)) {" in hub)

    # ---- 단어장 화면
    check("단어장 화면은 확장 안의 독립 클래스 (YtVocabUi · Feature 아님 → MainActivity 0줄)",
          "final class YtVocabUi {" in ui and "implements Feature" not in ui and "YtVocab" not in main)
    check("단어장 목록: 단어·발음기호·한글 뜻·영영 해석 + 🔊 · ✕",
          "w.setText(it.word + (it.phonetic.isEmpty() ? \"\" : \"  \" + it.phonetic));" in ui
          and "top.addView(smallButton(\"🔊\"" in ui and "top.addView(smallButton(\"✕\"" in ui
          and "ek.setText(\"영영 뜻 해석: \" + it.enKo);" in ui)
    check("두 탭 (단어장 · 맞추기) + 개수 안내",
          'tabList = tabPill("단어장", TAB_LIST);' in ui and 'tabQuiz = tabPill("맞추기", TAB_QUIZ);' in ui
          and "\"담은 단어 \" + n + \"개 · 브라우저 설정과 따로 보관해요\"" in ui)
    check("맞추기: 4지선다 + 4개 미만이면 카드 뒤집기 + 점수",
          "final String[] choices = YtVocabStore.Pure.choices(all, q, rnd);" in ui
          and "renderFlip(q);" in ui and "\"문제 \" + (qi + 1) + \" / \" + quiz.size()" in ui
          and "\"맞추기 끝!  \" + right + \"개 맞혔어요" in ui)

    # ---- 여는 곳 · 뒤로 가기
    check("여는 곳 세 가지 — 더보기 › 확장 기능 · 사전 카드 · 전체화면 사전",
          "list.addView(vocabRow());" in hub and 'SheetUi.row(a, 0, "⭐ 단어장"' in hub
          and "void showVocab(int tab) {" in hub and "if (isVocabOpen()) {" in hub)
    check("뒤로 가기는 단어장부터 닫는다", "if (isVocabOpen()) {   // 2.0.40" in hub
          and "hideVocab();\n            return true;" in hub)

    # ---- 테스트 · 문서
    check("JDK 테스트가 저장·탐색·보기 로직을 확인 (tests/YtVocabCheck.java)",
          "public class YtVocabCheck" in chk and "YtVocabStore.Pure.choices" in chk
          and "YtVocabStore.Pure.toggle" in chk)
    check("정적 검사가 static_checks.run_all()에 등록됨",
          "from checks import vocab" in checks_py and "vocab.check_fs_240()" in checks_py
          and "vocab.check_vocab_240()" in checks_py)
    check("웹 테스트가 ☆/★ 색칠·단어장 열기를 확인 (test_ext_yt_lr_240)",
          "☆ 즐겨찾기" in web and "★ 저장됨" in web and "__mybExtVocabSync" in web)
    check("VERSIONS 2.0.40 행에 색칠·단어장·맞추기를 적는다",
          bool(re.findall(r"^\| \*\*2\.0\.40\*\* \| (.+?) \| ", versions, re.M))
          and "색칠" in re.findall(r"^\| \*\*2\.0\.40\*\* \| (.+?) \| ", versions, re.M)[0]
          and "맞추기" in re.findall(r"^\| \*\*2\.0\.40\*\* \| (.+?) \| ", versions, re.M)[0])
    check("youtube 기능 문서가 YtVocabStore·YtVocabUi·색칠을 적는다",
          "YtVocabStore" in docs and "YtVocabUi" in docs and ".w.sv" in docs)
    check("README·파일 지도에 2.0.40을 적는다",
          "2.0.40" in readme and "YtVocabStore.java" in map_md and "YtVocabUi.java" in map_md)


def check_fs_reflow_246():
    """2.0.46 — 전체화면 `자막 ON` 알약을 누르면 앱이 꺼지던 것 (스크린샷 45841·45843)

    `flowFsCtrl`이 두 번째로 돌 때(자막 ON → showControls → onVideoUiChanged → syncFsSub → layoutFsSub)
    `fsCtrlWrap.removeAllViews()`는 줄(row)만 떼고 알약은 예전 줄에 남겨 둔다 → 새 줄에 붙이면
    IllegalStateException("The specified child already has a parent"). 알약을 새 줄에 붙이기 전에 예전 부모에서 뗀다."""
    log("전체화면 자막 줄 나눔을 다시 해도 꺼지지 않음 (2.0.46)")
    src = (ROOT / "app/src/main/java/com/hsh/mybrowser/ExtensionHub.java").read_text(encoding="utf-8")
    m = re.search(r"private void flowFsCtrl\(int maxW\) \{(.*?)\n    \}\n", src, re.S)
    body = m.group(1) if m else ""
    check("flowFsCtrl이 알약을 예전 줄에서 뗀 뒤 새 줄에 붙인다",
          "getParent()" in body and ".removeView(b)" in body
          and body.index(".removeView(b)") < body.index("row.addView(b)"))
