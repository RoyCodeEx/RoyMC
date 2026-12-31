#!/usr/bin/env python3
"""RoyRPG 정예(ELITE) 몹 전용 투구/관 `elite_crest` 64x64 픽셀아트 생성기 (리소스팩 v2.5.0).

사용법:
    python3 resourcepack/tools/gen_elite_crest.py [출력 루트=resourcepack/assets/roymc/textures/item/mob]

생성 파일 (64x64 RGBA · 반투명 0% · 좌우 대칭 · 연결 성분 1개 · 내부 구멍 0):
    elite_crest.png — 금빛 서클릿 밴드 + 자주/보라색 뿔 2쌍 + 중앙 보라 보석 (보스 왕관 4종보다 한 체급 가벼운 "정예" 디자인)

실행 시 결정적(난수 없음) — 같은 입력이면 바이트 동일.
"""
from __future__ import annotations

import math
import os

from PIL import Image

SIZE = 64


class Canvas:
    def __init__(self):
        self.rgb = [[None for _ in range(SIZE)] for _ in range(SIZE)]

    def put(self, x, y, col):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.rgb[y][x] = col

    def put_m(self, x, y, col):
        """왼쪽(x)과 그 거울 픽셀(63-x)에 동시에 그립니다 — 좌우 대칭 100% 보장."""
        self.put(x, y, col)
        self.put(SIZE - 1 - x, y, col)

    def has(self, x, y):
        return 0 <= x < SIZE and 0 <= y < SIZE and self.rgb[y][x] is not None

    def fill_holes(self):
        """실루엣 내부에 갇힌 빈칸을 이웃 색으로 채워 내부 구멍 0을 보장합니다."""
        from collections import deque
        outside = [[False] * SIZE for _ in range(SIZE)]
        q = deque()
        for x in range(SIZE):
            for y in (0, SIZE - 1):
                if self.rgb[y][x] is None and not outside[y][x]:
                    outside[y][x] = True
                    q.append((y, x))
        for y in range(SIZE):
            for x in (0, SIZE - 1):
                if self.rgb[y][x] is None and not outside[y][x]:
                    outside[y][x] = True
                    q.append((y, x))
        while q:
            cy, cx = q.popleft()
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                ny, nx = cy + dy, cx + dx
                if 0 <= ny < SIZE and 0 <= nx < SIZE and self.rgb[ny][nx] is None and not outside[ny][nx]:
                    outside[ny][nx] = True
                    q.append((ny, nx))
        for y in range(SIZE):
            for x in range(SIZE):
                if self.rgb[y][x] is None and not outside[y][x]:
                    col = None
                    for dy, dx in ((0, -1), (0, 1), (-1, 0), (1, 0)):
                        ny, nx = y + dy, x + dx
                        if self.has(nx, ny):
                            col = self.rgb[ny][nx]
                            break
                    self.rgb[y][x] = col if col is not None else (120, 70, 170)

    def to_image(self):
        self.fill_holes()
        img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        px = img.load()
        for y in range(SIZE):
            for x in range(SIZE):
                c = self.rgb[y][x]
                if c is not None:
                    px[x, y] = (max(0, min(255, int(c[0]))), max(0, min(255, int(c[1]))),
                                max(0, min(255, int(c[2]))), 255)
        return img


