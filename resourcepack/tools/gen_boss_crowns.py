#!/usr/bin/env python3
"""RoyMob 보스 4종 전용 왕관/투구 64x64 픽셀아트 생성기 (리소스팩 v2.4.0).

사용법:
    python3 resourcepack/tools/gen_boss_crowns.py [출력 루트=resourcepack/assets/roymc/textures/item/mob]

생성 파일 (64x64 RGBA · 반투명 0% · 좌우 대칭 · 연결 성분 1개 · 내부 구멍 0):
    boss_crown_ignis.png     — 염화의 왕관 (흑철 + 불꽃 뿔 + 적황색 화염 보석 · ignis)
    boss_helm_gigantos.png   — 거신의 투구 (현무암 흑회색 각진 투구 + 금빛 균열 바이저 · gigantos)
    boss_crown_ragnar.png    — 뇌신의 관 (청은색 번개 뿔 + 폭풍 코어 · ragnar)
    boss_crown_nivea.png     — 설원의 왕관 (날렵한 빙청색 얼음 결정 티아라 · nivea)

실행 시 결정적(난수 없음) — 같은 입력이면 바이트 동일.
"""
from __future__ import annotations

import math
import os
import sys

from PIL import Image

SIZE = 64
AXIS = 31.5  # 픽셀 인덱스 기준 대칭축 (픽셀 중심 좌표계에서는 32.0)


# ------------------------------------------------------------------ 공통 유틸
class Canvas:
    def __init__(self):
        self.rgb = [[(0, 0, 0) for _ in range(SIZE)] for _ in range(SIZE)]
        self.mask = [[False] * SIZE for _ in range(SIZE)]

    def put(self, x, y, col):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.rgb[y][x] = col
            self.mask[y][x] = True

    def has(self, x, y):
        return 0 <= x < SIZE and 0 <= y < SIZE and self.mask[y][x]

    def fill_holes(self):
        """실루엣 내부에 갇힌 투명 픽셀(연결 성분 경계 밖 4-이웃 BFS로 도달 불가)을
        인접한 실루엣 픽셀 색으로 채워 내부 구멍 0을 보장합니다."""
        from collections import deque
        outside = [[False] * SIZE for _ in range(SIZE)]
        q = deque()
        for x in range(SIZE):
            for y in (0, SIZE - 1):
                if not self.mask[y][x] and not outside[y][x]:
                    outside[y][x] = True
                    q.append((y, x))
        for y in range(SIZE):
            for x in (0, SIZE - 1):
                if not self.mask[y][x] and not outside[y][x]:
                    outside[y][x] = True
                    q.append((y, x))
        while q:
            cy, cx = q.popleft()
            for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                ny, nx = cy + dy, cx + dx
                if 0 <= ny < SIZE and 0 <= nx < SIZE and not self.mask[ny][nx] and not outside[ny][nx]:
                    outside[ny][nx] = True
                    q.append((ny, nx))
        holes = [(y, x) for y in range(SIZE) for x in range(SIZE)
                 if not self.mask[y][x] and not outside[y][x]]
        for y, x in holes:
            col = None
            for dy, dx in ((0, -1), (0, 1), (-1, 0), (1, 0)):
                ny, nx = y + dy, x + dx
                if self.has(nx, ny):
                    col = self.rgb[ny][nx]
                    break
            self.put(x, y, col if col is not None else (90, 90, 100))

    def to_image(self):
        self.fill_holes()
        img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        px = img.load()
        for y in range(SIZE):
            for x in range(SIZE):
                if self.mask[y][x]:
                    r, g, b = self.rgb[y][x]
                    px[x, y] = (max(0, min(255, int(r))), max(0, min(255, int(g))),
                                max(0, min(255, int(b))), 255)
        return img


