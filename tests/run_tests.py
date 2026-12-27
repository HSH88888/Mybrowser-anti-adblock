#!/usr/bin/env python3
"""내 브라우저 자동 테스트 진입점 (CI도 이걸 씀).

실행:  pip install playwright && python -m playwright install chromium
  python3 tests/run_tests.py                     전부 (정적 검사 + 모든 묶음)
  python3 tests/run_tests.py youtube instagram   그 묶음만 (정적 검사는 늘 먼저)
  python3 tests/run_tests.py --changed           바뀐 파일(커밋 안 된 것 + 마지막 커밋)에 해당하는 묶음만
  python3 tests/run_tests.py --list              묶음 이름·파일→묶음 표
  -j N                                           동시에 돌릴 테스트 수 (기본 8, 1이면 하나씩)

- 정적 검사: tests/static_checks.py (스크립트 파일 목록·기능 연결·안내서·JS 문법)
- 웹페이지 스크립트 테스트: tests/web/test_<묶음>.py — 진짜 사이트 대신 흉내 낸 페이지(가짜 유튜브·네이버 등).
  브라우저는 한 번만 띄우고, 테스트마다 따로 창(context)을 열어 동시에 돌림. 출력은 테스트가 끝날 때 한꺼번에.
하나라도 실패하면 종료 코드 1.
"""
import asyncio
import importlib
import pathlib
import subprocess
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "web"))
sys.path.insert(0, str(HERE))

import common  # noqa: E402
import static_checks  # noqa: E402

# 묶음 이름 → tests/web/test_<이름>.py (이름은 docs/features와 맞춤: video = video-fullscreen)
GROUPS = ["youtube", "video", "instagram", "translate", "auto_scroll", "video_fx", "misc"]

# --changed: 테스트가 직접 읽지 않는 자바 파일 → 그 기능의 묶음 (자바는 웹 테스트가 안 돌리지만, 넣는 스크립트·값이 바뀔 수 있어서)
JAVA_GROUPS = {
    "VideoControls.java": ["video"], "VideoQuality.java": ["video"], "AvSync.java": ["video"],
    "YouTubeTools.java": ["youtube"], "PlaybackSpeed.java": ["youtube"], "YouTubeResume.java": ["youtube"],
    "IgNext.java": ["instagram"], "IgLayout.java": ["instagram"], "LinkRouter.java": ["instagram"],
    "Translate.java": ["translate"], "AiAsk.java": ["translate"], "AutoScroll.java": ["auto_scroll", "instagram"], "VideoFx.java": ["video_fx"],
    "ForceZoom.java": ["misc"], "ReadAloud.java": ["misc"],
    "ShortcutFolderStore.java": ["misc"], "ShortcutFolderSheet.java": ["misc"],
    "HomePress.java": ["misc"],   # 1.0.93 홈 길게 누르기 판단 (home.html과 같이 misc가 봄)
    "TapHighlight.java": ["misc"],  # 2.0.25 사진 글 터치 번쩍임 제거 (tap_highlight.js를 misc가 봄)
    "VoiceCommand.java": ["misc"],  # 1.0.95 말로 입력이 넣는 voice_fill.js를 misc가 테스트함
}
# 웹 테스트와 상관없는 파일 (정적 검사만): 자바 쪽 기능·문서·도구 등. 여기 없고 표에도 없는 파일은 '전부'
STATIC_ONLY_JAVA = {"AdBlock.java", "BrowserMenu.java", "MenuDialogs.java", "SearchUrls.java",   # 1.0.97 메뉴 창 분리·검색 주소 한 곳 (페이지 스크립트 없음)
                    "AdDebugLog.java", "AdDebugExport.java",   # 1.0.2 광고 데이터 추출 (페이지 스크립트 없음 — AdDebugCheck가 확인)
                    "YtAdBlock.java",   # 1.0.3 유튜브 자체 광고 경로·ad.js 스텁 판단 (YtAdBlockCheck가 확인)
                    "MenuLayout.java",   # 1.0.101 더보기 카드 자리·높이 (순수 계산, MenuLayoutCheck가 확인)
                    "Feature.java", "GeoPermission.java", "ImageSearch.java",
                    "EdgeSwipe.java", "FullscreenBar.java",   # 1.0.96 터치·툴바 (페이지 스크립트 없음 — 정적 검사만)
                    "MicPermission.java", "PlaybackService.java", "Prefs.java", "ShareProvider.java", "SiteTextZoom.java",
                    "ToolsSheet.java", "SheetUi.java", "VoiceShortcutAdd.java",
                    "HomeRestore.java",   # 1.0.113 복원 직후 currentUrl 맞추기 (페이지 스크립트 없음 — HomeRestoreCheck가 확인)
                    "SelfCheck.java",     # 1.0.127 앱 내 자가 점검 (페이지 스크립트 없음 — SelfCheckCheck가 확인)
                    "HomeUrl.java", "BackOrder.java", "PillMenu.java", "TabManager.java", "ExtensionHub.java",
                    "RenderRecovery.java",   # 2.0.44 웹 화면 엔진이 죽으면 화면 다시 만들기 (RenderRecoveryCheck가 확인)
                    "CrashLog.java", "UpdateChecker.java"}   # 2.0.85 더보기 [업데이트 확인] (UpdateCheckerCheck가 확인)   # 2.0.47 앱이 꺼진 이유 기록 (CrashLogCheck가 확인)   # 2.0.44 웹 화면 엔진이 죽으면 화면 다시 만들기 (RenderRecoveryCheck가 확인)   # 1.0.130 홈 판별·뒤로 가기 단계·제어창 목록·창 목록·확장 허브