def mix(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return tuple(c1[i] + (c2[i] - c1[i]) * t for i in range(3))


def piecewise(points, t):
    if t <= points[0][0]:
        return points[0][1]
    for i in range(1, len(points)):
        t0, v0 = points[i - 1]
        t1, v1 = points[i]
        if t <= t1:
            k = (t - t0) / (t1 - t0) if t1 > t0 else 0.0
            return v0 + (v1 - v0) * k
    return points[-1][1]


def draw_taper_sym(cv, base, tip, width_pts, center_pts, color_fn, min_w=0.5):
    """base → tip 으로 좁아지는 뿔/가시를 왼쪽에 그린 뒤 put_m 으로 좌우 대칭 복제합니다."""
    bx, by = base
    tx, ty = tip
    length = by - ty
    if length <= 0:
        return
    for y in range(int(ty) - 1, int(by) + 2):
        t = (by - y) / length
        if t < 0.0 or t > 1.0:
            continue
        cx = bx + (tx - bx) * t + (piecewise(center_pts, t) if center_pts else 0.0)
        w = max(min_w, piecewise(width_pts, t))
        for x in range(int(cx - w) - 2, int(cx + w) + 3):
            px = x + 0.5
            dx = px - cx
            if abs(dx) <= w + 0.01:
                u = dx / max(w, 0.5)
                cv.put_m(x, y, color_fn(t, u, px, y + 0.5))


def draw_center_spike(cv, cy_axis, base_y, tip_y, w0, color_fn):
    """가운데(대칭축 px=32.0)에 서는 작은 가시 — 픽셀 중심 거리로 좌우 대칭."""
    length = base_y - tip_y
    if length <= 0:
        return
    for y in range(int(tip_y) - 1, int(base_y) + 2):
        t = (base_y - y) / length
        if t < 0.0 or t > 1.0:
            continue
        w = max(0.5, w0 * (1.0 - 0.72 * t))
        for x in range(24, 40):
            px = x + 0.5
            dx = px - cy_axis
            if abs(dx) <= w + 0.01:
                u = dx / max(w, 0.5)
                cv.put(x, y, color_fn(t, u, px, y + 0.5))


def make_elite_crest():
    cv = Canvas()
    # 금빛 소재
    gold_hi = (255, 235, 156)
    gold_light = (248, 206, 104)
    gold_mid = (224, 168, 58)
    gold_dark = (160, 108, 34)
    gold_deep = (104, 66, 22)
    bronze_dark = (72, 46, 20)
    bronze_shadow = (44, 28, 14)
    # 자주/보라 뿔 소재
    pur_deep = (50, 20, 82)
    pur_dark = (88, 36, 136)
    pur_mid = (134, 66, 190)
    pur_light = (180, 120, 238)
    pur_hi = (232, 198, 255)
    # 보석
    gem_white = (248, 238, 255)
    gem_light = (210, 162, 250)
    gem_mid = (150, 84, 226)
    gem_dark = (92, 38, 158)
    gem_edge = (54, 20, 94)

    # 1) 금빛 서클릿 밴드 (y 47..56 · x 10..53 → 폭 44)
    for y in range(47, 57):
        for x in range(10, 32):
            if y == 47:
                col = gold_hi
            elif y == 48:
                col = gold_light
            elif y == 49:
                col = mix(gold_light, gold_mid, 0.55)
            elif y in (50, 51):
                col = gold_mid
            elif y == 52:
                col = gold_dark
            elif y == 53:
                col = mix(gold_dark, gold_deep, 0.55)
            elif y == 54:
                col = bronze_dark
            elif y == 55:
                col = mix(bronze_dark, bronze_shadow, 0.6)
            else:
                col = bronze_shadow
            # 왼쪽 모서리 안쪽 하이라이트 / 끝단 어둡게
            if x <= 11:
                col = mix(col, gold_deep, 0.45)
            elif x == 12:
                col = mix(col, gold_hi, 0.35)
            cv.put_m(x, y, col)

    # 밴드 안쪽 보라 인레이 (y 51..52 · x 14..18) — 자주 포인트
    for y in (51, 52):
        for x in range(14, 19):
            col = pur_mid if y == 51 else pur_dark
            if x == 14:
                col = mix(col, pur_hi, 0.35)
            cv.put_m(x, y, col)

    # 2) 자주/보라색 뿔 (왼쪽 기준 → 좌우 대칭) — 밴드(y 49)에 밀착해 위로 휘어 오름
    def horn_color(t, u, px, py):
        a = abs(u)
        if t > 0.88:
            # 뿔 끝은 밝은 금빛 팁
            return gold_hi if a < 0.5 else gold_light
        if a > 0.82:
            col = pur_deep
        elif a > 0.56:
            col = pur_dark
        elif a > 0.30:
            col = pur_mid
        elif a > 0.10:
            col = pur_light
        else:
            col = pur_hi
        # 끝으로 갈수록 살짝 밝게
        return mix(col, pur_hi, 0.22 * t)

    # 바깥쪽 큰 뿔
    draw_taper_sym(
        cv, (14.5, 49.0), (7.0, 11.0),
        [(0.0, 4.3), (0.2, 3.6), (0.45, 2.9), (0.7, 2.1), (0.88, 1.3), (1.0, 0.55)],
        [(0.0, 0.0), (0.35, -0.8), (0.7, 0.6), (1.0, 0.2)],
        horn_color)

    # 3) 금빛 작은 가시 (안쪽) — 밴드 위로 짧게 솟은 장식
    def gold_spike_color(t, u, px, py):
        a = abs(u)
        if t > 0.86:
            return gold_hi
        if a > 0.72:
            return gold_dark
        if a > 0.34:
            return gold_mid
        if a > 0.12:
            return gold_light
        return gold_hi

    draw_taper_sym(
        cv, (24.0, 49.0), (21.5, 30.0),
        [(0.0, 2.3), (0.35, 1.8), (0.7, 1.2), (1.0, 0.55)],
        [(0.0, 0.0), (0.5, -0.4), (1.0, 0.0)],
        gold_spike_color)

    # 4) 가운데 작은 금빛 첨탑 (서클릿 장식)
    draw_center_spike(cv, 32.0, 48.0, 33.0, 2.6, gold_spike_color)

    # 5) 중앙 보라 보석 (마름모 · y 51.5 중심)
    cx, cy = 32.0, 51.5
    for y in range(44, 58):
        for x in range(22, 42):
            px, py = x + 0.5, y + 0.5
            d = abs(px - cx) + abs(py - cy)
            if d <= 4.1:
                if d <= 1.0:
                    col = gem_white
                elif d <= 2.0:
                    col = gem_light
                elif d <= 3.0:
                    col = gem_mid
                elif d <= 3.7:
                    col = gem_dark
                else:
                    col = gem_edge
                cv.put(x, y, col)

    # 6) 밴드 금빛 리벳 (보석 좌우 대칭 점)
    for rx, ry in ((22, 48), (22, 54), (17, 48), (17, 54)):
        cv.put_m(rx, ry, gold_hi)
        cv.put_m(rx, ry + 1 if ry == 48 else ry - 1, gold_dark)

    return cv


def main():
    out_root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                            "assets", "roymc", "textures", "item", "mob")
    if len(os.sys.argv) > 1:
        out_root = os.sys.argv[1]
    out_root = os.path.abspath(out_root)
    os.makedirs(out_root, exist_ok=True)
    img = make_elite_crest().to_image()
    path = os.path.join(out_root, "elite_crest.png")
    img.save(path)
    print("wrote", path, img.size, img.mode)


if __name__ == "__main__":
    main()
