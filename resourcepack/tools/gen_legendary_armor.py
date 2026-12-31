#!/usr/bin/env python3
"""RoyRPG 전설 방어구 4세트(염화·거신·뇌신·설원) 리소스팩 생성기 (v2.6.0).

사용법:
    python3 resourcepack/tools/gen_legendary_armor.py [리소스팩 루트=resourcepack] [--preview 경로]

생성 파일 (총 44개):
  A. 인벤 아이콘 16장 (64x64 RGBA · 반투명 0% · 좌우 대칭 · 연결 성분 1~2 · 내부 구멍 0)
     assets/roymc/textures/item/armor/{set}_{slot}.png
        set  = flame | earth | storm | frost
        slot = helmet | chestplate | leggings | boots
  B. 3D 착용 갑옷 레이어 8장 (64x32 RGBA · 반투명 0%)
     assets/roymc/textures/entity/equipment/humanoid/{set}.png          (투구·흉갑·부츠)
     assets/roymc/textures/entity/equipment/humanoid_leggings/{set}.png (레깅스)
  C. items/*.json 16개 + models/item/armor/*.json 16개 (parent: minecraft:item/generated)
  D. equipment/{set}.json 4개 (바닐라 공식 equippable equipment asset — layers.humanoid /
     layers.humanoid_leggings → texture "roymc:{set}")

  테마:
    flame — 염화의 갑옷: 흑철 + 적황/주황 용암 균열·불꽃 장식
    earth — 거신의 갑옷: 현무암/흑회색 중갑 + 황금빛 균열·바위 판금
    storm — 뇌신의 갑옷: 짙은 남청/은색 갑주 + 청백 번개 문양
    frost — 설원의 갑옷: 빙청/은백색 서리 갑주 + 얼음 결정 장식

실행 시 결정적(난수 없음) — 같은 입력이면 바이트 동일.
"""
from __future__ import annotations

import json
import math
import os
import sys

from PIL import Image, ImageDraw

SIZE = 64
CX = 31.5

SETS = ["flame", "earth", "storm", "frost"]
SLOTS = ["helmet", "chestplate", "leggings", "boots"]

SET_LABEL = {
    "flame": "Flame  (염화의 갑옷)",
    "earth": "Earth  (거신의 갑옷)",
    "storm": "Storm  (뇌신의 갑옷)",
    "frost": "Frost  (설원의 갑옷)",
}

THEMES = {
    "flame": dict(
        ramp=[(52, 38, 36), (88, 64, 58), (130, 100, 86), (182, 150, 128)],
        accent=(255, 136, 40),
        accent_light=(255, 224, 132),
        accent_dark=(184, 44, 22),
        trim=(242, 174, 64),
        trim_dark=(148, 90, 30),
        outline=(30, 18, 16),
        glow=(255, 246, 198),
    ),
    "earth": dict(
        ramp=[(48, 50, 56), (80, 84, 92), (120, 124, 134), (172, 176, 186)],
        accent=(214, 178, 94),
        accent_light=(252, 228, 142),
        accent_dark=(150, 108, 44),
        trim=(228, 192, 106),
        trim_dark=(140, 100, 40),
        outline=(22, 22, 28),
        glow=(255, 248, 200),
    ),
    "storm": dict(
        ramp=[(24, 36, 78), (40, 62, 122), (68, 100, 176), (134, 168, 228)],
        accent=(124, 232, 255),
        accent_light=(238, 250, 255),
        accent_dark=(44, 132, 214),
        trim=(198, 214, 242),
        trim_dark=(96, 112, 160),
        outline=(10, 16, 40),
        glow=(240, 252, 255),
    ),
    "frost": dict(
        ramp=[(86, 144, 198), (132, 190, 232), (180, 224, 248), (238, 250, 255)],
        accent=(150, 220, 255),
        accent_light=(255, 255, 255),
        accent_dark=(70, 130, 196),
        trim=(234, 246, 255),
        trim_dark=(120, 168, 214),
        outline=(28, 58, 104),
        glow=(255, 255, 255),
    ),
}


def clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else hi if v > hi else v


def mix(c1, c2, t):
    t = clamp(t)
    return tuple(int(round(c1[i] + (c2[i] - c1[i]) * t)) for i in range(3))


def ramp_color(ramp, t):
    t = clamp(t)
    pos = t * (len(ramp) - 1)
    i = min(len(ramp) - 2, int(pos))
    return mix(ramp[i], ramp[i + 1], pos - i)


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


# ---------------------------------------------------------------------------
# 인벤 아이콘 캔버스 (좌우 대칭 · 내부 구멍 0 · 내부 외곽선)
# ---------------------------------------------------------------------------
class IconCanvas:
    def __init__(self):
        self.rgb = [[None] * SIZE for _ in range(SIZE)]

    def put(self, x, y, col):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.rgb[y][x] = col

    def put_sym(self, x, y, col):
        """x<=31 이면 x 와 63-x 에 동시에 그립니다."""
        if x > 31:
            return
        self.put(x, y, col)
        self.put(SIZE - 1 - x, y, col)

    def filled(self, x, y):
        return 0 <= x < SIZE and 0 <= y < SIZE and self.rgb[y][x] is not None

    def fill_holes(self):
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
                        if self.filled(nx, ny):
                            col = self.rgb[ny][nx]
                            break
                    self.rgb[y][x] = col if col is not None else (120, 70, 170)

    def inner_outline(self, col, bottom_col=None):
        """실루엣 안쪽 경계(투명 4-이웃과 맞닿은 픽셀)를 어두운 테두리로 덧칠합니다."""
        src = [row[:] for row in self.rgb]
        for y in range(SIZE):
            for x in range(SIZE):
                if src[y][x] is None:
                    continue
                edge = False
                for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    ny, nx = y + dy, x + dx
                    if not (0 <= ny < SIZE and 0 <= nx < SIZE) or src[ny][nx] is None:
                        edge = True
                        break
                if edge:
                    if bottom_col is not None and y > 40 and src[y + 1][x] is None if y + 1 < SIZE else False:
                        self.rgb[y][x] = bottom_col
                    else:
                        self.rgb[y][x] = col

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


def base_t(y, ytop, ybot, dx, w):
    v = clamp((y - ytop) / max(1.0, ybot - ytop))
    t = 0.90 - 0.54 * v
    inner = dx / max(w, 1.0)
    t += 0.13 * math.exp(-((inner - 0.42) / 0.30) ** 2) * (1.0 - 0.55 * v)
    if dx > w - 1.7:
        t -= 0.22
    return clamp(t, 0.04, 1.0)


