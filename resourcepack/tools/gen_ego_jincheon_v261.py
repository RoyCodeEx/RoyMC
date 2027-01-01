#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""진천(ego_jincheon_01) v2.6.1 리셰이프 생성기 — t0 길쭉 대검 리셰이프 + 클린 t1/t2.

- 입력: v2.6.0(커밋 d0f544c) 시점의 `resourcepack/assets/roymc/textures/item/ego/ego_jincheon_01.png`
        (기본값은 `git show d0f544c:...` 로 읽습니다. `--source <png>` 로 직접 지정 가능)
- 출력: 같은 폴더의 `ego_jincheon_01.png` · `ego_jincheon_01_t1.png` · `ego_jincheon_01_t2.png`
- 원칙:
  * 폭(v = x+y 밴드 109..144) 유지 · 칼날 길이 +20% (옛 150u → 180u) · 128×128 대각선 끝까지 꽉 채움
  * 손잡이+가드 픽셀은 (-4,+7) 이동(Δu -11 · Δv +3) · 직선 칼날은 옛 u -44..93 → 새 u -55..88 (k≈1.058)
  * 팁은 옛 팁 삼각형 A(93,107) B(93,139) C(107,139) 를 새 삼각형 A'(88,110) B'(88,144) P'(125,127) 로 아핀 매핑
  * t1/t2 는 t0 실루엣 완전 동일(추가 픽셀 0px) · 알파 0/255 이진화(반투명 0%) · 내부 코어 발광 + 1px 속성색 림