STATIC_ONLY_PREFIX = ("docs/", "tools/", ".github/", "app/src/main/res/")
STATIC_ONLY_FILES = {"CLAUDE.md", "README.md", "MyBrowser.apk", "MyBrowser-Anti.apk", "tests/static_checks.py",
                     "app/src/main/AndroidManifest.xml", "app/build.gradle", "app/src/main/assets/adblock.txt"}


def load(group):
    return importlib.import_module("test_" + group)


def js_groups():
    """assets/js 파일 → 그 파일을 쓰는 묶음 (각 묶음 소스의 js("파일") 에서 저절로 만듦 — 표가 낡지 않게)"""
    import re
    m = {}
    for g in GROUPS:
        src = (HERE / "web" / ("test_" + g + ".py")).read_text(encoding="utf-8")
        for f in set(re.findall(r'js\("([\w.]+\.js)"\)', src)):
            m.setdefault(f, []).append(g)
        for f in set(re.findall(r"mybrowser/(\w+\.java)", src)):  # 테스트가 직접 읽는 자바 파일
            m.setdefault(f, []).append(g)
    return m


def groups_for(path, jsmap):
    """바뀐 파일 하나 → 돌릴 묶음 목록 ([] = 정적 검사만, None = 모르는 파일이라 전부)"""
    name = path.rsplit("/", 1)[-1]
    if path.startswith("tests/web/test_") and name[5:-3] in GROUPS:
        return [name[5:-3]]
    if path in ("tests/web/common.py", "tests/run_tests.py") or path.startswith("tests/fixtures/"):
        return None
    if path.startswith("app/src/main/assets/js/"):
        return jsmap.get(name, [])  # 어느 테스트도 안 쓰는 스크립트는 문법 검사(정적)만
    if path == "app/src/main/assets/home.html":
        return ["misc"]  # 홈 화면 JS(바로가기·끌기·폴더)는 misc 묶음이 흉내 페이지로 돌림
    if path.startswith("app/src/main/java/"):
        if name in jsmap or name in JAVA_GROUPS:
            return sorted(set(jsmap.get(name, []) + JAVA_GROUPS.get(name, [])))
        if name in STATIC_ONLY_JAVA:
            return []
        return None  # MainActivity·Bridge·Js 등 여러 기능에 걸친 파일 → 전부
    if path in STATIC_ONLY_FILES or path.startswith(STATIC_ONLY_PREFIX) or path.endswith(".md") \
            or (path.startswith("tests/") and path.endswith("Check.java")):
        return []
    return None


def changed_files():
    def git(*a):
        r = subprocess.run(["git", "-C", str(HERE.parent), *a], capture_output=True, text=True)
        return [x for x in r.stdout.split("\n") if x.strip()] if r.returncode == 0 else []
    return sorted(set(git("diff", "--name-only", "HEAD") + git("diff", "--name-only", "HEAD~1", "HEAD")
                      + git("ls-files", "--others", "--exclude-standard")))