def paint_base(cv, inside_fn, edge_fn, theme, ytop, ybot):
    """inside_fn(y, dx)->half-width w(>0 이면 채움) · edge_fn(y, dx, w)->Bool(실루엣 여부)."""
    for y in range(SIZE):
        w = inside_fn(y)
        if w <= 0.0:
            continue
        for x in range(0, 32):
            dx = CX - x
            if dx <= w + 1e-6:
                t = base_t(y, ytop, ybot, dx, w)
                cv.put_sym(x, y, ramp_color(theme["ramp"], t))


def stroke_line(cv, pts, cols, thick=1.1, sym=True):
    """pts(왼쪽 절반 좌표) 를 따라 thick 반지름으로 덧칠 — cols=(가장자리, 가운데, 글로우)."""
    for i in range(len(pts) - 1):
        x0, y0 = pts[i]
        x1, y1 = pts[i + 1]
        steps = int(max(abs(x1 - x0), abs(y1 - y0)) * 3) + 1
        for s in range(steps + 1):
            k = s / steps
            px = x0 + (x1 - x0) * k
            py = y0 + (y1 - y0) * k
            rx = int(thick) + 1
            for oy in range(-rx, rx + 1):
                for ox in range(-rx, rx + 1):
                    tx, ty = int(round(px)) + ox, int(round(py)) + oy
                    if tx > 31:
                        continue
                    d = math.hypot(tx - px, ty - py)
                    if d > thick + 0.15:
                        continue
                    if not cv.filled(tx, ty) and not cv.filled(SIZE - 1 - tx, ty):
                        continue
                    col = cols[1] if d <= thick * 0.45 else cols[0]
                    if thick >= 1.0 and d <= thick * 0.30 and len(cols) > 2:
                        col = cols[2]
                    cv.put_sym(tx, ty, col)


def fill_diamond(cv, cx, cy, rx, ry, cols, sym=False):
    """마름모 결정 — cols=(어두운 테두리, 기본, 밝은 윗면, 글로우 중심)."""
    for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
        for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
            if x > 31 and not sym:
                continue
            d = abs(x + 0.5 - cx) / max(rx, 0.1) + abs(y + 0.5 - cy) / max(ry, 0.1)
            if d > 1.0:
                continue
            if not cv.filled(x, y):
                continue
            if d > 0.86:
                col = cols[0]
            elif (y + 0.5) < cy - ry * 0.15 and abs(x + 0.5 - cx) < rx * 0.55:
                col = cols[2]
            elif abs(x + 0.5 - cx) < rx * 0.28 and abs(y + 0.5 - cy) < ry * 0.34:
                col = cols[3] if len(cols) > 3 else cols[2]
            else:
                col = cols[1]
            if sym:
                cv.put_sym(x, y, col)
            else:
                cv.put(x, y, col)
                if x <= 31:
                    cv.put(SIZE - 1 - x, y, col)


def paint_band(cv, y0, y1, base_col, dark_col, light_col=None):
    """실루엣 안의 가로 띠(트림)를 덧칠합니다."""
    for y in range(y0, y1 + 1):
        for x in range(0, 32):
            if not cv.filled(x, y):
                continue
            w = 0
            # 좌우 끝(가장자리)에 가까우면 어둡게, 가운데 위쪽은 밝게
            xx = x
            while xx > 0 and cv.filled(xx - 1, y):
                xx -= 1
            inner_right = x
            while inner_right < 31 and cv.filled(xx + (inner_right - xx) + 1, y):
                inner_right += 1
            w = inner_right - xx + 1
            k = (x - xx) / max(1, w - 1)
            col = base_col
            if k > 0.82 or y == y1:
                col = dark_col
            elif light_col is not None and y == y0 and 0.15 < k < 0.8:
                col = light_col
            cv.put_sym(x, y, col)


# ---------------------------------------------------------------------------
# 실루엣 (왼쪽 절반 — dx = 31.5 - x)
# ---------------------------------------------------------------------------
def _tri(dx, y, a, b, c):
    """점 (dx,y) 가 삼각형 a·b·c 내부인지."""
    def sign(p, q, r):
        return (p[0] - r[0]) * (q[1] - r[1]) - (q[0] - r[0]) * (p[1] - r[1])
    d1 = sign((dx, y), a, b)
    d2 = sign((dx, y), b, c)
    d3 = sign((dx, y), c, a)
    neg = (d1 < 0) or (d2 < 0) or (d3 < 0)
    pos = (d1 > 0) or (d2 > 0) or (d3 > 0)
    return not (neg and pos)


def crest_contains(theme_id, dx, y):
    """헬멧 위 장식(crest) 영역 판정 — (dx=중심에서의 거리, y)."""
    if theme_id == "flame":
        if 1 <= y <= 12:
            t = clamp((12.0 - (y + 0.5)) / 10.5)  # 0(밑) -> 1(끝)
            # 바깥으로 휘어 오르는 불꽃 뿔 한 쌍
            c = 13.8 - 8.6 * (t ** 1.30)
            wd = 2.7 * (1.0 - t) + 0.65
            if abs(dx - c) <= wd:
                return True
            # 가운데 작은 불꽃
            if y >= 2:
                wd2 = 2.1 * (1.0 - t) + 0.45
                if dx <= wd2:
                    return True
        return False
    if theme_id == "earth":
        if 3 <= y <= 13:
            return dx <= piecewise([(3, 5.0), (5, 8.5), (7, 13.5), (10, 17.5), (13, 19.5)], y)
        return False
    if theme_id == "storm":
        if 0 <= y <= 13:
            # 가운데 솟은 번개 지느러미
            if dx <= piecewise([(0, 0.9), (4, 2.3), (8, 3.8), (13, 5.2)], y):
                return True
            # 뒤로 꺾인 옆 지느러미
            if 4 <= y <= 13:
                t = clamp((13.0 - (y + 0.5)) / 9.0)
                c = 16.5 - 6.5 * t
                wd = 2.5 * (1.0 - t) + 0.6
                if abs(dx - c) <= wd:
                    return True
        return False
    if theme_id == "frost":
        if 0 <= y <= 18:
            # 가운데 큰 얼음 결정
            if abs(dx - 0.0) / 5.4 + abs(y + 0.5 - 8.0) / 8.4 <= 1.0:
                return True
            # 좌우 작은 얼음 결정 (아래로 내려와 헬멧과 연결)
            if abs(dx - 13.0) / 4.4 + abs(y + 0.5 - 11.0) / 7.2 <= 1.0:
                return True
        return False
    return False


