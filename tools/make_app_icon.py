#!/usr/bin/env python3
"""MyBrowser 앱 아이콘 만들기 (1.0.120 — 1.0.119 그림 그대로, PNG 15장 → 고품질 WebP).

⚠️ **1.0.121부터 이 도구는 쓰지 않는다.** 지금 앱 아이콘은 `res/drawable/ic_launcher_bg.xml`·
`ic_launcher_fg.xml` **벡터 XML 2장**이고(그림·색은 이 도구가 만들던 1.0.119 WebP 와 같다),
`res/drawable-*/ic_launcher_*.webp`·`mipmap-*/ic_launcher.webp` 15장은 지웠다.
이 도구를 다시 돌리면 같은 이름의 WebP 가 생겨 벡터를 가리고 APK 도 190KB 넘게 불어난다 —
벡터로는 안 되는 일(래스터 미리보기·원본 대조)이 아니면 돌리지 않는다. **PNG/WebP 아이콘으로 돌아갈 때만** 쓴다.

원본 그림(매트 세라믹 화이트 타일 위의 반투명 블루 글래스 지구본 + 좌우로 넓게 뻗은
샴페인 링 + 지구본 위 흰 재생 삼각형)에서 두 겹을 뽑아 안드로이드 adaptive icon 으로 만든다.

  · 바탕 `ic_launcher_bg.webp` — 타일의 조명을 2차 다항식으로 모델링한 **매트 세라믹 면**.
    타일 테두리(림)와 타일 바깥 그림자는 넣지 않고 캔버스 끝까지 같은 면으로 이어 붙인다:
    런처가 자기 모양(원·스퀴클)으로 잘라 쓰므로 아이콘 안에 네모 테두리가 보이면 안 되고,
    가장자리에 검은/투명 테두리가 남아도 안 된다(알파 없는 RGB).
  · 앞면 `ic_launcher_fg.webp` — 지구본·링·재생 삼각형과 그 그림자만 알파로 분리한 층.
    알파는 ① 실루엣(지구본+링을 채운 모양) 안쪽 1, ② 그 바깥은 조명면과의 차이만큼 —
    그래야 유리 반투명 가장자리와 바닥 그림자가 원본처럼 남는다. 색 = B + d/α.
  · 기하: 108dp 캔버스에서 런처가 보여 주는 것은 가운데 72dp 이고, 원·스퀴클 마스크의
    안전 영역은 지름 66dp 다. 1.0.118은 세로로 긴 삼각형이라 높이로 맞췄지만, 이 그림은
    **가로로 넓은 링**이 있어 가로가 기준이다 — 실루엣 중심에서 가장 먼 점(링 양 끝)을
    `SUBJECT_R_DP`(32dp) 반지름에 맞춰 지름 64dp 로 넣는다. 링 끝·지구본 어느 쪽도
    안전 영역(33dp) 밖으로 나가지 않는다.
  · 레거시 `mipmap-*/ic_launcher.webp` — 두 겹을 합쳐 둥근 사각형으로 자른 48dp 아이콘
    (안드로이드 8.0 미만 런처·일부 앱 정보 화면용. minSdk 26 이라 실제로는 adaptive 가 쓰인다).

1.0.120: 그림은 1.0.119 와 **한 픽셀도 다르지 않다** — 저장 형식만 PNG → WebP(quality 92, method 6)로
바꿔 APK 에서 아이콘 15장이 차지하던 약 191KB 를 약 52KB 로 줄인다(PNG 는 알파 있는 앞면·레거시가
큼). minSdk 26 이라 투명 WebP(안드로이드 4.3/API 18+)를 모든 기기가 읽고, 손실 WebP 의 알파는
무손실로 따로 담기므로 마스크 가장자리는 그대로다. 같은 이름의 예전 `.png` 는 지운다.

이 그림은 저장소에 없다. 원본 경로를 `--src` 로 준다(기본: 작업 공간의
`downloads/icon-globe-ive-white.png`).

사용:
    python3 tools/make_app_icon.py --src downloads/icon-globe-ive-white.png
    python3 tools/make_app_icon.py --preview downloads           # 확인용 미리보기 1장
    python3 tools/make_app_icon.py --preview /tmp/icon-preview   # 크기별 PNG 묶음
"""
import argparse
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

