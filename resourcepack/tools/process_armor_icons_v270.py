#!/usr/bin/env python3
"""v2.7.0 전설 방어구 인벤 아이콘 16장 후처리 — `images` 생성 원본(크로마 그린 #00FF00) -> 64x64 RGBA 게임 아이콘.

사용법:
    python3 resourcepack/tools/process_armor_icons_v270.py <raw_dir> [아이콘 출력 폴더=resourcepack/.../textures/item/armor]

  raw_dir 에는 `{set}_{slot}_raw.png` 16장(1024px 전후, 크로마 그린 배경)이 있어야 합니다.
  (생성 프롬프트는 같은 폴더의 armor_icons_v270_prompts.md 참고 — 원본 생성 이미지는 AI 출력이라 저장소에 넣지 않음)

처리:
- 크로마 그린(#00FF00) 배경 제거 (소프트 알파 → 프리멀티플라이드 LANCZOS 리샘플 → 알파 이진화)
- 그린 오염 제거 (G <= max(R,B))
- 실루엣 정리: 최대 연결 성분 유지(부츠는 2개) · 좌우 대칭(미러 OR) · 내부 구멍 0 (구멍은 이웃 색으로 메움) · 중심 x 31.5
- 64x64 RGBA · alpha 0/255(반투명 0%) · bbox 44~60 · 평균 휘도 >= 72 (부족 시 감마 보정)
"""
from __future__ import annotations

import os
import sys
from collections import deque

import numpy as np
from PIL import Image

RAW = os.environ.get("ARMOR_RAW_DIR", "/workspace/tmp/armor_v270/gen")
OUT = os.environ.get("ARMOR_ICON_OUT", os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                                                    "assets", "roymc", "textures", "item", "armor"))
os.makedirs(OUT, exist_ok=True)

SETS = ["flame", "earth", "storm", "frost"]
SLOTS = ["helmet", "chestplate", "leggings", "boots"]
SIZE = 64
TARGET_MAX = 56.0      # 목표 최대 변 (허용 44~60, 여유 포함)
MIN_DIM = 46           # 최소 변 목표
MAX_DIM = 58


def components(mask):
    """8-방향 연결 성분 — (size, pixels) 내림차순."""
    h, w = mask.shape
    seen = np.zeros_like(mask, dtype=bool)
    out = []
    for y in range(h):
        for x in range(w):
            if mask[y, x] and not seen[y, x]:
                q = deque([(y, x)])
                seen[y, x] = True
                pix = []
                while q:
                    cy, cx = q.popleft()
                    pix.append((cy, cx))
                    for dy in (-1, 0, 1):
                        for dx in (-1, 0, 1):
                            ny, nx = cy + dy, cx + dx
                            if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                                seen[ny, nx] = True
                                q.append((ny, nx))
                out.append((len(pix), pix))
    out.sort(key=lambda t: -t[0])
    return out