def crest_halfwidth(theme_id, y):
    """이전 호환 — 해당 행 crest 의 최대 dx (프리뷰·검사 참고용)."""
    best = 0.0
    for x in range(0, 32):
        if crest_contains(theme_id, CX - x, y):
            best = max(best, CX - x)
    return best


def helmet_dome(y):
    """장식(crest)을 뺀 헬멧 본체 반폭."""
    w = 0.0
    if 9 <= y <= 50:
        k = (y + 0.5 - 30.0) / 21.0
        if abs(k) <= 1.0:
            w = 22.0 * math.sqrt(max(0.0, 1.0 - k * k))
    if 50 <= y <= 56:
        w = max(w, 22.0 - (y + 0.5 - 50.0) * 1.35)
    return w


def helmet_inside(theme_id, y):
    return max(helmet_dome(y), crest_halfwidth(theme_id, y))


def helmet_pixel_inside(theme_id, dx, y):
    return dx <= helmet_dome(y) + 1e-6 or crest_contains(theme_id, dx, y)


def chest_inside(theme_id, y):
    if not (10 <= y <= 55):
        return 0.0
    w = piecewise([(10, 17.0), (14, 22.0), (19, 24.5), (30, 22.0), (42, 19.0), (50, 18.0), (55, 15.0)], y)
    # 어깨 견갑(원형)
    dy = y + 0.5 - 19.0
    if abs(dy) <= 7.6:
        w = max(w, 18.6 + math.sqrt(max(0.0, 7.6 * 7.6 - dy * dy)))
    return w


def leggings_inside(theme_id, y):
    if not (9 <= y <= 56):
        return 0.0
    if y < 26:
        # 골반(허리) — 위쪽 모서리 둥글게
        k = (y + 0.5 - 18.0) / 9.2
        w = 22.0 if abs(k) <= 1.0 else 0.0
        if y < 13:
            w = 22.0 * math.sqrt(max(0.0, 1.0 - ((y + 0.5 - 18.0) / 5.6) ** 2))
        return w
    # 두 다리 — 가운데 빈틈(dx < 2.6)은 아래로 열려 있어 내부 구멍이 아님
    return piecewise([(26, 22.0), (40, 21.5), (48, 20.2), (56, 19.0)], y)


def boots_inside(theme_id, y):
    """한쪽 부츠(dx 3~21.5). 64px 반전 대칭으로 두 짝이 됩니다."""
    if 11 <= y <= 56:
        pass
    else:
        return 0.0
    return 0.0


# ---------------------------------------------------------------------------
# 슬롯별 그리기
# ---------------------------------------------------------------------------
def draw_helmet(cv, set_id):
    th = THEMES[set_id]
    for y in range(SIZE):
        w = helmet_inside(set_id, y)
        if w <= 0:
            continue
        dome = helmet_dome(y)
        for x in range(0, 32):
            dx = CX - x
            if not helmet_pixel_inside(set_id, dx, y):
                continue
            is_crest = crest_contains(set_id, dx, y) and (dx > dome + 1e-6 or y < 9)
            if is_crest:
                # 장식(crest)은 강조색 계열로 — 세트별 재질감
                k = clamp(1.0 - (y + 0.5) / 14.0)  # 위로 갈수록 밝게
                if set_id == "frost":
                    col = mix(th["accent"], th["accent_light"], clamp(0.25 + k * 0.8))
                    if dx < max(1.0, w * 0.35):
                        col = th["glow"]
                elif set_id == "storm":
                    col = mix(th["accent_dark"], th["accent"], clamp(0.3 + k))
                    col = mix(col, th["accent_light"], clamp(0.55 - abs(dx - w * 0.45) / max(w, 1.0)))
                elif set_id == "earth":
                    t = 0.50 + 0.40 * k
                    col = ramp_color(th["ramp"], t)
                    col = mix(col, th["accent"], 0.30 + 0.35 * k)
                else:  # flame
                    col = mix(th["accent_dark"], th["accent"], clamp(0.25 + k))
                    col = mix(col, th["accent_light"], clamp(k * k * 1.1))
                    if k > 0.80:
                        col = th["glow"]
                cv.put_sym(x, y, col)
            else:
                t = base_t(y, 9, 55, dx, w)
                cv.put_sym(x, y, ramp_color(th["ramp"], t))

    # 얼굴 개구부(어두운 T자 바이저 + 턱 가리개) — 투명이 아니라 어두운 색으로 채워 구멍 0
    dark = mix(th["outline"], (10, 8, 10), 0.5)
    for y in range(31, 56):
        for x in range(0, 32):
            dx = CX - x
            if not cv.filled(x, y):
                continue
            in_eye = 32 <= y <= 36 and dx <= 13.5
            in_nose = 36 < y <= 48 and dx <= 3.2
            in_mouth = 48 < y <= 51 and dx <= 8.0
            if in_eye or in_nose or in_mouth:
                cv.put_sym(x, y, dark)
            elif (32 <= y <= 35 and 13.5 < dx <= 15.0) or (37 < y <= 47 and 3.2 < dx <= 4.6):
                cv.put_sym(x, y, mix(dark, th["accent"], 0.40))

    # 이마 트림 밴드 (y 27..30)
    paint_band(cv, 27, 30, th["trim"], th["trim_dark"], mix(th["trim"], (255, 255, 255), 0.35))

    # 세트 문양 (이마 중앙)
    draw_motif(cv, set_id, 31, 21, scale=1.0, variant="helmet")

    # 볼(뺨) 판금 라인
    for y in range(38, 52):
        for x in range(0, 32):
            dx = CX - x
            if cv.filled(x, y) and 16.5 <= dx <= 20.5 and (y % 4 == 0):
                c = mix(cv.rgb[y][x], th["outline"], 0.45)
                cv.put_sym(x, y, c)

    cv.inner_outline(th["outline"], bottom_col=mix(th["outline"], th["ramp"][1], 0.35))