SUBJECT_R_DP = 31.0   # 108dp 캔버스에서 실루엣 중심→가장 먼 점(링 끝)까지 = 지름 62dp (안전 영역 66dp)
LEGACY_RADIUS = 0.2237
WEBP_QUALITY = 92     # 고품질 — 1.0.119 PNG 와 눈으로 구분되지 않는다(앞면 PSNR 39~45dB)
WEBP_METHOD = 6       # 가장 느리고 가장 잘 압축하는 방식(도구는 한 번만 돌리므로 상관없다)
PAD = 288             # 캔버스가 원본보다 넓어도 매트 면이 이어지게 두는 여백(px)
DENSITIES = [("mdpi", 1.0), ("hdpi", 1.5), ("xhdpi", 2.0), ("xxhdpi", 3.0), ("xxxhdpi", 4.0)]
FONT = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.otf"


# ---------------------------------------------------------------- 원본 해석

def shapes(A):
    """원본에서 지구본(블루 글래스)과 링(샴페인 골드)을 색으로 가른다."""
    r, g, b = A[:, :, 0], A[:, :, 1], A[:, :, 2]
    blue = ((b - r) > 18) & (b > 110)          # 블루 글래스(밝은 하이라이트 포함)
    gold = ((r - b) > 22) & (r > 140)          # 샴페인 링
    return blue, gold


def _open(mask, n=3):
    """작은 잡티(1px 점)를 지운다 — 그림자 쪽 색 잡음이 실루엣에 섞이지 않게."""
    m = Image.fromarray((mask * 255).astype(np.uint8))
    m = m.filter(ImageFilter.MinFilter(n)).filter(ImageFilter.MaxFilter(n))
    return np.asarray(m) > 0


def fill_holes(mask):
    """실루엣 안쪽 구멍(지구본 위 흰 재생 삼각형·유리 하이라이트)을 메운다."""
    h, w = mask.shape
    im = Image.fromarray((mask * 255).astype(np.uint8))
    big = Image.new("L", (w + 4, h + 4), 0)
    big.paste(im, (2, 2))
    ImageDraw.floodfill(big, (0, 0), 128)       # 바깥(0)을 128 로 — 남은 255 는 모양 + 구멍
    return (np.asarray(big) != 128)[2:2 + h, 2:2 + w]


def dilate(mask, n):
    m = Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(n))
    return np.asarray(m) > 0


def erode(mask, n):
    m = Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(n))
    return np.asarray(m) > 0


# ---------------------------------------------------------------- 바탕(매트 세라믹)

def ceramic(A, shape, inner):
    """매트 세라믹 면의 기준 톤 — 대상 **바로 둘레**(모양 30~50px 바깥)의 타일 톤을 잡는다.
    그 면이 대상이 놓인 면이라, 앞면의 유리 가장자리·그림자가 이어 붙을 때 단차가 없다.
    원본 타일의 아래쪽 그늘·테두리(림)·바깥 그림자는 넣지 않는다: 런처가 원·스퀴클로 잘라
    쓰므로 아이콘 안에 네모 테두리가 보이면 안 되고, 가장자리가 검게 비어도 안 된다."""
    ring = dilate(shape, 101) & ~dilate(shape, 61) & inner
    if ring.sum() < 2000:                        # 모양이 커서 둘레가 잘렸으면 타일 가운데 톤으로
        ring = inner & ~dilate(shape, 121)
    return np.median(A[ring], axis=0).astype(np.float32)


