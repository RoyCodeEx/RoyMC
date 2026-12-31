#!/usr/bin/env python3
"""기존 에고 무기 4종(적염도·천뢰부·빙월궁·진천) PNG 21장 — 알파 이진화(반투명 0%) 일괄 정리 (v2.4.2).

배경:
  v2.4.1 의 `갓이터` 3장은 알파가 0/255 로 완전히 이진화(반투명 0%)돼 있어
  인게임 `item/generated` 컷아웃 렌더링에서도 단단하고 선명하게 보인다.
  반면 기존 4종 21장은 알파가 0~254 로 넓게 퍼진(가장자리 안티앨리어싱/글로우) PNG 라
  반투명 픽셀이 회색 배경·손에 든 상태에서 비쳐 '종이처럼 얇게' 보였다.

처리(디자인·색상·RGB 값은 절대 건드리지 않고 알파만 0/255 로 이진화):
  1) `alpha >= 80` → 255, `alpha < 80` → 0  (RGB 는 원본 그대로 보존)
  2) 떨어져 나온 1px 잡티(연결 성분 크기 1px) 제거
     - 예외: `ego_jincheon_01_t2` 상단 테두리(y 3~4, x 42~54)의 22px 가로 조각은
       회전 보정 잔재(칼 본체와 무관한 테두리 부스러기)라 함께 제거
     - 불꽃 파편·전기 스파크(2px 이상)는 디자인이므로 유지
  3) 미세한 내부 구멍(<= 20px) 메움 — 구멍 픽셀의 원래 RGB(어두운 리벳 색)를 살리고 alpha=255.
     빙월궁 t0/pulling 의 200~380px 큰 구멍은 활시위와 활대 사이의 '의도된 빈 공간'이라 메우지 않음.
  4) 그 외 파일(갓이터 3장·강화재료 4종·보스 왕관/투구 4종·금고 PNG)은 건드리지 않는다.

사용법:
    python3 resourcepack/tools/binarize_ego_alpha.py [리소스팩 루트]
    (기본값: 이 스크립트 기준 `resourcepack/` 루트 — 재실행 시 바이트 동일)
"""
from __future__ import annotations

import os
import sys
from collections import deque

import numpy as np
from PIL import Image

TARGETS = [
    "ego_sword_01", "ego_sword_01_t1", "ego_sword_01_t2",
    "ego_thunder_axe_01", "ego_thunder_axe_01_t1", "ego_thunder_axe_01_t2",
    "ego_frost_bow_01", "ego_frost_bow_01_t1", "ego_frost_bow_01_t2",
    "ego_frost_bow_01_pulling_0", "ego_frost_bow_01_pulling_1", "ego_frost_bow_01_pulling_2",
    "ego_frost_bow_01_t1_pulling_0", "ego_frost_bow_01_t1_pulling_1", "ego_frost_bow_01_t1_pulling_2",
    "ego_frost_bow_01_t2_pulling_0", "ego_frost_bow_01_t2_pulling_1", "ego_frost_bow_01_t2_pulling_2",
    "ego_jincheon_01", "ego_jincheon_01_t1", "ego_jincheon_01_t2",
]
ALPHA_THRESHOLD = 80      # 이 이상 → 255, 미만 → 0
SPECK_MAX_PX = 1          # 이 크기 이하의 떨어진 성분은 잡티로 제거
HOLE_FILL_MAX_PX = 20     # 이 크기 이하의 실루엣 내부 구멍은 메움
# jincheon_t2 상단 테두리 잔재(칼 본체와 떨어진 22px 가로 조각) 전용 예외
EXTRA_STRAY = {"ego_jincheon_01_t2": {"size": 22, "max_y": 4}}


def components(mask):
    """8-방향 connected components — 픽셀 좌표 목록 리스트(큰 것부터)."""
    h, w = mask.shape
    seen = np.zeros_like(mask, dtype=bool)
    out = []
    for y in range(h):
        for x in range(w):
            if mask[y, x] and not seen[y, x]:
                q = deque([(y, x)])
                seen[y, x] = True
                pts = []
                while q:
                    cy, cx = q.popleft()
                    pts.append((cy, cx))
                    for dy in (-1, 0, 1):
                        for dx in (-1, 0, 1):
                            ny, nx = cy + dy, cx + dx
                            if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                                seen[ny, nx] = True
                                q.append((ny, nx))
                out.append(pts)
    out.sort(key=len, reverse=True)
    return out


def interior_holes(mask):
    """실루엣 내부에 갇힌 투명 픽셀 성분(4-방향 flood fill 로 바깥과 분리)."""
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
    return components((~mask) & (~outside))


def nearest_rgb(a, mask, y, x):
    """원본 RGB 가 없는(alpha=0) 구멍 픽셀용 — 가장 가까운 불투명 픽셀 색 복사."""
    h, w, _ = a.shape
    for r in range(1, 8):
        for dy in range(-r, r + 1):
            for dx in range(-r, r + 1):
                ny, nx = y + dy, x + dx
                if 0 <= ny < h and 0 <= nx < w and mask[ny, nx]:
                    return a[ny, nx, :3].copy()
    return a[y, x, :3].copy()


def process(path, name, log=None):
    a = np.array(Image.open(path).convert("RGBA")).copy()
    al = a[..., 3]
    mask = al >= ALPHA_THRESHOLD

    # 1) 떨어진 1px 잡티 + jincheon_t2 테두리 잔재 제거
    comps = components(mask)
    removed = []
    for p in comps[1:]:
        ys = [q[0] for q in p]
        is_speck = len(p) <= SPECK_MAX_PX
        ex = EXTRA_STRAY.get(name)
        is_stray = bool(ex) and len(p) == ex["size"] and max(ys) <= ex["max_y"]
        if is_speck or is_stray:
            removed.append((len(p), "stray" if is_stray else "speck"))
            for y, x in p:
                mask[y, x] = False

    # 2) 미세 내부 구멍 메움 (원래 RGB 유지, alpha 만 255 로)
    filled = []
    for p in interior_holes(mask):
        if len(p) <= HOLE_FILL_MAX_PX:
            filled.append(len(p))
            for y, x in p:
                if a[y, x, :3].max() == 0:
                    a[y, x, :3] = nearest_rgb(a, mask, y, x)
                mask[y, x] = True

    # 3) 알파 이진화 (RGB 는 원본 그대로)
    out = a
    out[..., 3] = np.where(mask, 255, 0).astype(np.uint8)
    Image.fromarray(out, "RGBA").save(path, optimize=True)
    if log is not None:
        left = [len(p) for p in interior_holes(mask)]
        log.append(f"{name:34s} keep={int(mask.sum()):5d}px removed={removed} filled={filled} "
                   f"holesLeft={left}")
    return out


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    tex_dir = os.path.join(os.path.abspath(root), "assets", "roymc", "textures", "item", "ego")
    log = []
    for n in TARGETS:
        p = os.path.join(tex_dir, n + ".png")
        if not os.path.exists(p):
            print("PNG 없음:", p)
            sys.exit(2)
        process(p, n, log)
    for line in log:
        print(line)


if __name__ == "__main__":
    main()