def draw_chestplate(cv, set_id):
    th = THEMES[set_id]
    for y in range(SIZE):
        w = chest_inside(set_id, y)
        if w <= 0:
            continue
        for x in range(0, 32):
            dx = CX - x
            if dx > w + 1e-6:
                continue
            t = base_t(y, 10, 55, dx, w)
            cv.put_sym(x, y, ramp_color(th["ramp"], t))

    # 목구멍(어두운 V 넥)
    for y in range(10, 19):
        for x in range(0, 32):
            dx = CX - x
            if cv.filled(x, y) and dx <= 6.2 + (y - 10) * 0.45:
                cv.put_sym(x, y, mix(th["outline"], (8, 8, 10), 0.5))
            elif cv.filled(x, y) and dx <= 7.8 + (y - 10) * 0.45:
                cv.put_sym(x, y, mix(th["outline"], th["trim"], 0.55))

    # 어깨 견갑 밴드 (트림)
    for y in range(13, 24):
        for x in range(0, 32):
            dx = CX - x
            if not cv.filled(x, y):
                continue
            d = math.hypot(dx - 18.6, y + 0.5 - 19.0)
            if 4.6 <= d <= 6.6 or dx >= 22.5 and 22 <= y <= 25:
                cv.put_sym(x, y, th["trim"] if d < 5.9 else th["trim_dark"])
    # 가슴 판금 가로선
    for y in (39, 46):
        for x in range(0, 32):
            dx = CX - x
            if cv.filled(x, y) and dx <= chest_inside(set_id, y) - 1.5:
                cv.put_sym(x, y, mix(cv.rgb[y][x], th["outline"], 0.5))
    # 허리 벨트 밴드
    paint_band(cv, 50, 53, th["trim"], th["trim_dark"], mix(th["trim"], (255, 255, 255), 0.35))
    # 중앙 세로 이음선
    for y in range(20, 50):
        if cv.filled(31, y):
            cv.put_sym(31, y, mix(cv.rgb[y][31], th["outline"], 0.35))

    # 가슴 문양
    draw_motif(cv, set_id, 31, 31, scale=1.0, variant="chest")

    cv.inner_outline(th["outline"], bottom_col=mix(th["outline"], th["ramp"][1], 0.35))


def draw_leggings(cv, set_id):
    th = THEMES[set_id]
    for y in range(SIZE):
        w = leggings_inside(set_id, y)
        if w <= 0:
            continue
        for x in range(0, 32):
            dx = CX - x
            if dx > w + 1e-6:
                continue
            # 다리 안쪽(dx<2.6)은 실루엣 밖
            if y >= 26 and dx < 2.6:
                continue
            t = base_t(y, 9, 56, dx, w)
            cv.put_sym(x, y, ramp_color(th["ramp"], t))

    # 벨트 밴드 (허리)
    paint_band(cv, 12, 16, th["trim"], th["trim_dark"], mix(th["trim"], (255, 255, 255), 0.35))
    # 허리 버클 (가운데 문양)
    draw_motif(cv, set_id, 31, 14, scale=0.55, variant="belt")
    # 세로 이음선 (다리 바깥 판금)
    for y in range(28, 54):
        for x in range(0, 32):
            dx = CX - x
            if cv.filled(x, y) and abs(dx - 12.5) < 0.6 and y % 2 == 0:
                cv.put_sym(x, y, mix(cv.rgb[y][x], th["outline"], 0.35))
    # 무릎 판금 (양쪽 다리)
    for y in range(33, 41):
        for x in range(0, 32):
            dx = CX - x
            if cv.filled(x, y) and 6.5 <= dx <= 19.0 and (y in (33, 40) or dx in (6.5, 19.0)):
                cv.put_sym(x, y, th["trim"] if y == 33 else th["trim_dark"])
    draw_motif(cv, set_id, 18, 37, scale=0.55, variant="knee")

    cv.inner_outline(th["outline"], bottom_col=mix(th["outline"], th["ramp"][1], 0.35))


def draw_boots(cv, set_id):
    th = THEMES[set_id]
    for y in range(SIZE):
        for x in range(0, 32):
            dx = CX - x
            # 왼쪽 부츠 하나: dx 3.0..21.5
            inside = False
            if 11 <= y <= 23:      # 접힌 커프
                inside = 3.6 <= dx <= 21.0
            if 23 < y <= 41:       # 발목 통
                inside = inside or (5.6 <= dx <= 19.4)
            if 41 <= y <= 56:      # 발등/코
                tail = max(0.0, y - 49.0)
                lo = 3.0 + tail * 0.30
                hi = 21.5 - tail * 0.35
                inside = inside or (lo <= dx <= hi)
            if not inside:
                continue
            w = 21.5 if y <= 41 else max(1.0, 21.5 - max(0.0, y - 49.0) * 0.35)
            t = base_t(y, 11, 56, dx, w)
            cv.put_sym(x, y, ramp_color(th["ramp"], t))

    # 커프 밴드 (y 11..15) + 발목 밴드(y 23..26)
    paint_band(cv, 11, 14, th["trim"], th["trim_dark"], mix(th["trim"], (255, 255, 255), 0.35))
    paint_band(cv, 22, 24, th["trim_dark"], th["outline"], None)
    # 밑창
    for y in range(53, 57):
        for x in range(0, 32):
            if cv.filled(x, y):
                cv.put_sym(x, y, mix(th["outline"], th["ramp"][1], 0.45))
    # 발등 장식 점 (문양 작게)
    draw_motif(cv, set_id, 12, 34, scale=0.5, variant="boot")

    cv.inner_outline(th["outline"], bottom_col=mix(th["outline"], th["ramp"][1], 0.3))