def surface(tone, shape, pad, top=2.2, corner=1.4):
    """기준 톤에 위에서 비추는 빛만 아주 옅게 얹은 면(±3단계) — 캔버스 끝까지 같은 면이 이어진다.
    여백으로 나가도 값이 날아가지 않고 기울기가 0 으로 잦아든다(tanh)."""
    h, w = shape
    ys, xs = np.mgrid[-pad:h + pad, -pad:w + pad].astype(np.float32)
    v = np.tanh(((ys - (h - 1) / 2.0) / (h / 2.0)) / 0.85)
    u = np.tanh(((xs - (w - 1) / 2.0) / (w / 2.0)) / 0.85)
    shade = top * v + corner * (u * u + v * v) * 0.35
    return np.clip(tone[None, None, :] - shade[:, :, None], 0, 255)


# ---------------------------------------------------------------- 두 겹으로 나누기

class Icon:
    def __init__(self, src_path, subject_r_dp=SUBJECT_R_DP):
        A = np.asarray(Image.open(src_path).convert("RGB")).astype(np.float32)
        h, w = A.shape[:2]
        blue, gold = shapes(A)
        shape = fill_holes(_open(blue | gold))

        ys, xs = np.nonzero(shape)
        x0, x1, y0, y1 = int(xs.min()), int(xs.max()), int(ys.min()), int(ys.max())
        self.cx, self.cy = (x0 + x1) / 2.0, (y0 + y1) / 2.0
        self.box = (x0, x1, y0, y1)
        self.r_px = float(np.hypot(xs - self.cx, ys - self.cy).max())   # 링 양 끝까지
        bys, bxs = np.nonzero(blue)
        self.globe_px = float(max(bxs.max() - bxs.min(), bys.max() - bys.min()) + 1)

        self.dp_per_px = subject_r_dp / self.r_px
        self.half_px = 54.0 / self.dp_per_px        # 108dp 캔버스의 반 = 54dp

        # 바탕: 타일 안쪽이면서 모양에서 충분히 떨어진 픽셀만으로 조명면을 맞춘다
        inset = int(round(min(h, w) * 0.20))
        inner = np.zeros((h, w), bool)
        inner[inset:h - inset, inset:w - inset] = True
        keep = inner & ~dilate(shape, 121)
        self.tone = ceramic(A, shape, inner)
        Bfull = surface(self.tone, (h, w), PAD)
        B = Bfull[PAD:PAD + h, PAD:PAD + w]

        # 앞면 알파: ① 실루엣 안쪽은 1  ② 바깥은 조명면과의 차이만큼(그림자·반투명 가장자리)
        d = A - B
        limit = np.maximum(np.where(d > 0, 255.0 - B, B), 1.0)
        alpha = np.clip((np.abs(d) / limit).max(axis=2), 0, 1)
        alpha[np.abs(d).max(axis=2) < 1.2] = 0.0
        core = erode(shape, 5).astype(np.float32)                 # 단단한 속 — 구멍(재생 삼각형)도 포함
        core = np.asarray(Image.fromarray((core * 255).astype(np.uint8))
                          .filter(ImageFilter.GaussianBlur(1.0)), np.float32) / 255.0
        # 그림자는 대상에 붙어 있는 만큼만 — 멀리 퍼진 옅은 그들을 다 담으면 아이콘에 회색 구름이 남는다.
        # 가운데 기준 블러 값을 거리 대신으로 쓴다(대상 둘레 = 0.5, 48px 밖 = 0.16, 96px 밖 = 0.02).
        halo = np.asarray(Image.fromarray((shape * 255).astype(np.uint8))
                          .filter(ImageFilter.GaussianBlur(48)), np.float32) / 255.0
        fade = np.clip(halo / 0.5, 0, 1)
        alpha = np.maximum(core, alpha * fade)
        # 모양에서 먼 곳(타일 림·타일 그림자)은 지운다 — 바탕이 매트 면이므로 거기까지 담을 것이 없다
        allow = dilate(shape, 61).astype(np.float32)
        allow = np.asarray(Image.fromarray((allow * 255).astype(np.uint8))
                           .filter(ImageFilter.GaussianBlur(22)), np.float32) / 255.0
        alpha = alpha * allow
        # 안전 영역(지름 66dp) 밖으로는 어떤 알파도 나가지 않게 — 그림자 꼬리까지 안쪽에서 끝낸다
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        r_dp = np.hypot(xx - self.cx, yy - self.cy) * self.dp_per_px
        alpha = alpha * np.clip((33.0 - r_dp) / 1.4, 0, 1)

        with np.errstate(invalid="ignore", divide="ignore"):
            F = np.clip(B + d / np.maximum(alpha, 1e-6)[:, :, None], 0, 255)
        F[alpha == 0] = 0

        # 여백까지 — 앞면은 투명(0), 바탕은 이어진 매트 면
        fg = np.zeros((h + 2 * PAD, w + 2 * PAD, 4), np.uint8)
        fg[PAD:PAD + h, PAD:PAD + w, :3] = F.astype(np.uint8)
        fg[PAD:PAD + h, PAD:PAD + w, 3] = (alpha * 255).astype(np.uint8)
        self.fg = Image.fromarray(fg, "RGBA")
        self.bg = Image.fromarray(Bfull.astype(np.uint8), "RGB")
        self.B = B
        self.subject_r_dp = subject_r_dp

    # 108dp 캔버스(중심 = 실루엣 중심) → 원본 좌표
    def _affine(self, size):
        s = (self.half_px * 2) / size
        return (s, 0, self.cx - self.half_px + PAD,
                0, s, self.cy - self.half_px + PAD)

    def fg_at(self, size, ss=4):
        """알파 있는 층 — 반드시 미리 곱한(premultiplied) 상태로 줄이고, 다 줄인 뒤에 되돌린다.
        (알파가 거의 0 인 곳의 색은 B + d/α 라 값이 크게 튄다 — 미리 곱한 채로 줄이면
        그 색이 가장자리로 번지지 않는다.)"""
        S = size * ss
        arr = np.asarray(self.fg).astype(np.float32)
        al = arr[:, :, 3:4] / 255.0
        pre = Image.fromarray(np.dstack([arr[:, :, :3] * al, arr[:, :, 3]]).astype(np.uint8), "RGBA")
        out = pre.transform((S, S), Image.AFFINE, self._affine(S), resample=Image.BICUBIC)
        out = out.resize((size, size), Image.LANCZOS)
        big = np.asarray(out).astype(np.float32)
        a = big[:, :, 3:4] / 255.0
        rgb = np.where(a > 0, big[:, :, :3] / np.maximum(a, 1e-6), 0)
        return Image.fromarray(np.clip(np.dstack([rgb, big[:, :, 3]]), 0, 255).astype(np.uint8), "RGBA")

    def bg_at(self, size, ss=4):
        S = size * ss
        return self.bg.transform((S, S), Image.AFFINE, self._affine(S), resample=Image.BICUBIC) \
            .resize((size, size), Image.LANCZOS)

    def full_at(self, size):
        out = self.bg_at(size).convert("RGBA")
        out.alpha_composite(self.fg_at(size))
        return out

    def legacy_at(self, size):
        """레거시 아이콘 — 런처가 보는 가운데 72dp 만큼을 담아 크기를 맞춘다
        (108dp 캔버스를 그대로 넣으면 지구본이 작아 보인다)."""
        n = int(round(size * 108 / 72))
        base = self.bg_at(n).convert("RGBA")
        base.alpha_composite(self.fg_at(n))
        off = (n - size) // 2
        base = base.crop((off, off, off + size, off + size))
        m = Image.new("L", (size * 8, size * 8), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, size * 8 - 1, size * 8 - 1],
                                            radius=int(size * 8 * LEGACY_RADIUS), fill=255)
        base.putalpha(m.resize((size, size), Image.LANCZOS))
        return base