def mix(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return tuple(c1[i] + (c2[i] - c1[i]) * t for i in range(3))


def piecewise(points, t):
    """[(t0, v0), (t1, v1), ...] 선형 보간 (t 오름차순)."""
    if t <= points[0][0]:
        return points[0][1]
    for i in range(1, len(points)):
        t0, v0 = points[i - 1]
        t1, v1 = points[i]
        if t <= t1:
            k = (t - t0) / (t1 - t0) if t1 > t0 else 0.0
            return v0 + (v1 - v0) * k
    return points[-1][1]


def fill_rect(cv, x0, y0, x1, y1, fn):
    """x0..x1, y0..y1 (양 끝 포함, 픽셀 인덱스). fn(x, y, px, py) → color."""
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            cv.put(x, y, fn(x, y, x + 0.5, y + 0.5))


def fill_diamond(cv, cx, cy, radius, fn):
    """픽셀 중심 좌표 (cx, cy) 기준 마름모 |px-cx|+|py-cy| <= radius."""
    r = int(math.ceil(radius)) + 1
    for y in range(int(cy) - r, int(cy) + r + 1):
        for x in range(int(cx) - r, int(cx) + r + 1):
            px, py = x + 0.5, y + 0.5
            d = abs(px - cx) + abs(py - cy)
            if d <= radius + 0.01:
                cv.put(x, y, fn(d, px, py))


def draw_taper(cv, base, tip, width_pts, center_pts, color_fn, min_w=0.45):
    """base(밑변 중심) → tip(끝) 으로 좁아지는 뿔/불꽃/결정.

    - width_pts : [(t, 반폭px)] — t=0 밑동, t=1 끝
    - center_pts: [(t, 중심선 x 오프셋px)] — 직선 기준에서 좌우로 휘는 양
    - color_fn(t, u, px, py): u = (px - 중심선)/반폭 (-1..1)
    """
    bx, by = base
    tx, ty = tip
    length = by - ty
    if length <= 0:
        return
    for y in range(int(ty) - 1, int(by) + 2):
        t = (by - y) / length
        if t < 0.0 or t > 1.0:
            continue
        cx = bx + (tx - bx) * t + piecewise(center_pts, t) if center_pts else bx + (tx - bx) * t
        w = piecewise(width_pts, t)
        if w < min_w:
            w = min_w
        for x in range(int(cx - w) - 2, int(cx + w) + 3):
            px = x + 0.5
            dx = px - cx
            if abs(dx) <= w + 0.01:
                u = dx / max(w, 0.5)
                cv.put(x, y, color_fn(t, u, px, y + 0.5))


def mirror_x(cv_draw):
    """그리드 절반만 그렸을 때 오른쪽을 자동으로 채우는 래퍼는 사용하지 않고,
    각 함수에서 왼쪽/오른쪽을 대칭 좌표로 직접 그립니다."""


# ================================================================== 1) ignis
def make_ignis():
    cv = Canvas()

    iron_light = (128, 108, 96)
    iron_mid = (78, 60, 54)
    iron_dark = (44, 34, 32)
    gold = (255, 176, 58)
    gold_dark = (208, 112, 32)
    flame_edge = (150, 28, 16)
    flame_red = (214, 58, 22)
    flame_orange = (248, 124, 34)
    flame_yellow = (255, 202, 72)
    flame_white = (255, 246, 190)

    def flame_color(t, u, px, py):
        """불꽃 뿔 색 — 가장자리→안쪽 흑적→주황→노랑→흰노랑, 끝은 밝게."""
        a = abs(u)
        bright = 0.18 * t  # 끝으로 갈수록 밝게
        if a > 0.86:
            col = mix(flame_edge, flame_red, 0.35 + bright)
        elif a > 0.60:
            col = mix(flame_red, flame_orange, 0.35 + bright)
        elif a > 0.34:
            col = mix(flame_orange, flame_yellow, 0.25 + bright)
        else:
            col = mix(flame_yellow, flame_white, 0.35 + bright)
        return col

    # --- 불꽃 뿔 (밴드 위 y=47 밑동 → 위로)
    # 가운데 가장 큰 불꽃
    draw_taper(cv, (32.0, 48.0), (32.0, 5.0),
               [(0.0, 9.5), (0.18, 8.2), (0.36, 6.0), (0.52, 5.2), (0.68, 3.8), (0.84, 2.2), (1.0, 0.6)],
               [(0.0, 0.0), (0.25, -1.6), (0.50, 1.2), (0.75, -0.8), (1.0, 0.0)],
               flame_color)
    # 안쪽 불꽃쌍 (좌/우)
    for sign in (-1, 1):
        bx = 32.0 + sign * 12.5
        tx = 32.0 + sign * 19.0
        draw_taper(cv, (bx, 48.0), (tx, 19.0),
                   [(0.0, 5.6), (0.25, 4.4), (0.55, 3.2), (0.82, 1.8), (1.0, 0.5)],
                   [(0.0, 0.0), (0.45, -sign * 1.2), (0.8, sign * 0.8), (1.0, 0.0)],
                   flame_color)
        # 바깥 큰 불꽃쌍 — 바깥으로 휘어 오르는 뿔
        bx2 = 32.0 + sign * 22.0
        tx2 = 32.0 + sign * 27.5
        draw_taper(cv, (bx2, 48.0), (tx2, 12.0),
                   [(0.0, 5.0), (0.22, 4.0), (0.5, 3.1), (0.8, 1.8), (1.0, 0.5)],
                   [(0.0, 0.0), (0.35, sign * 1.4), (0.65, -sign * 0.8), (1.0, sign * 0.4)],
                   flame_color)

    # --- 흑철 밴드 (y 47..57)
    def band_color(x, y, px, py):
        if y == 47:
            return iron_light
        if y == 48:
            return gold
        if y == 49:
            return gold_dark
        if y == 56:
            return iron_dark
        if y == 57:
            return (26, 20, 20)
        # 몸통: 왼쪽은 살짝 밝은 흑철, 오른쪽은 어둡게 + 미세 결
        base = mix(iron_mid, iron_light, 0.32 if x < 26 else 0.05)
        if (x + y) % 7 == 0:
            base = mix(base, iron_dark, 0.5)
        return base

    fill_rect(cv, 8, 47, 55, 57, band_color)

    # --- 화염 보석 3개 (가운데 크게 + 좌우 작게)
    def side_gem(d, px, py):
        if d <= 1.1:
            return flame_white
        if d <= 2.2:
            return flame_yellow
        if d <= 3.4:
            return flame_orange
        return flame_edge

    def core_gem(d, px, py):
        if d <= 1.2:
            return (255, 252, 226)
        if d <= 2.6:
            return flame_yellow
        if d <= 4.2:
            return flame_orange
        if d <= 5.6:
            return flame_red
        return (120, 22, 14)

    fill_diamond(cv, 32.0, 52.5, 5.4, core_gem)
    fill_diamond(cv, 16.0, 52.5, 3.4, side_gem)
    fill_diamond(cv, 48.0, 52.5, 3.4, side_gem)
    # 보석 위 금빛 장식 테두리 점 (밴드 윗줄)
    for gx in (24, 40):
        cv.put(gx, 50, gold)
        cv.put(gx, 51, gold_dark)
    return cv


# ================================================================== 2) gigantos
def make_gigantos():
    cv = Canvas()
    rock_hi = (150, 148, 158)
    rock_light = (112, 110, 122)
    rock_mid = (84, 82, 94)
    rock_dark = (56, 54, 64)
    rock_deep = (30, 28, 36)
    gold = (255, 206, 86)
    gold_hi = (255, 240, 176)
    gold_dark = (196, 132, 34)
    slit = (16, 12, 14)

    # --- 투구 돔 (각진 8각형) — y 8..57
    #  상단 평면 x 19..44 (y 8) → 어깨 x 6..57 (y 27) → 턱 x 11..52 (y 57)
    for y in range(8, 58):
        if y <= 27:
            half = 13 + (y - 8) * (13.0 / 19.0) * 1.0  # 13 → 26
        else:
            half = 26 - (y - 27) * (5.0 / 30.0)        # 26 → 21
        half = int(round(half))
        x0 = 32 - half
        x1 = 31 + half
        for x in range(x0, x1 + 1):
            # 좌우 facet 음영: 왼쪽 밝음 → 오른쪽 어두움, 가운데 능선
            rel = (x + 0.5 - 32.0) / max(half, 1)
            if rel < -0.55:
                col = rock_light
            elif rel < 0.1:
                col = rock_mid
            elif rel < 0.6:
                col = rock_dark
            else:
                col = mix(rock_dark, rock_deep, 0.5)
            # 위쪽 하이라이트
            if y <= 12:
                col = mix(col, rock_hi, 0.55)
            # 각진 모서리 밴딩 (y=27 어깨선, y=13 상단 꺾임)
            if y == 27 or y == 13:
                col = mix(col, rock_hi, 0.45)
            # 세로 능선 하이라이트 (가운데 약간 왼쪽)
            if x in (26, 27) and 13 < y < 50:
                col = mix(col, rock_hi, 0.35)
            cv.put(x, y, col)

    # --- 이마 띠 (y 22..27) — golden brow
    for y in range(22, 28):
        for x in range(11, 53):
            if not cv.has(x, y):
                continue
            edge = (x <= 12 or x >= 51)
            if y == 22:
                col = gold
            elif y == 23:
                col = gold_hi if (x % 9 in (3, 4)) else gold
            elif y == 24:
                col = gold_dark
            elif y in (25, 26):
                col = rock_dark
            else:
                col = rock_deep
            if edge:
                col = rock_hi
            cv.put(x, y, col)

    # --- 눈 슬릿 (T자 바이저) y 31..36, x 13..50
    for y in range(31, 37):
        for x in range(13, 51):
            if not cv.has(x, y):
                continue
            col = slit
            if y == 33 and (x % 8) in (2, 3, 4):
                col = gold  # 균열 사이로 번쩍이는 금빛
            if y == 33 and (x % 8) == 3:
                col = gold_hi
            cv.put(x, y, col)
    # 콧등 수직 바이저 기둥 x 28..35, y 37..51
    for y in range(37, 52):
        for x in range(28, 36):
            if not cv.has(x, y):
                continue
            if x in (28, 35):
                col = rock_hi if y < 46 else rock_light
            elif x in (31, 32):
                col = gold if y % 4 != 0 else gold_dark
            else:
                col = rock_mid
            cv.put(x, y, col)

    # --- 금빛 균열 (돔을 가로질러 번지는 균열) — 대칭 3쌍 + 위쪽 1쌍
    cracks = [
        # (시작 x, 시작 y, 끝 x, 끝 y, 두께)
        [(16, 22), (13, 18), (15, 14), (11, 10)],   # 왼쪽 어깨 균열
        [(23, 22), (21, 17), (24, 13)],              # 왼쪽 상단 균열
        [(18, 37), (15, 42), (18, 46), (14, 51)],    # 왼쪽 볼 균열
        [(24, 37), (22, 42), (25, 47)],              # 왼쪽 턱 균열
    ]
    for path in cracks:
        for (sign) in (1, -1):
            pts = [((x if sign > 0 else 64 - x), y) for (x, y) in path]
            for i in range(len(pts) - 1):
                x0, y0 = pts[i]
                x1, y1 = pts[i + 1]
                steps = max(abs(x1 - x0), abs(y1 - y0))
                for s in range(steps + 1):
                    k = s / steps if steps else 0
                    x = int(round(x0 + (x1 - x0) * k))
                    y = int(round(y0 + (y1 - y0) * k))
                    if cv.has(x, y) and cv.mask[y][x]:
                        col = gold_hi if (s + i) % 3 == 0 else gold
                        cv.put(x, y, col)
                        # 균열 옆 어두운 테두리 1px
                        for dx, dy in ((1, 0), (-1, 0)):
                            if cv.has(x + dx, y) and cv.mask[y][x + dx]:
                                cur = cv.rgb[y][x + dx]
                                if cur not in (gold, gold_hi) and cur[0] < 120:
                                    cv.put(x + dx, y, rock_deep)

    # --- 금빛 리벳 (어깨 양 끝 · 상단)
    for (rx, ry) in ((10, 20), (53, 20), (14, 29), (49, 29), (20, 11), (43, 11)):
        cv.put(rx, ry, gold_hi)
        cv.put(rx, ry + 1, gold_dark)

    # --- 하단 테두리 (y 54..57) — 어두운 철 + 금장
    for y in range(54, 58):
        for x in range(SIZE):
            if not cv.has(x, y):
                continue
            if y == 54:
                cv.put(x, y, gold_dark)
            elif y == 55:
                cv.put(x, y, gold if (x % 10 in (4, 5, 6)) else rock_dark)
            else:
                cv.put(x, y, rock_deep)
    return cv


# ================================================================== 3) ragnar
def make_ragnar():
    cv = Canvas()
    steel_hi = (214, 230, 246)
    steel_light = (150, 186, 222)
    steel_mid = (84, 122, 168)
    steel_dark = (45, 70, 110)
    steel_deep = (24, 36, 66)
    spark = (168, 236, 255)
    spark_hi = (244, 252, 255)
    arc = (120, 210, 255)
    arc_hi = (232, 248, 255)

    def bolt_color(t, u, px, py):
        a = abs(u)
        if a > 0.88:
            return steel_dark if t < 0.72 else steel_mid
        if a > 0.58:
            return mix(steel_dark, steel_mid, 0.35 + 0.35 * t)
        if a > 0.30:
            return mix(steel_mid, steel_light, 0.30 + 0.40 * t)
        if a > 0.12:
            return mix(steel_light, spark, 0.35 + 0.40 * t)
        return mix(spark_hi, (255, 255, 255), 0.30 * t)

    # --- 번개 뿔 (가운데 지그재그 첨탑) — 날카로운 지그재그 꺾임
    draw_taper(cv, (32.0, 48.0), (32.0, 4.0),
               [(0.0, 7.4), (0.15, 5.8), (0.30, 5.4), (0.44, 4.4), (0.58, 4.2), (0.72, 3.2),
                (0.86, 2.2), (0.95, 1.3), (1.0, 0.6)],
               [(0.0, 0.0), (0.12, -3.4), (0.22, 3.0), (0.34, -3.0), (0.46, 2.8), (0.58, -2.6),
                (0.70, 2.2), (0.82, -1.6), (0.92, 0.8), (1.0, 0.0)],
               bolt_color)
    # --- 좌우 번개 뿔 (안쪽 + 바깥쪽)
    for sign in (-1, 1):
        # 안쪽
        draw_taper(cv, (32.0 + sign * 11.5, 48.0), (32.0 + sign * 17.5, 17.0),
                   [(0.0, 4.8), (0.25, 3.8), (0.5, 3.2), (0.75, 2.2), (1.0, 0.6)],
                   [(0.0, 0.0), (0.20, sign * 2.6), (0.40, -sign * 2.2), (0.60, sign * 2.0), (0.80, -sign * 1.2),
                    (0.92, sign * 0.5), (1.0, 0.0)],
                   bolt_color)
        # 바깥쪽 (더 크게 휘어 오름)
        draw_taper(cv, (32.0 + sign * 21.0, 48.0), (32.0 + sign * 27.0, 11.0),
                   [(0.0, 4.4), (0.22, 3.6), (0.48, 2.9), (0.74, 2.1), (1.0, 0.6)],
                   [(0.0, 0.0), (0.18, sign * 2.8), (0.38, -sign * 2.2), (0.58, sign * 2.2), (0.78, -sign * 1.2),
                    (0.92, sign * 0.6), (1.0, 0.0)],
                   bolt_color)

    # --- 청은 밴드 (y 47..57)
    def band_color(x, y, px, py):
        if y == 47:
            return steel_hi
        if y == 48:
            return steel_light
        if y == 49:
            return steel_mid
        if y == 56:
            return steel_deep
        if y == 57:
            return (18, 26, 48)
        base = mix(steel_dark, steel_mid, 0.55 if x < 26 else 0.25)
        if (x * 3 + y) % 11 == 0:
            base = mix(base, steel_light, 0.5)
        return base

    fill_rect(cv, 8, 47, 55, 57, band_color)

    # 은빛 장식 점 (리벳)
    for rx in (12, 20, 44, 52):
        cv.put(rx, 52, steel_hi)
        cv.put(rx, 53, steel_light)

    # --- 폭풍 코어 (가운데 보석) + 좌우 작은 번개 결정
    def core(d, px, py):
        if d <= 1.1:
            return (255, 255, 255)
        if d <= 2.4:
            return spark_hi
        if d <= 3.8:
            return spark
        if d <= 5.0:
            return (70, 150, 230)
        return steel_deep

    def side(d, px, py):
        if d <= 1.0:
            return spark_hi
        if d <= 2.2:
            return spark
        if d <= 3.3:
            return (84, 158, 228)
        return steel_deep

    fill_diamond(cv, 32.0, 52.5, 5.2, core)
    fill_diamond(cv, 16.0, 52.5, 3.2, side)
    fill_diamond(cv, 48.0, 52.5, 3.2, side)
    return cv


# ================================================================== 4) nivea
def make_nivea():
    cv = Canvas()
    ice_hi = (240, 252, 255)
    ice_light = (196, 232, 252)
    ice_mid = (140, 206, 244)
    ice_blue = (96, 172, 228)
    ice_deep = (56, 116, 186)
    silver = (206, 222, 238)
    silver_dark = (128, 152, 178)

    def crystal_color(t, u, px, py):
        """결정면: 왼쪽(u<0) 밝은 면, 오른쪽(u>0) 어두운 푸른 면, 가운데 흰 하이라이트."""
        if u < -0.34:
            col = mix(ice_mid, ice_hi, 0.45 + 0.35 * t)
        elif u < 0.0:
            col = mix(ice_light, ice_hi, 0.35 + 0.35 * t)
        elif u < 0.36:
            col = mix(ice_blue, ice_mid, 0.35 + 0.2 * t)
        else:
            col = mix(ice_deep, ice_blue, 0.30 + 0.25 * t)
        if abs(u) > 0.86:
            col = mix(col, ice_deep if u > 0 else ice_light, 0.5)
        return col

    # --- 중앙 큰 얼음 결정 (마름모 첨탑)
    draw_taper(cv, (32.0, 48.0), (32.0, 4.0),
               [(0.0, 4.6), (0.16, 5.6), (0.30, 5.8), (0.44, 4.8), (0.58, 3.6), (0.72, 2.5),
                (0.86, 1.5), (1.0, 0.55)],
               [(0.0, 0.0), (0.5, 0.0), (1.0, 0.0)],
               crystal_color)
    # --- 좌우 얼음 결정 (안쪽 한 쌍 + 바깥쪽 한 쌍) — 날렵한 각진 첨탑
    for sign in (-1, 1):
        # 안쪽 (중간 높이)
        draw_taper(cv, (32.0 + sign * 11.0, 48.0), (32.0 + sign * 13.5, 19.0),
                   [(0.0, 3.6), (0.25, 4.2), (0.42, 3.6), (0.6, 2.6), (0.8, 1.5), (1.0, 0.5)],
                   [(0.0, 0.0), (0.5, 0.0), (1.0, 0.0)],
                   crystal_color)
        # 바깥쪽 (낮게 바깥으로 벌어진 날)
        draw_taper(cv, (32.0 + sign * 20.5, 48.0), (32.0 + sign * 25.5, 27.0),
                   [(0.0, 3.2), (0.28, 3.6), (0.45, 3.0), (0.65, 2.1), (0.85, 1.2), (1.0, 0.5)],
                   [(0.0, 0.0), (0.55, sign * 0.8), (1.0, sign * 1.2)],
                   crystal_color)

    # --- 은빛 티아라 밴드 (y 47..57)
    def band_color(x, y, px, py):
        if y == 47:
            return ice_hi
        if y == 48:
            return silver
        if y == 49:
            return silver_dark
        if y == 56:
            return ice_deep
        if y == 57:
            return (42, 84, 140)
        base = mix(ice_mid, ice_light, 0.55 if x < 26 else 0.30)
        if (x + 2 * y) % 9 == 0:
            base = mix(base, ice_hi, 0.6)
        return base

    fill_rect(cv, 8, 47, 55, 57, band_color)

    # 밴드 위 눈송이 장식 점 (한 점씩, 밴드에 붙어 있음)
    for sx in (14, 22, 42, 50):
        cv.put(sx, 51, ice_hi)
        cv.put(sx, 52, silver)
        cv.put(sx - 1, 52, ice_light)
        cv.put(sx + 1, 52, ice_light)

    # --- 중앙 보석: 밴드 가운데 얼음 다이아 (연결 유지)
    def center_gem(d, px, py):
        if d <= 1.0:
            return (255, 255, 255)
        if d <= 2.2:
            return ice_hi
        if d <= 3.4:
            return ice_light
        if d <= 4.4:
            return ice_mid
        return ice_deep

    fill_diamond(cv, 32.0, 52.0, 4.2, center_gem)
    # 결정들의 밝은 반짝임 (하이라이트 1px)
    for (sx, sy) in ((30, 14), (34, 24), (29, 34), (20, 30), (44, 38), (17, 43), (46, 43)):
        if cv.has(sx, sy):
            cv.put(sx, sy, ice_hi)
    return cv


# ------------------------------------------------------------------ main
GENERATORS = {
    "boss_crown_ignis": make_ignis,
    "boss_helm_gigantos": make_gigantos,
    "boss_crown_ragnar": make_ragnar,
    "boss_crown_nivea": make_nivea,
}


def main():
    out_root = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "..", "assets", "roymc", "textures", "item", "mob")
    out_root = os.path.abspath(out_root)
    os.makedirs(out_root, exist_ok=True)
    for name, fn in GENERATORS.items():
        img = fn().to_image()
        path = os.path.join(out_root, name + ".png")
        img.save(path)
        print("wrote", path, img.size, img.mode)


if __name__ == "__main__":
    main()