def draw_motif(cv, set_id, cx, cy, scale=1.0, variant="chest"):
    """세트별 문양 — flame: 불꽃 다이아 · earth: 황금 균열 코어 · storm: 번개 · frost: 얼음 결정."""
    th = THEMES[set_id]
    if set_id == "flame":
        fill_diamond(cv, cx + 0.5, cy, 8.5 * scale, 9.5 * scale,
                     ((150, 36, 20), th["accent"], th["accent_light"], th["glow"]), sym=True)
    elif set_id == "earth":
        fill_diamond(cv, cx + 0.5, cy, 7.5 * scale, 8.5 * scale,
                     (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
        # 가운데 균열선
        for i in range(-int(5 * scale), int(5 * scale) + 1):
            xx = int(cx) + (1 if (i // 2) % 2 == 0 else 0)
            yy = int(cy) + i
            if 0 <= xx < 32 and cv.filled(xx, yy):
                cv.put_sym(xx, yy, th["accent_dark"])
    elif set_id == "storm":
        # 번개 문양 (지그재그 굵은 선)
        pts = [(cx + 4.5 * scale, cy - 9.0 * scale), (cx - 2.0 * scale, cy + 0.2 * scale),
               (cx + 4.0 * scale, cy + 0.2 * scale), (cx - 4.0 * scale, cy + 9.5 * scale)]
        stroke_line(cv, pts, (th["accent"], th["accent_light"], th["glow"]), thick=max(0.9, 2.4 * scale), sym=True)
    elif set_id == "frost":
        fill_diamond(cv, cx + 0.5, cy, 6.0 * scale, 9.5 * scale,
                     (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
        # 좌우 작은 결정
        for side in (-1, 1):
            dx0 = cx + 0.5 + side * 8.5 * scale
            if side == -1 or True:
                fill_diamond(cv, dx0, cy + 1.5 * scale, 3.0 * scale, 4.6 * scale,
                             (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]))


def make_icon(set_id, slot):
    cv = IconCanvas()
    if slot == "helmet":
        draw_helmet(cv, set_id)
    elif slot == "chestplate":
        draw_chestplate(cv, set_id)
    elif slot == "leggings":
        draw_leggings(cv, set_id)
    else:
        draw_boots(cv, set_id)

    # 세트별 균열/번개/서리 장식선 (실루엣 안쪽에만)
    th = THEMES[set_id]
    if set_id == "flame":
        if slot == "chestplate":
            stroke_line(cv, [(24, 22), (18, 26), (14, 23), (8, 27)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
            stroke_line(cv, [(22, 43), (17, 46), (13, 43)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "leggings":
            stroke_line(cv, [(20, 27), (17, 31), (20, 35)], (th["accent_dark"], th["accent"], None), 0.9)
            stroke_line(cv, [(16, 44), (14, 48), (17, 52)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
        elif slot == "boots":
            stroke_line(cv, [(15, 27), (12, 32), (15, 37)], (th["accent_dark"], th["accent"], None), 0.9)
            stroke_line(cv, [(16, 44), (13, 48), (15, 51)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "helmet":
            stroke_line(cv, [(19, 18), (16, 22), (19, 26)], (th["accent_dark"], th["accent"], None), 0.9)
    elif set_id == "earth":
        if slot == "chestplate":
            stroke_line(cv, [(23, 23), (17, 27), (12, 24), (7, 29)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
            stroke_line(cv, [(21, 42), (16, 45), (12, 42)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "leggings":
            stroke_line(cv, [(19, 26), (16, 30), (19, 34)], (th["accent_dark"], th["accent"], None), 0.9)
            stroke_line(cv, [(15, 44), (13, 48), (16, 52)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "boots":
            stroke_line(cv, [(15, 28), (12, 32), (15, 36)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "helmet":
            stroke_line(cv, [(19, 17), (16, 21), (19, 25)], (th["accent_dark"], th["accent"], None), 0.9)
    elif set_id == "storm":
        if slot == "chestplate":
            stroke_line(cv, [(22, 20), (18, 24), (21, 27)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
            stroke_line(cv, [(21, 41), (17, 44), (20, 48)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "leggings":
            stroke_line(cv, [(19, 27), (16, 31), (19, 34)], (th["accent_dark"], th["accent"], None), 0.9)
            stroke_line(cv, [(16, 43), (14, 47), (17, 51)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
        elif slot == "boots":
            stroke_line(cv, [(14, 27), (12, 31), (15, 35)], (th["accent_dark"], th["accent"], None), 0.9)
            stroke_line(cv, [(16, 43), (13, 47), (15, 50)], (th["accent_dark"], th["accent"], None), 0.9)
        elif slot == "helmet":
            stroke_line(cv, [(20, 16), (17, 20), (20, 24)], (th["accent_dark"], th["accent"], th["accent_light"]), 0.9)
    elif set_id == "frost":
        if slot == "chestplate":
            fill_diamond(cv, 22.0, 22.0, 3.0, 3.0, (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
            fill_diamond(cv, 16.5, 44.0, 2.6, 2.8, (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
        elif slot == "leggings":
            fill_diamond(cv, 19.0, 45.5, 2.8, 3.4, (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
        elif slot == "boots":
            fill_diamond(cv, 15.0, 31.0, 2.6, 3.2, (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)
        elif slot == "helmet":
            fill_diamond(cv, 19.0, 20.0, 2.6, 3.0, (th["accent_dark"], th["accent"], th["accent_light"], th["glow"]), sym=True)

    return cv.to_image()


# ---------------------------------------------------------------------------
# 3D 착용 레이어 (64x32) — 바닐라 휴머노이드 갑옷 레이어 UV
# ---------------------------------------------------------------------------
LAYER_W, LAYER_H = 64, 32

# (x0, y0, w, h, face) — 바닐라 플레이어/갑옷 64x32 UV 표
HEAD_FACES = [
    (8, 0, 8, 8, "top"), (16, 0, 8, 8, "bottom"),
    (0, 8, 8, 8, "right"), (8, 8, 8, 8, "front"), (16, 8, 8, 8, "left"), (24, 8, 8, 8, "back"),
]
BODY_FACES = [
    (20, 16, 8, 4, "top"), (28, 16, 8, 4, "bottom"),
    (16, 20, 4, 12, "right"), (20, 20, 8, 12, "front"), (28, 20, 4, 12, "left"), (32, 20, 8, 12, "back"),
]
ARM_FACES = [
    (44, 16, 4, 4, "top"), (48, 16, 4, 4, "bottom"),
    (40, 20, 4, 12, "right"), (44, 20, 4, 12, "front"), (48, 20, 4, 12, "left"), (52, 20, 4, 12, "back"),
]
LEG_R_FACES = [
    (4, 16, 4, 4, "top"), (8, 16, 4, 4, "bottom"),
    (0, 20, 4, 12, "right"), (4, 20, 4, 12, "front"), (8, 20, 4, 12, "left"), (12, 20, 4, 12, "back"),
]
LEG_L_FACES = [
    (20, 16, 4, 4, "top"), (24, 16, 4, 4, "bottom"),
    (16, 20, 4, 12, "right"), (20, 20, 4, 12, "front"), (24, 20, 4, 12, "left"), (28, 20, 4, 12, "back"),
]


class LayerCanvas:
    def __init__(self):
        self.rgb = [[None] * LAYER_W for _ in range(LAYER_H)]

    def put(self, x, y, c):
        if 0 <= x < LAYER_W and 0 <= y < LAYER_H:
            self.rgb[y][x] = c

    def get(self, x, y):
        if 0 <= x < LAYER_W and 0 <= y < LAYER_H:
            return self.rgb[y][x]
        return None

    def to_image(self):
        img = Image.new("RGBA", (LAYER_W, LAYER_H), (0, 0, 0, 0))
        px = img.load()
        for y in range(LAYER_H):
            for x in range(LAYER_W):
                c = self.rgb[y][x]
                if c is not None:
                    px[x, y] = (max(0, min(255, int(c[0]))), max(0, min(255, int(c[1]))),
                                max(0, min(255, int(c[2]))), 255)
        return img


FACE_T = {"top": 0.82, "front": 0.52, "right": 0.46, "left": 0.46, "back": 0.36, "bottom": 0.24,
          "outer": 0.56, "inner": 0.30}


def layer_pixel(theme_id, part, face, u, v, abs_y, layer_name):
    """part: helmet|chest|arm|boots|leggings_pelvis|leggings|(boot cuff...) · u,v in [0,1]."""
    th = THEMES[theme_id]
    t = FACE_T.get(face, 0.5)
    t += 0.16 * (0.5 - v)  # 위쪽이 밝게
    # 형태 음영 (가운데 살짝 밝게)
    t += 0.08 * math.exp(-((u - 0.45) / 0.30) ** 2) - 0.06
    col = ramp_color(th["ramp"], clamp(t))

    accent, light, dark, glow = th["accent"], th["accent_light"], th["accent_dark"], th["glow"]
    trim, trim_dark = th["trim"], th["trim_dark"]

    def band(v0, v1, c, cd, cl=None):
        if v0 <= v <= v1:
            if cl is not None and v0 <= v <= v0 + 0.08:
                return cl
            return cd if v >= v1 - 0.08 else c
        return None

    # 문양 함수 (세트별) — 정면/뒷면/옆면 공통, 좌우 대칭(sin 대신 |u-0.5| 사용)
    def motif(uc, vc, width=0.07):
        du = abs(u - uc)
        return du < width and abs(v - vc) < 0.06

    if part == "helmet":
        # 이마 트림 밴드 (전·측·후면)
        if face in ("front", "left", "right", "back"):
            c = band(0.56, 0.70, trim, trim_dark, mix(trim, (255, 255, 255), 0.4))
            if c is not None:
                return c
        # 정수리 문양 줄무늬 (top face)
        if face == "top":
            if theme_id == "frost":
                if abs(u - 0.5) < 0.22:
                    return mix(light, glow, clamp(1.0 - abs(u - 0.5) * 3))
            elif theme_id == "storm":
                if abs(u - 0.5) < 0.14:
                    return mix(accent, light, 0.5)
            else:
                if abs(u - 0.5) < 0.16:
                    return mix(accent, dark, 0.3)
        # 전면 중앙 문양 (이마 위)
        if face == "front":
            if theme_id == "flame" and abs(u - 0.5) < 0.20 and 0.24 < v < 0.46:
                return mix(accent, light, clamp(1.0 - abs(v - 0.33) * 4))
            if theme_id == "earth" and abs(u - 0.5) < 0.24 and 0.26 < v < 0.44:
                return mix(dark, accent, clamp(1.0 - abs(v - 0.35) * 4))
            if theme_id == "storm":
                if abs((u - 0.5) - 0.12 * math.sin((v - 0.18) * 14.0)) < 0.07 and 0.16 < v < 0.54:
                    return mix(accent, light, 0.6)
            if theme_id == "frost" and abs(u - 0.5) < 0.2 and 0.18 < v < 0.52:
                return mix(light, glow, clamp(1.0 - abs(u - 0.5) * 4))
        # 후면 문양 (세로 줄)
        if face == "back" and abs(u - 0.5) < 0.12 and 0.18 < v < 0.52:
            return mix(dark, accent, 0.6)
        # 뺨/옆면 판금
        if face in ("left", "right") and v > 0.72 and v < 0.82:
            return mix(th["outline"], col, 0.45)

    elif part == "chest":
        # 깃(목) 트림
        if face in ("front", "back", "left", "right") and v < 0.10:
            return trim
        if face == "top":
            # 어깨 윗면 — 가운데 목 둘레
            if 0.24 < u < 0.76 and 0.20 < v < 0.80:
                return mix(th["outline"], th["ramp"][0], 0.5)
            return mix(trim, col, 0.35)
        # 벨트 트림
        c = band(0.82, 0.94, trim, trim_dark, mix(trim, (255, 255, 255), 0.4))
        if c is not None and face != "bottom":
            return c
        if face == "front":
            # 가슴 문양
            if theme_id == "flame":
                dd = abs(u - 0.5) / 0.24 + abs(v - 0.42) / 0.30
                if dd <= 1.0:
                    return mix(accent, light, clamp(1.0 - dd)) if dd > 0.45 else glow
            elif theme_id == "earth":
                dd = abs(u - 0.5) / 0.22 + abs(v - 0.42) / 0.28
                if dd <= 1.0:
                    return accent if dd > 0.4 else accent_light
            elif theme_id == "storm":
                if abs((u - 0.5) - 0.16 * math.sin((v - 0.18) * 9.5)) < 0.075 and 0.16 < v < 0.78:
                    return light if abs(u - 0.5) < 0.08 else accent
            elif theme_id == "frost":
                if abs(u - 0.5) / 0.20 + abs(v - 0.42) / 0.34 <= 1.0:
                    return glow if abs(u - 0.5) < 0.07 else light
                if abs(u - 0.5) < 0.30 and 0.14 < v < 0.24:
                    return mix(light, accent, 0.3)
        if face in ("left", "right"):
            # 옆구리 판금 이음
            if 0.38 < v < 0.52:
                return mix(trim_dark, col, 0.3)
        if face == "back":
            if theme_id == "storm" and abs((u - 0.5) - 0.14 * math.sin((v - 0.2) * 10.0)) < 0.07 and 0.14 < v < 0.78:
                return accent
            if theme_id == "flame" and abs((u - 0.5) - 0.16 * math.sin((v - 0.15) * 8.0)) < 0.06 and 0.14 < v < 0.78:
                return accent
            if theme_id == "earth" and abs(u - 0.5) < 0.28 and 0.30 < v < 0.56:
                return accent
            if theme_id == "frost" and abs(u - 0.5) < 0.16 and 0.20 < v < 0.66:
                return light

    elif part == "arm":
        # 견갑(어깨 윗부분) 트림
        if face == "top":
            return mix(trim, col, 0.35)
        if face in ("front", "back", "left", "right"):
            c = band(0.0, 0.20, trim, trim_dark, mix(trim, (255, 255, 255), 0.4))
            if c is not None:
                return c
            # 손목 커프
            c = band(0.80, 0.96, trim_dark, th["outline"], None)
            if c is not None:
                return c
            # 세트 문양 띠 (팔 바깥)
            if face in ("right", "left") and 0.36 < v < 0.68:
                if theme_id == "flame" and abs((v - 0.5) - 0.10 * math.sin(u * 9.0)) < 0.09:
                    return accent
                if theme_id == "earth" and 0.42 < v < 0.62:
                    return accent
                if theme_id == "storm" and abs((u - 0.5) - 0.25 * math.sin(v * 12.0)) < 0.16:
                    return accent
                if theme_id == "frost" and 0.40 < v < 0.62 and 0.15 < u < 0.85:
                    return light

    elif part == "leggings":
        # 다리 전체를 덮는 레깅스 — 무릎 위 허벅지 띠 + 무릎 문양
        c = band(0.04, 0.16, trim, trim_dark, mix(trim, (255, 255, 255), 0.4))
        if c is not None and face != "bottom":
            return c
        if face in ("front", "back", "left", "right") and 0.46 < v < 0.66:
            if theme_id == "flame" and abs((v - 0.56) - 0.08 * math.sin(u * 9.0 + 1.0)) < 0.08:
                return accent
            if theme_id == "earth" and 0.50 < v < 0.62:
                return accent
            if theme_id == "storm" and abs((u - 0.5) - 0.22 * math.sin((v - 0.46) * 14.0)) < 0.12:
                return accent
            if theme_id == "frost" and 0.48 < v < 0.64:
                return light
        # 발목 커프
        c = band(0.84, 0.97, trim_dark, th["outline"], None)
        if c is not None and face != "bottom":
            return c
        if face == "top":
            return mix(trim, col, 0.35)

    elif part == "pelvis":
        # 레깅스 허리 부분 (몸통 아래쪽) — 벨트 트림이 맨 위(허리)에 옴
        if face == "bottom":
            return mix(th["outline"], th["ramp"][1], 0.5)
        c = band(0.0, 0.45, trim, trim_dark, mix(trim, (255, 255, 255), 0.35))
        if c is not None:
            return c
        return mix(col, th["ramp"][0], 0.25)

    elif part == "boots":
        # 부츠 — 바닥 6행만 덮음 (leg faces v 0.5..1.0), 위쪽(무릎 ~ v<0.5)은 레깅스
        if face == "bottom":
            return mix(th["outline"], th["ramp"][1], 0.45)
        if v < 0.50:
            return None  # 레깅스 레이어가 덮는 영역
        if v < 0.62:
            return trim if v > 0.54 else trim_dark  # 커프
        if face in ("front",):
            if theme_id == "storm" and abs((u - 0.5) - 0.2 * math.sin((v - 0.62) * 10)) < 0.14 and v > 0.66:
                return accent
            if theme_id == "flame" and 0.72 < v < 0.95 and abs(u - 0.5) < 0.28:
                return accent
            if theme_id == "frost" and 0.70 < v < 0.92 and abs(u - 0.5) < 0.22:
                return light
            if theme_id == "earth" and 0.74 < v < 0.86:
                return accent
        if face == "top":
            return None
    return col


def paint_layer_face(layer, rects, theme_id, part, layer_name, extra=None):
    x0, y0, w, h, face = rects
    for j in range(h):
        for i in range(w):
            v = (j + 0.5) / h
            u = (i + 0.5) / w
            y_abs = y0 + j
            px = layer_pixel(theme_id, part, face, u, v, y_abs, layer_name)
            if part == "boots" and face not in ("bottom",):
                # 부츠는 발/발목 아래 7행만 그리기 (위는 레이어1 비움 → 레깅스/맨살)
                if j < h // 2:
                    continue
            if px is not None:
                layer.put(x0 + i, y0 + j, px)


def make_layer_humanoid(set_id):
    """humanoid/{set}.png — 투구·흉갑·부츠 (64x32)."""
    layer = LayerCanvas()
    # 투구 (머리 전면)
    for rect in HEAD_FACES:
        paint_layer_face(layer, rect, set_id, "helmet", "humanoid")
    # 흉갑 (몸통 + 양팔 — 64x32 는 팔 영역 하나를 좌우 대칭 사용)
    for rect in BODY_FACES:
        paint_layer_face(layer, rect, set_id, "chest", "humanoid")
    for rect in ARM_FACES:
        paint_layer_face(layer, rect, set_id, "arm", "humanoid")
    # 부츠 (양쪽 다리 아래쪽)
    for rect in LEG_R_FACES + LEG_L_FACES:
        paint_layer_face(layer, rect, set_id, "boots", "humanoid")
    return layer.to_image()


def make_layer_leggings(set_id):
    """humanoid_leggings/{set}.png — 레깅스 (다리 전체 + 몸통 허리) (64x32)."""
    layer = LayerCanvas()
    # 몸통 아래(허리) — body faces 의 아래쪽 4행만
    for (x0, y0, w, h, face) in BODY_FACES:
        if face == "bottom":
            for j in range(h):
                for i in range(w):
                    layer.put(x0 + i, y0 + j, layer_pixel(set_id, "pelvis", face, (i + 0.5) / w, (j + 0.5) / h, y0 + j, "leggings"))
            continue
        # 몸통 면의 아래쪽 4행만 레깅스 허리띠 영역
        for j in range(h - 4, h):
            for i in range(w):
                v = (j + 0.5) / h
                layer.put(x0 + i, y0 + j, layer_pixel(set_id, "pelvis", face, (i + 0.5) / w, (j + 0.5) / h, y0 + j, "leggings"))
    for rect in LEG_R_FACES + LEG_L_FACES:
        paint_layer_face(layer, rect, set_id, "leggings", "humanoid_leggings")
    return layer.to_image()


# ---------------------------------------------------------------------------
# JSON
# ---------------------------------------------------------------------------
def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")


def write_item_jsons(root):
    for set_id in SETS:
        # equipment/{set}.json — 바닐라 공식 equippable equipment asset
        write_json(os.path.join(root, "assets", "roymc", "equipment", f"{set_id}.json"), {
            "layers": {
                "humanoid": [{"texture": f"roymc:{set_id}"}],
                "humanoid_leggings": [{"texture": f"roymc:{set_id}"}],
            }
        })
        for slot in SLOTS:
            name = f"{set_id}_{slot}"
            write_json(os.path.join(root, "assets", "roymc", "items", f"{name}.json"), {
                "model": {
                    "type": "minecraft:model",
                    "model": f"roymc:item/armor/{name}",
                }
            })
            write_json(os.path.join(root, "assets", "roymc", "models", "item", "armor", f"{name}.json"), {
                "parent": "minecraft:item/generated",
                "textures": {
                    "layer0": f"roymc:item/armor/{name}",
                },
            })


# ---------------------------------------------------------------------------
# 프리뷰 시트
# ---------------------------------------------------------------------------
def compose_front_figure(humanoid, leggings):
    """레이어 2장을 앞면 기준으로 합성한 휴머노이드 착용 미리보기 (16x32 px)."""
    fig = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    hp, lp = humanoid.load(), leggings.load()

    def put(x, y, col):
        if col is not None and col[3] > 0:
            fig.putpixel((x, y), col)

    # 머리 (layer1 8x8 front)
    for j in range(8):
        for i in range(8):
            put(4 + i, j, hp[8 + i, 8 + j])
    # 몸통 (layer2 아래 4행 우선, 나머지 layer1)
    for j in range(12):
        for i in range(8):
            c2 = lp[20 + i, 20 + j]
            put(4 + i, 8 + j, c2 if c2[3] > 0 else hp[20 + i, 20 + j])
    # 팔 (오른팔 layer1 front, 왼팔은 좌우 반전)
    for j in range(12):
        for i in range(4):
            put(i, 8 + j, hp[44 + i, 20 + j])
            put(12 + i, 8 + j, hp[44 + (3 - i), 20 + j])
    # 다리 (layer2 위에 layer1 부츠 덮어쓰기)
    for j in range(12):
        for i in range(4):
            for (lx, rx, px) in ((4, 20, 4), (20, 4, 12)):
                pass
    for j in range(12):
        for i in range(4):
            c2r = lp[4 + i, 20 + j]
            c1r = hp[4 + i, 20 + j]
            put(4 + i, 20 + j, c1r if c1r[3] > 0 else c2r)
            c2l = lp[20 + i, 20 + j]
            c1l = hp[20 + i, 20 + j]
            put(12 + i, 20 + j, c1l if c1l[3] > 0 else c2l)
    return fig


def build_preview(icon_imgs, layer_imgs, out_path):
    """4세트 x 4부위 인벤 아이콘(2x) + 4세트 착용 레이어(2x) + 착용 앞면 합성(4x)."""
    cell = 144
    pad = 16
    head_h = 46
    right_w = 300
    sheet_w = pad * 2 + cell * 4 + right_w
    sheet_h = head_h + pad + len(SETS) * (cell + 16) + 24
    img = Image.new("RGB", (sheet_w, sheet_h), (32, 32, 36))
    d = ImageDraw.Draw(img)
    d.text((pad, 12), "RoyMC resourcepack v2.6.0 - Legendary Armor 4 sets: 16 icons (64x64, 2x) | right: worn front figure (4x) + raw layers humanoid/leggings (2x)", fill=(235, 235, 240))

    def slot_bg(x, y, w, h):
        d.rectangle([x, y, x + w, y + h], fill=(139, 139, 139))

    cols = ["helmet", "chestplate", "leggings", "boots"]
    for r, set_id in enumerate(SETS):
        y0 = head_h + pad + r * (cell + 16)
        d.text((pad, y0 - 14), SET_LABEL[set_id], fill=(230, 220, 170))
        for c, slot in enumerate(cols):
            x0 = pad + c * cell
            slot_bg(x0 + 8, y0 + 6, 128, 128)
            icon = icon_imgs[(set_id, slot)].resize((128, 128), Image.NEAREST)
            img.paste(icon, (x0 + 8, y0 + 6), icon)
        lx = pad + cell * 4 + 6
        h_img = layer_imgs[(set_id, "humanoid")]
        l_img = layer_imgs[(set_id, "leggings")]
        # 착용 앞면 합성 4x (64x128)
        slot_bg(lx, y0 + 2, 72, 136)
        fig = compose_front_figure(h_img, l_img).resize((64, 128), Image.NEAREST)
        img.paste(fig, (lx + 4, y0 + 6), fig)
        # 원본 레이어 2x (128x64) 두 장 세로
        sx = lx + 80
        slot_bg(sx, y0 + 2, 136, 70)
        img.paste(h_img.resize((128, 64), Image.NEAREST), (sx + 4, y0 + 5), h_img.resize((128, 64), Image.NEAREST))
        slot_bg(sx, y0 + 76, 136, 70)
        img.paste(l_img.resize((128, 64), Image.NEAREST), (sx + 4, y0 + 79), l_img.resize((128, 64), Image.NEAREST))
    img.save(out_path)
    return out_path


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = os.path.abspath(args[0]) if args else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    preview_path = "/workspace/tmp/legendary_armor_v260.png"
    for i, a in enumerate(sys.argv):
        if a == "--preview" and i + 1 < len(sys.argv):
            preview_path = sys.argv[i + 1]
    tex_icon = os.path.join(root, "assets", "roymc", "textures", "item", "armor")
    tex_h = os.path.join(root, "assets", "roymc", "textures", "entity", "equipment", "humanoid")
    tex_l = os.path.join(root, "assets", "roymc", "textures", "entity", "equipment", "humanoid_leggings")
    os.makedirs(tex_icon, exist_ok=True)
    os.makedirs(tex_h, exist_ok=True)
    os.makedirs(tex_l, exist_ok=True)

    icons = {}
    layers = {}
    for set_id in SETS:
        for slot in SLOTS:
            im = make_icon(set_id, slot)
            im.save(os.path.join(tex_icon, f"{set_id}_{slot}.png"))
            icons[(set_id, slot)] = im
        h = make_layer_humanoid(set_id)
        l = make_layer_leggings(set_id)
        h.save(os.path.join(tex_h, f"{set_id}.png"))
        l.save(os.path.join(tex_l, f"{set_id}.png"))
        layers[(set_id, "humanoid")] = h
        layers[(set_id, "leggings")] = l
    write_item_jsons(root)
    build_preview(icons, layers, preview_path)
    print(f"생성 완료: 아이콘 {len(icons)} · 레이어 {len(layers)} · JSON items/models 16+16 · equipment 4")
    print(f"프리뷰: {preview_path}")


if __name__ == "__main__":
    main()