# ---------------------------------------------------------------- 런처 마스크

def masked(icon, size, shape):
    """런처가 잘라 보여 주는 모습 — 원 · 갤럭시 스퀴클 · 둥근 사각형."""
    base = icon.full_at(size)
    m = Image.new("L", (size * 4, size * 4), 0)
    d = ImageDraw.Draw(m)
    if shape == "circle":
        d.ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
    elif shape == "squircle":
        # 갤럭시(One UI) 아이콘 모양에 가까운 연속 곡률 사각형 — 모서리 반경 약 26%
        k = size * 4
        n, r = 240, 0.26
        path = []
        for i in range(n + 1):                       # 위쪽 오른 모서리
            t = (i / n) * (np.pi / 2)
            path.append((k - r * k + r * k * np.sin(t), r * k - r * k * np.cos(t)))
        for i in range(n + 1):                       # 오른쪽 아래 모서리
            t = (i / n) * (np.pi / 2)
            path.append((k - r * k + r * k * np.cos(t), k - r * k + r * k * np.sin(t)))
        for i in range(n + 1):                       # 왼쪽 아래
            t = (i / n) * (np.pi / 2)
            path.append((r * k - r * k * np.sin(t), k - r * k + r * k * np.cos(t)))
        for i in range(n + 1):                       # 왼쪽 위
            t = (i / n) * (np.pi / 2)
            path.append((r * k - r * k * np.cos(t), r * k - r * k * np.sin(t)))
        d.polygon(path, fill=255)
    elif shape == "rounded":
        d.rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=int(size * 4 * 0.18), fill=255)
    else:
        d.rectangle([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
    base.putalpha(m.resize((size, size), Image.LANCZOS))
    return base


# ---------------------------------------------------------------- 쓰기

def save_webp(im, path):
    """고품질 WebP 로 쓴다(알파가 있으면 WebP 가 알파 평면을 무손실로 따로 담는다)."""
    im.save(path, "WEBP", quality=WEBP_QUALITY, method=WEBP_METHOD)
    return os.path.getsize(path)


def write_resources(icon, res, preview=None):
    total, rows = 0, []
    for name, scale in DENSITIES:
        d = os.path.join(res, f"drawable-{name}")
        os.makedirs(d, exist_ok=True)
        n = int(round(108 * scale))
        b = save_webp(icon.bg_at(n), os.path.join(d, "ic_launcher_bg.webp"))
        f = save_webp(icon.fg_at(n), os.path.join(d, "ic_launcher_fg.webp"))
        _drop_stale(d, ("ic_launcher_bg.png", "ic_launcher_fg.png"))

        m = os.path.join(res, f"mipmap-{name}")
        os.makedirs(m, exist_ok=True)
        l = save_webp(icon.legacy_at(int(round(48 * scale))), os.path.join(m, "ic_launcher.webp"))
        _drop_stale(m, ("ic_launcher.png",))

        total += b + f + l
        rows.append((name, n, b, f, l))

    for name, n, b, f, l in rows:
        print("  %-6s %3dpx  bg %6.1fKB · fg %6.1fKB · mipmap %5.1fKB" % (name, n, b / 1024, f / 1024, l / 1024))
    print("아이콘 WebP 15장 합계 %.1fKB" % (total / 1024))

    if preview:
        write_preview(icon, preview)


def _drop_stale(d, names):
    """같은 이름의 예전 PNG 를 지운다 — 둘 다 있으면 리소스 이름이 겹쳐 빌드가 깨진다."""
    for n in names:
        p = os.path.join(d, n)
        if os.path.exists(p):
            os.remove(p)


def _font(size):
    try:
        return ImageFont.truetype(FONT, size)
    except OSError:
        return ImageFont.load_default()


def write_preview(icon, target, version="1.0.120"):
    """확인용 미리보기 한 장 — 원·갤럭시 스퀴클·둥근 사각형, 안전 영역 확인,
    홈 화면 크기별(48·64·96·144), 레거시(안드로이드 8.0 미만) 아이콘."""
    if target.lower().endswith(".png"):
        path = target
    else:
        os.makedirs(target, exist_ok=True)
        path = os.path.join(target, "mybrowser-icon-120-preview.png")

    W, H = 1320, 1080
    BG, INK, SUB, CARD = (238, 234, 228), (36, 34, 32), (126, 120, 112), (245, 242, 237)
    im = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(im)
    f_title, f_sub, f_lab, f_cap = _font(42), _font(21), _font(20), _font(16)

    d.text((64, 46), f"MyBrowser {version} 앱 아이콘", font=f_title, fill=INK)
    d.text((64, 106), "세라믹 화이트 + 블루 글래스 지구본 · 샴페인 링 — 원본 그림을 그대로 옮겼습니다",
           font=f_sub, fill=SUB)

    # ── 위: 런처 마스크 모양별 큰 그림
    big, top, gap = 296, 176, 42
    x = (W - (big * 3 + gap * 2)) // 2
    for shape, label in (("circle", "원 (픽셀 런처)"), ("squircle", "갤럭시 스퀴클"),
                         ("rounded", "둥근 사각형")):
        d.rounded_rectangle([x - 8, top - 8, x + big + 8, top + big + 8], radius=22, fill=CARD)
        tile = masked(icon, big * 2, shape).resize((big, big), Image.LANCZOS)
        im.paste(tile, (x, top), tile)
        tw = d.textlength(label, font=f_lab)
        d.text((x + (big - tw) / 2, top + big + 20), label, font=f_lab, fill=INK)
        x += big + gap

    # ── 아래: 안전 영역 · 홈 크기별 · 레거시
    y0 = top + big + 86
    d.line([64, y0 - 22, W - 64, y0 - 22], fill=(222, 217, 210), width=1)

    # ① 안전 영역: 108dp 캔버스를 가운데 72dp 원으로 잘라 보여 주고, 그 안의 66dp 안전 원을 겹친다
    d.text((64, y0), "안전 영역 확인", font=f_lab, fill=INK)
    chk = 232
    cut = icon.full_at(chk).resize((chk, chk), Image.LANCZOS)
    ss = 4                                   # 원을 크게 그려 줄여야 가장자리가 깨끗하다
    m72 = Image.new("L", (chk * ss, chk * ss), 0)
    r72 = chk * ss * 36 / 108                # 런처가 보여 주는 가운데 72dp (반지름 36dp)
    ImageDraw.Draw(m72).ellipse([chk * ss / 2 - r72, chk * ss / 2 - r72,
                                 chk * ss / 2 + r72, chk * ss / 2 + r72], fill=255)
    cut.putalpha(m72.resize((chk, chk), Image.LANCZOS))
    # 안전 영역(66dp) 밖 띠를 옅게 물들여 "여기까지는 잘려도 안전"을 한눈에 보이게
    band = Image.new("RGBA", (chk * ss, chk * ss), (0, 0, 0, 0))
    bd = ImageDraw.Draw(band)
    r66 = chk * ss * 33 / 108
    bd.ellipse([chk * ss / 2 - r66, chk * ss / 2 - r66, chk * ss / 2 + r66, chk * ss / 2 + r66],
               fill=(44, 110, 236, 78))
    bd.ellipse([chk * ss / 2 - r72, chk * ss / 2 - r72, chk * ss / 2 + r72, chk * ss / 2 + r72],
               outline=(44, 110, 236, 200), width=ss)
    bd.ellipse([chk * ss / 2 - r66, chk * ss / 2 - r66, chk * ss / 2 + r66, chk * ss / 2 + r66],
               outline=(44, 110, 236, 235), width=ss)
    cut.alpha_composite(band.resize((chk, chk), Image.LANCZOS))
    im.paste(cut, (64, y0 + 40), cut)
    d.text((64, y0 + 40 + chk + 12), "흰 원 = 보이는 72dp", font=f_cap, fill=SUB)
    d.text((64, y0 + 40 + chk + 34), "옅은 파란 띠 = 66dp 안전 영역 밖", font=f_cap, fill=SUB)
    d.text((64, y0 + 40 + chk + 56), "링 양 끝이 띠 안쪽에 있습니다", font=f_cap, fill=SUB)

    # ② 홈 화면 크기별 — 아래를 맞춰 놓고 크기 이름을 그 아래에
    hx = 350
    d.text((hx, y0), "홈 화면 크기별 (갤럭시 스퀴클)", font=f_lab, fill=INK)
    base_y = y0 + 40 + chk
    xx = hx
    for s in (48, 64, 96, 144):
        t = masked(icon, s * 4, "squircle").resize((s, s), Image.LANCZOS)
        im.paste(t, (xx, base_y - s), t)
        d.text((xx, base_y + 10), f"{s}px", font=f_cap, fill=SUB)
        xx += max(s, 56) + 26

    # ③ 레거시(안드로이드 8.0 미만 · 둥근 사각형 48dp)
    lx = 1130
    d.text((lx, y0), "레거시", font=f_lab, fill=INK)
    t = icon.legacy_at(192).resize((96, 96), Image.LANCZOS)
    im.paste(t, (lx + 20, base_y - 96), t)
    d.text((lx + 8, base_y + 10), "48dp (2배)", font=f_cap, fill=SUB)

    d.text((64, H - 56),
           "drawable-*/ic_launcher_bg·fg.webp = 108dp · mipmap-*/ic_launcher.webp = 48dp — tools/make_app_icon.py 로 다시 만듭니다",
           font=f_cap, fill=SUB)
    d.text((64, H - 34),
           "1.0.120: 그림은 그대로, PNG 15장 → WebP(quality 92)로 저장 — 아이콘 용량이 약 4분의 1로",
           font=f_cap, fill=SUB)

    im.save(path, optimize=True)
    print("미리보기:", path)
    return path


def main():
    here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=os.path.join(here, "..", "..", "downloads",
                                                  "icon-globe-ive-white.png"))
    ap.add_argument("--res", default=os.path.join(here, "app/src/main/res"))
    ap.add_argument("--preview", default=None, help="미리보기 PNG 경로(.png) 또는 폴더")
    ap.add_argument("--only-preview", action="store_true", help="리소스는 쓰지 않고 미리보기만")
    args = ap.parse_args()

    if not os.path.exists(args.src):
        raise SystemExit(f"원본 그림이 없습니다: {args.src} (--src 로 경로를 주세요)")

    icon = Icon(args.src)
    print("지구본 %.0fpx · 링까지 지름 %.0fpx · 반지름 %.0fpx" %
          (icon.globe_px, icon.r_px * 2, icon.r_px),
          "→ 지구본 %.1fdp · 링 %.1fdp (108dp 캔버스)" %
          (icon.globe_px * icon.dp_per_px, icon.r_px * 2 * icon.dp_per_px))
    print("중심", (round(icon.cx, 1), round(icon.cy, 1)), "· 캔버스 108dp =", round(icon.half_px * 2), "px")
    print("세라믹 면 색", np.round(icon.B.mean(axis=(0, 1)), 1),
          "· 범위", np.round(icon.B.reshape(-1, 3).min(0), 1), np.round(icon.B.reshape(-1, 3).max(0), 1))
    if args.only_preview:
        write_preview(icon, args.preview or "/tmp/icon-preview.png")
        return
    write_resources(icon, args.res, args.preview)
    print("아이콘 리소스를 썼습니다:", args.res)


if __name__ == "__main__":
    main()