def fill_holes(mask):
    """테두리에서 연결되지 않는 비마스크 픽셀(내부 구멍)을 True 로 채운 새 마스크."""
    h, w = mask.shape
    outside = np.zeros_like(mask, dtype=bool)
    q = deque()
    for x in range(w):
        for y in (0, h - 1):
            if not mask[y, x] and not outside[y, x]:
                outside[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not mask[y, x] and not outside[y, x]:
                outside[y, x] = True
                q.append((y, x))
    while q:
        cy, cx = q.popleft()
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not mask[ny, nx] and not outside[ny, nx]:
                outside[ny, nx] = True
                q.append((ny, nx))
    holes = (~mask) & (~outside)
    return mask | holes, holes


def inpaint(rgb, known):
    """known=False 픽셀을 이웃 known RGB 평균으로 반복 확장해 메움."""
    rgb = rgb.copy()
    known = known.copy()
    h, w = known.shape
    for _ in range(200):
        if known.all():
            break
        new_rgb = rgb.copy()
        new_known = known.copy()
        ys, xs = np.where(~known)
        changed = False
        for y, x in zip(ys, xs):
            acc = np.zeros(3)
            n = 0
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
                ny, nx = y + dy, x + dx
                if 0 <= ny < h and 0 <= nx < w and known[ny, nx]:
                    acc += rgb[ny, nx]
                    n += 1
            if n:
                new_rgb[y, x] = acc / n
                new_known[y, x] = True
                changed = True
        rgb, known = new_rgb, new_known
        if not changed:
            break
    return rgb


def process(name):
    raw_path = os.path.join(RAW, name + "_raw.png")
    im = np.array(Image.open(raw_path).convert("RGB")).astype(np.float64)
    r, g, b = im[..., 0], im[..., 1], im[..., 2]
    score = g - np.maximum(r, b)
    # 소프트 알파: score<=25 완전 불투명, >=85 완전 투명
    a = 1.0 - np.clip((score - 25.0) / 60.0, 0.0, 1.0)
    # 노이즈 스펙: 아주 약한 알파(<0.08)는 0
    a[a < 0.08] = 0.0
    amask = a > 0.5
    comps = components(amask)
    # 원본에서 너무 작은 부스러기 제거 (최대 성분의 3% 미만)
    keep = np.zeros_like(amask)
    big = comps[0][0]
    for sz, pix in comps:
        if sz >= big * 0.03:
            for y, x in pix:
                keep[y, x] = True
    amask = keep
    ys, xs = np.where(amask)
    y0, y1, x0, x1 = ys.min(), ys.max(), xs.min(), xs.max()
    # 크롭 (1px 여유)
    y0 = max(0, y0 - 1); x0 = max(0, x0 - 1)
    y1 = min(im.shape[0] - 1, y1 + 1); x1 = min(im.shape[1] - 1, x1 + 1)
    rgb = im[y0:y1 + 1, x0:x1 + 1]
    a = a[y0:y1 + 1, x0:x1 + 1]
    h0, w0 = a.shape
    ar = w0 / h0

    # 목표 크기: 최대 변 TARGET_MAX, 최소 변 MIN_DIM 이상이 되도록 (비율 왜곡 최소)
    s = TARGET_MAX / max(w0, h0)
    tw, th = w0 * s, h0 * s
    if tw < MIN_DIM:
        tw = MIN_DIM; th = MIN_DIM / ar
    if th < MIN_DIM:
        th = MIN_DIM; tw = MIN_DIM * ar
    if tw > MAX_DIM:
        tw = MAX_DIM; th = MAX_DIM / ar
    if th > MAX_DIM:
        th = MAX_DIM; tw = MAX_DIM * ar
    tw, th = int(round(tw)), int(round(th))

    # 프리멀티플라이드 리샘플
    prem = rgb * a[..., None]
    chans = []
    for c in range(3):
        pim = Image.fromarray(prem[..., c].astype(np.float32), mode="F").resize((tw, th), Image.LANCZOS)
        chans.append(np.array(pim).astype(np.float64))
    aim = Image.fromarray(a.astype(np.float32), mode="F").resize((tw, th), Image.LANCZOS)
    al = np.array(aim).astype(np.float64)
    al = np.clip(al, 0.0, 1.0)
    al[al < 0.05] = 0.0
    small_rgb = np.zeros((th, tw, 3))
    nz = al > 0.03
    for c in range(3):
        small_rgb[..., c][nz] = chans[c][nz] / al[nz]
    small_rgb = np.clip(small_rgb, 0, 255)
    # 크로마 그린 오염 제거: 원래 팔레트(흑철·황금·네이비·사파이어·시안)에는 G가 max(R,B)보다 높은 색이 없다
    gg = small_rgb[..., 1]
    cap = np.maximum(small_rgb[..., 0], small_rgb[..., 2])
    small_rgb[..., 1] = np.minimum(gg, cap)
    mask = al >= 0.5

    # 64x64 캔버스 중앙 배치 (중심 31.5)
    canvas = np.zeros((SIZE, SIZE, 3))
    cmask = np.zeros((SIZE, SIZE), bool)
    left = int(round(31.5 - (tw - 1) / 2.0))
    top = int(round(31.5 - (th - 1) / 2.0))
    if left < 0 or top < 0 or left + tw > SIZE or top + th > SIZE:
        # 넘치면 안쪽으로 당김
        left = max(0, min(SIZE - tw, left))
        top = max(0, min(SIZE - th, top))
    canvas[top:top + th, left:left + tw] = small_rgb
    cmask[top:top + th, left:left + tw] = mask

    is_boots = name.endswith("_boots")
    max_comps = 2 if is_boots else 1

    # 실루엣 정리 반복: 대칭(미러 OR) -> 성분 정리 -> 구멍 채움
    for _ in range(6):
        cmask = cmask | cmask[:, ::-1]
        comps = components(cmask)
        newmask = np.zeros_like(cmask)
        kept = 0
        for sz, pix in comps:
            if kept >= max_comps:
                break
            if kept == 0 or sz >= 18:
                for y, x in pix:
                    newmask[y, x] = True
                kept += 1
        if kept == 0:
            raise RuntimeError(f"{name}: empty mask")
        cmask = newmask
        cmask, _ = fill_holes(cmask)
        cmask = cmask | cmask[:, ::-1]
        comps2 = components(cmask)
        if len(comps2) <= max_comps and not fill_holes(cmask)[1].any():
            break
    # 최종: 대칭 재확인
    cmask = cmask | cmask[:, ::-1]
    cmask, holes = fill_holes(cmask)

    # RGB: 실루엣(cm) 안이지만 원본 유효 색이 없는 픽셀(미러 추가분·구멍)은 이웃 색으로 인페인트
    placed_valid = np.zeros((SIZE, SIZE), bool)
    placed_valid[top:top + th, left:left + tw] = (al > 0.05)
    known = cmask & placed_valid & (canvas.sum(axis=2) > 0)
    rgb64 = inpaint(canvas, known)
    rgb64 = np.where(cmask[..., None], rgb64, 0.0)

    # 평균 휘도 보정 (>= 74 목표)
    lum = 0.2126 * rgb64[..., 0] + 0.7152 * rgb64[..., 1] + 0.0722 * rgb64[..., 2]
    mean_lum = float(lum[cmask].mean())
    if mean_lum < 76.0:
        # 감마 곡선으로 밝게 (색조 유지)
        lo, hi = 0.30, 1.0
        for _ in range(30):
            mid = (lo + hi) / 2
            adj = 255.0 * np.power(np.clip(rgb64 / 255.0, 0, 1), mid)
            l2 = 0.2126 * adj[..., 0] + 0.7152 * adj[..., 1] + 0.0722 * adj[..., 2]
            if float(l2[cmask].mean()) < 78.0:
                hi = mid
            else:
                lo = mid
        gamma = (lo + hi) / 2
        rgb64 = 255.0 * np.power(np.clip(rgb64 / 255.0, 0, 1), gamma)
        gam = round(gamma, 3)
    else:
        gam = 1.0

    out = np.zeros((SIZE, SIZE, 4), np.uint8)
    out[..., :3] = np.clip(np.round(rgb64), 0, 255).astype(np.uint8)
    out[..., 3] = np.where(cmask, 255, 0)
    out[~cmask, :3] = 0
    Image.fromarray(out, "RGBA").save(os.path.join(OUT, name + ".png"))
    ys, xs = np.where(cmask)
    return dict(name=name, bw=int(xs.max() - xs.min() + 1), bh=int(ys.max() - ys.min() + 1),
                cx=float((xs.min() + xs.max()) / 2), gamma=gam, ncomp=len(components(cmask)))


if __name__ == "__main__":
    args = sys.argv[1:]
    if args:
        RAW = os.path.abspath(args[0])
    if len(args) > 1:
        OUT = os.path.abspath(args[1])
    os.makedirs(OUT, exist_ok=True)
    for n in [f"{s}_{sl}" for s in SETS for sl in SLOTS]:
        if not os.path.exists(os.path.join(RAW, n + "_raw.png")):
            print("SKIP(원본 없음)", n)
            continue
        print(process(n))