def pick_changed():
    jsmap = js_groups()
    picked = set()
    files = changed_files()
    print("바뀐 파일:", ", ".join(files) or "(없음)")
    for f in files:
        g = groups_for(f, jsmap)
        if g is None:
            print(f"  {f} → 전부 (표에 없는 파일)")
            return list(GROUPS)
        print(f"  {f} → {', '.join(g) or '정적 검사만'}")
        picked.update(g)
    return [g for g in GROUPS if g in picked]


async def run_one(t, browser, sem, times):
    async with sem:
        buf = []
        token = common._out.set(buf)
        t0 = time.time()
        try:
            await t(browser)
        except Exception as e:  # 테스트 자체가 멈추면 실패로 기록
            common.check(t.__name__ + " 실행", False, repr(e)[:300])
        finally:
            common._out.reset(token)
        times[t.__name__] = time.time() - t0
        print("\n".join(buf), flush=True)


async def run_web(groups, jobs):
    from playwright.async_api import async_playwright
    tests = [(g, t) for g in groups for t in load(g).TESTS]
    times = {}
    t0 = time.time()
    async with async_playwright() as pw:
        browser = await pw.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        sem = asyncio.Semaphore(max(1, jobs))
        # 오래 걸리는 테스트부터 시작 (동시에 돌 때 전체 시간이 짧아짐)
        order = sorted(tests, key=lambda gt: -SLOW.get(gt[1].__name__, 0))
        await asyncio.gather(*(run_one(t, browser, sem, times) for _, t in order))
        await browser.close()
    print("\n걸린 시간 (초, 동시에 돌아서 합이 전체보다 큼)")
    for g in groups:
        names = [t.__name__ for t in load(g).TESTS]
        print(f"  {g:12s} {sum(times.get(n, 0) for n in names):6.1f}  (" +
              ", ".join(f"{n[5:]} {times.get(n, 0):.1f}" for n in names) + ")")
    print(f"  웹 테스트 전체 {time.time() - t0:.1f}초 (-j {jobs})")


# 대략 걸리는 시간(초) — 먼저 시작할 순서만 정함 (틀려도 결과는 같음)
SLOW = {"test_ig_next": 40, "test_yt_resume": 26, "test_auto_scroll": 20, "test_video_speed": 17,
        "test_video_zoom": 12, "test_shorts": 12, "test_video_zoom_carousel": 4,
        "test_video_fx": 3, "test_home_drag": 5}


def main():
    args = sys.argv[1:]
    jobs = 8
    if "-j" in args:
        i = args.index("-j")
        jobs = int(args[i + 1])
        del args[i:i + 2]
    if "--list" in args:
        print("묶음:", " ".join(GROUPS))
        for g in GROUPS:
            print(f"  {g:12s} " + ", ".join(t.__name__ for t in load(g).TESTS))
        print("파일 → 묶음 (--changed):")
        for f, gs in sorted(js_groups().items()):
            print(f"  {f:22s} {', '.join(gs)}")
        for f, gs in sorted(JAVA_GROUPS.items()):
            print(f"  {f:22s} {', '.join(gs)} (자바)")
        return 0
    if "--changed" in args:
        groups = pick_changed()
    elif args:
        bad = [a for a in args if a not in GROUPS]
        if bad:
            print("모르는 묶음:", bad, "→ --list 로 확인")
            return 2
        groups = [g for g in GROUPS if g in args]
    else:
        groups = list(GROUPS)
    t0 = time.time()
    static_checks.run_all()
    if groups:
        asyncio.run(run_web(groups, jobs))
    else:
        print("돌릴 웹 테스트 묶음 없음 (정적 검사만)")
    results = common.results
    failed = [r for r in results if not r[1]]
    if failed:
        print("\n실패:")
        for name, _, detail in failed:
            print(f"  FAIL {name}  → {detail}")
    print(f"\n{len(results) - len(failed)}/{len(results)} 통과 ({time.time() - t0:.0f}초, 묶음: {' '.join(groups) or '없음'})")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
