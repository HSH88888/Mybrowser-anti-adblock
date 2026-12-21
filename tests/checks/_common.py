"""정적 검사 공용 도우미 (tests/checks/* 에서 공유)."""
import re
import shutil
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "web"))
from common import ROOT, JS_DIR, check, log  # noqa: E402


def method_body(src, name):
    """자바 소스에서 이름이 name인 함수 몸통(중괄호 안)을 돌려줌. 없으면 None"""
    m = re.search(r"\b[\w.\[\]<>]+\s+" + name + r"\s*\([^)]*\)\s*(?:throws [\w, ]+)?\{", src)
    if not m:
        return None
    i, depth = m.end(), 1
    while depth and i < len(src):
        depth += {"{": 1, "}": -1}.get(src[i], 0)
        i += 1
    return src[m.end():i - 1]

def _vector_xml(path):
    """벡터 XML 하나 → (폭, 높이, viewportWidth, viewportHeight, path 수, 그라데이션 수).
    빌드 없이 아이콘 그림이 정말 벡터 XML 인지, aapt2 가 읽는 인라인 그라데이션 구조인지 보려고 쓴다."""
    import xml.etree.ElementTree as ET
    try:
        root = ET.parse(str(path)).getroot()
    except Exception:
        return None
    if not root.tag.endswith("vector"):
        return None

    def a(name):
        return root.get("{http://schemas.android.com/apk/res/android}" + name) or ""

    els = list(root.iter())
    local = lambda e: e.tag.rsplit("}", 1)[-1]
    return (a("width"), a("height"), a("viewportWidth"), a("viewportHeight"),
            sum(1 for e in els if local(e) == "path"), sum(1 for e in els if local(e) == "gradient"))

def _aapt2_icon_compile(res):
    """aapt2 가 있으면 아이콘 두 XML 을 **실제로 컴파일**해 본다 → (성공?, 오류) 또는 None(건너뜀).
    `aapt:attr` 인라인 그라데이션은 aapt2 만 읽는 문법이라, 여기서 걸러야 CI 첫 빌드가 안 깨진다."""
    import os
    import tempfile
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    cands = sorted((Path(sdk) / "build-tools").glob("*/aapt2")) if sdk else []
    if not cands:
        return None
    out = Path(tempfile.mkdtemp()) / "icon.zip"
    r = subprocess.run([str(cands[-1]), "compile", "-o", str(out),
                        str(res / "drawable/ic_launcher_bg.xml"),
                        str(res / "drawable/ic_launcher_fg.xml")],
                       capture_output=True, text=True)
    return (r.returncode == 0, (r.stderr or r.stdout).strip()[:300])

def js_guard_names():
    """assets/js 파일별 '중복 실행 방지(가드) 변수' 이름 — `if (window.__mybX) return;` 꼴의 window.__mybX.

    한 파일 안에서 몇 번을 넣어도 한 번만 돌게 하는 그 변수다. 두 파일이 같은 이름을 쓰면,
    먼저 들어간 쪽이 세워 둔 값을 보고 뒤 파일이 통째로 건너뛰어진다(1.0.125의 화질 알약 사고).
    """
    guards = {}
    for f in sorted(JS_DIR.glob("*.js")):
        src = f.read_text(encoding="utf-8")
        names = set()
        for m in re.finditer(r"\bif\s*\(", src):
            i = m.end() - 1  # '(' 자리
            depth, j = 0, i
            while j < len(src):
                if src[j] == "(":
                    depth += 1
                elif src[j] == ")":
                    depth -= 1
                    if depth == 0:
                        break
                j += 1
            if not src[j + 1:j + 40].lstrip().startswith("return"):  # 조건이 참이면 그냥 return 하는 if만
                continue
            names |= set(re.findall(r"window\.(__myb\w*)", src[i + 1:j]))
        if names:
            guards[f.name] = sorted(names)
    return guards