- 재실행 시 바이트 동일을 확인했습니다(2027-01-01).
"""
from __future__ import annotations

import argparse
import os
import subprocess
import sys

import numpy as np
from PIL import Image

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
REL_TEX = "resourcepack/assets/roymc/textures/item/ego/ego_jincheon_01.png"
SOURCE_COMMIT = "d0f544c"

# ---- 리셰이프 파라미터 (v2.6.1 확정) ----
DX, DY = -4, 7
DU, DV = DX - DY, DX + DY          # Δu=-11 · Δv=+3
U_BASE_OLD = -44                   # 옛 칼날 시작 u (가드 끝)
OLD_TIP_U = 93                     # 옛 팁 삼각형 시작 u
U_TAPER = 88                       # 새 팁 삼각형 시작 u (칼날 -55..125 = 180u = 옛 150u × 1.2)
U_APEX, V_APEX = 125, 127          # 새 팁 정점 (pixel 126,1)
V_LO_NEW, V_HI_NEW = 109, 144      # 새 칼날 밴드 (옛 106..141 + 3)

# ---- t1/t2 클린 파이프라인 (진천 설정 · v2.6.1) ----
CFG = {
    "tint_hue": 0.58,
    "tint1": (0.35, 0.55), "tint2": (0.35, 0.55),
    "gamma1": 0.80, "gamma2": 0.66,
    "target1": 88.0, "target2": 106.0,
    "sat1": 1.45, "sat2": 1.70,
    "core1": "#D8EAFA", "core2": "#F4FAFF",
    "core1_p": (82, 99, 0.50), "core2_p": (88, 99.5, 0.60),
    "rim1": "#A9CDEB", "rim2": "#C8E2FF",
    "rim1_w": 0.42, "rim2_w": 0.70,
    "bloom1": 0.20, "bloom2": 0.40,
    "line1": (0.50, 0.95, 0.34, "#CFE6FA"), "line2": (0.38, 0.90, 0.72, "#D8EEFF"),
}


def luma(rgb):
    return 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]


def hexc(s):
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) / 255.0 for i in (0, 2, 4)], dtype=np.float64)


def rgb_to_hsv(rgb):
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    mx = rgb.max(-1)
    mn = rgb.min(-1)
    d = mx - mn
    h = np.zeros_like(mx)
    m = d > 1e-9
    rm = m & (mx == r)
    gm = m & (mx == g) & ~rm
    bm = m & ~rm & ~gm
    h[rm] = ((g[rm] - b[rm]) / d[rm]) % 6.0
    h[gm] = (b[gm] - r[gm]) / d[gm] + 2.0
    h[bm] = (r[bm] - g[bm]) / d[bm] + 4.0
    h = h / 6.0
    s = np.where(mx > 1e-9, d / np.maximum(mx, 1e-9), 0.0)
    return h, s, mx


def hsv_to_rgb(h, s, v):
    h6 = (h % 1.0) * 6.0
    i = np.floor(h6).astype(int) % 6
    f = h6 - np.floor(h6)
    p = v * (1.0 - s)
    q = v * (1.0 - f * s)
    t = v * (1.0 - (1.0 - f) * s)
    out = np.zeros(h.shape + (3,), dtype=np.float64)
    table = [(0, v, t, p), (1, q, v, p), (2, p, v, t), (3, p, q, v), (4, t, p, v), (5, v, p, q)]
    for idx, cr, cg, cb in table:
        c = i == idx
        out[c, 0] = cr[c]
        out[c, 1] = cg[c]
        out[c, 2] = cb[c]
    return out


def shift(mask, dy, dx, fill=False):
    H, W = mask.shape
    out = np.full_like(mask, fill)
    ys0, ys1 = max(0, dy), min(H, H + dy)
    xs0, xs1 = max(0, dx), min(W, W + dx)
    yd0, yd1 = max(0, -dy), min(H, H - dy)
    xd0, xd1 = max(0, -dx), min(W, W - dx)
    out[ys0:ys1, xs0:xs1] = mask[yd0:yd1, xd0:xd1]
    return out


def dilate(mask, n=1, conn8=True):
    m = mask.copy()
    offs = [(-1, 0), (1, 0), (0, -1), (0, 1)]
    if conn8:
        offs += [(-1, -1), (-1, 1), (1, -1), (1, 1)]
    for _ in range(n):
        acc = m.copy()
        for dy, dx in offs:
            acc |= shift(m, dy, dx, False)
        m = acc
    return m


def erode(mask, n=1, conn8=True):
    return ~dilate(~mask, n, conn8)


def gaussian3(arr, mask):
    k = np.array([[1, 2, 1], [2, 4, 2], [1, 2, 1]], dtype=np.float64)
    num = np.zeros_like(arr)
    den = np.zeros_like(arr)
    am = arr * mask
    mk = mask.astype(np.float64)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            w = k[dy + 1, dx + 1]
            num += w * shift(am, dy, dx, 0.0)
            den += w * shift(mk, dy, dx, 0.0)
    return num / np.maximum(den, 1e-9)


def depth_map(mask):
    depth = np.zeros(mask.shape, dtype=np.int32)
    cur = mask.copy()
    d = 0
    while cur.any():
        d += 1
        depth[cur] = d
        cur = erode(cur, 1, conn8=True)
    return depth


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / max(e1 - e0, 1e-9), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


# ------------------------------------------------------------------ 1) t0 리셰이프
def reshape_t0(src_path):
    a = np.array(Image.open(src_path).convert("RGBA")).astype(np.int32)
    H, W = a.shape[:2]
    mask = a[..., 3] >= 128
    out = np.zeros((H, W, 4), dtype=np.int32)
    k = (U_TAPER - (U_BASE_OLD + DU)) / (OLD_TIP_U - U_BASE_OLD)

    def sample_old(u_s, v_s, rad=2):
        x0 = int(round((u_s + v_s) / 2.0))
        y0 = int(round((v_s - u_s) / 2.0))
        if 0 <= x0 < W and 0 <= y0 < H and mask[y0, x0]:
            return a[y0, x0]
        best, bd = None, 1e9
        for dy in range(-rad, rad + 1):
            for dx in range(-rad, rad + 1):
                y, x = y0 + dy, x0 + dx
                if 0 <= x < W and 0 <= y < H and mask[y, x]:
                    d = dx * dx + dy * dy
                    if d < bd:
                        bd, best = d, a[y, x]
        return best

    # (1) 손잡이 + 가드 픽셀 이동
    ys, xs = np.where(mask)
    for y, x in zip(ys, xs):
        if x - y < U_BASE_OLD:
            nx, ny = x + DX, y + DY
            if 0 <= nx < W and 0 <= ny < H:
                out[ny, nx] = a[y, x]

    u_start = U_BASE_OLD + DU
    for y in range(H):
        for x in range(W):
            u, v = x - y, x + y
            if u_start <= u <= U_TAPER:
                # (2) 직선 칼날 — u 축 스트레치 + v 밴드 유지
                if not (V_LO_NEW <= v <= V_HI_NEW):
                    continue
                u_s = U_BASE_OLD + (u - u_start) / k
                c = sample_old(u_s, v - DV)
                if c is not None:
                    out[y, x] = c
            elif U_TAPER < u <= U_APEX:
                # (3) 팁 삼각형 — 옛 팁 텍스처 아핀 매핑
                t = (u - U_TAPER) / float(U_APEX - U_TAPER)
                vlo = 110 + 17 * t
                vhi = 144 - 17 * t
                if not (vlo - 0.5 <= v <= vhi + 0.5):
                    continue
                s = min(max((v - 110 - 17 * t) / 34.0, 0.0), 1.0)
                u_s = 93 + 14 * t
                v_s = 107 + 32 * t + 32 * s
                c = sample_old(u_s, v_s, rad=3)
                if c is not None:
                    out[y, x] = c
                out[y, x, 3] = 255
    out[..., 3] = np.where(out[..., 3] >= 128, 255, 0)
    return out.astype(np.uint8)


# ------------------------------------------------------------------ 2) t1/t2 클린 파이프라인
def apply_pipeline(t0, level, gain):
    mask = t0[..., 3] > 0.5
    rgb = t0[..., :3].copy()
    H, W = mask.shape

    lum0 = luma(rgb)
    gamma = CFG[f"gamma{level}"]
    lum1 = np.clip((np.clip(lum0, 0, 1) ** gamma) * gain, 0.0, 1.0)
    ratio = np.where(lum0 > 1e-4, lum1 / np.maximum(lum0, 1e-4), 0.0)
    rgb1 = np.clip(rgb * ratio[..., None], 0.0, 1.0)

    h, s, v = rgb_to_hsv(rgb1)
    spread, tw = CFG[f"tint{level}"]
    low_w = tw * (1.0 - smoothstep(0.06, spread, s))
    dh = ((CFG["tint_hue"] - h + 0.5) % 1.0) - 0.5
    h2 = (h + dh * low_w) % 1.0
    s2 = np.clip(s * CFG[f"sat{level}"] + low_w * 0.55, 0.0, 1.0)
    rgb2 = hsv_to_rgb(h2, s2, v)

    lum2 = luma(rgb2)
    b = gaussian3(lum2, mask.astype(np.float64))
    lift = np.clip(b - lum2, 0.0, 1.0) * CFG[f"bloom{level}"]
    tint_core = hexc(CFG[f"core{level}"])
    rgb2 = np.clip(rgb2 + lift[..., None] * (0.35 + 0.65 * tint_core[None, None, :]), 0.0, 1.0)

    lum3 = luma(rgb2)
    ml = lum3[mask]
    p_lo, p_hi, cw = CFG[f"core{level}_p"]
    lo = np.percentile(ml, p_lo)
    hi = max(np.percentile(ml, p_hi), lo + 0.05)
    w_core = smoothstep(lo, hi, lum3) * cw
    rgb2 = rgb2 * (1.0 - w_core[..., None]) + tint_core[None, None, :] * w_core[..., None]

    dlo_f, dhi_f, lw, lcol = CFG[f"line{level}"]
    if lw > 0:
        dep = depth_map(mask)
        dmax = float(dep.max())
        w_line = smoothstep(dlo_f * dmax, dhi_f * dmax, dep.astype(np.float64)) * lw
        lc = hexc(lcol)
        rgb2 = rgb2 * (1.0 - w_line[..., None]) + lc[None, None, :] * w_line[..., None]

    edge = mask & ~erode(mask, 1, conn8=True)
    rim = hexc(CFG[f"rim{level}"])
    rw = CFG[f"rim{level}_w"]
    rgb2[edge] = rgb2[edge] * (1.0 - rw) + rim[None, :] * rw

    if level == 2:
        band2 = mask & ~erode(mask, 2, conn8=True) & ~edge
        rgb2[band2] = rgb2[band2] * 0.82 + rim[None, :] * 0.18

    out = np.zeros((H, W, 4), dtype=np.float64)
    out[..., :3] = np.clip(rgb2, 0.0, 1.0)
    out[..., 3] = np.where(mask, 1.0, 0.0)
    return out, mask


def make_tier(t0, level):
    target = CFG[f"target{level}"]
    lo, hi = 0.15, 2.60
    best = None
    for _ in range(24):
        mid = (lo + hi) / 2.0
        out, mask = apply_pipeline(t0, level, mid)
        mean = float(luma(out[..., :3])[mask].mean() * 255.0)
        best = out
        if abs(mean - target) < 0.05:
            break
        if mean < target:
            lo = mid
        else:
            hi = mid
    return best


def load_source(source_arg):
    if source_arg:
        return source_arg
    tmp = os.path.join("/tmp", "ego_jincheon_v260_src.png")
    data = subprocess.check_output(["git", "-C", REPO_ROOT, "show", f"{SOURCE_COMMIT}:{REL_TEX}"])
    with open(tmp, "wb") as f:
        f.write(data)
    return tmp


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--source", help="v2.6.0 ego_jincheon_01.png 경로 (미지정 시 git show d0f544c)")
    ap.add_argument("--out-dir", default=os.path.join(REPO_ROOT, os.path.dirname(REL_TEX)))
    args = ap.parse_args()

    src = load_source(args.source)
    t0u8 = reshape_t0(src)
    os.makedirs(args.out_dir, exist_ok=True)
    Image.fromarray(t0u8, "RGBA").save(os.path.join(args.out_dir, "ego_jincheon_01.png"))
    t0 = t0u8.astype(np.float64) / 255.0
    for lv in (1, 2):
        out = make_tier(t0, lv)
        arr = (np.clip(out, 0.0, 1.0) * 255.0 + 0.5).astype(np.uint8)
        Image.fromarray(arr, "RGBA").save(os.path.join(args.out_dir, f"ego_jincheon_01_t{lv}.png"))
    print("generated jincheon v2.6.1 into", args.out_dir)


if __name__ == "__main__":
    main()
