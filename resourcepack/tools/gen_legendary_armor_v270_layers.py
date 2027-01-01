#!/usr/bin/env python3
"""v2.7.0 전설 방어구 3D 착용 레이어(64x32) 생성기 — 하이판타지 디테일판.

사용법:
    python3 resourcepack/tools/gen_legendary_armor_v270_layers.py [리소스팩 루트=resourcepack]

생성 파일 8장:
  assets/roymc/textures/entity/equipment/humanoid/{flame|earth|storm|frost}.png          (투구·흉갑·팔·부츠)
  assets/roymc/textures/entity/equipment/humanoid_leggings/{flame|earth|storm|frost}.png (허리·레깅스)

- 바닐라 64x32 휴머노이드 UV(오른팔·오른다리 영역만; 왼쪽은 렌더러가 미러) 100% 정확.
- 세트별 판금 명암(면별 광원·세로 그라데이션·베벨) + 장식 트림 + 속성 발광 문양(가슴 코어·관자 눈·견갑·무릎·부츠).
- 반투명 0% (alpha 255/0) · 결정적(난수 없음 → 재실행 시 바이트 동일).
- v2.6.0 의 왼다리 UV(16..31) 충돌 버그를 제거하고 오른다리 미러 방식으로 바로잡음.
"""
from __future__ import annotations

import os
import sys

from PIL import Image

W, H = 64, 32

# ------------------------------------------------------------------ 팔레트
PALETTES = {
    "flame": {
        "O": (16, 12, 14),
        "ramp": [(34, 28, 32), (56, 48, 54), (82, 72, 78), (112, 100, 104), (150, 136, 136)],
        "trim_d": (94, 54, 22), "trim": (152, 94, 36), "trim_l": (234, 176, 76),
        "acc_d": (178, 58, 14), "acc": (240, 104, 24), "acc_l": (255, 168, 56),
        "glow": (255, 222, 122), "eye": (255, 240, 160),
        "plume_d": (98, 24, 26), "plume": (168, 46, 36), "plume_l": (214, 74, 48),
    },
    "earth": {
        "O": (18, 16, 18),
        "ramp": [(42, 40, 38), (62, 60, 56), (86, 82, 76), (116, 110, 100), (152, 146, 132)],
        "trim_d": (94, 64, 22), "trim": (146, 104, 34), "trim_l": (242, 202, 98),
        "acc_d": (168, 120, 36), "acc": (226, 176, 62), "acc_l": (255, 226, 132),
        "glow": (255, 244, 178), "eye": (255, 228, 124),
        "plume_d": (120, 84, 28), "plume": (196, 146, 44), "plume_l": (255, 220, 120),
    },
    "storm": {
        "O": (10, 16, 38),
        "ramp": [(20, 30, 64), (30, 46, 92), (42, 62, 122), (64, 90, 160), (108, 138, 204)],
        "trim_d": (68, 80, 118), "trim": (112, 124, 162), "trim_l": (212, 224, 248),
        "acc_d": (40, 128, 214), "acc": (88, 190, 250), "acc_l": (142, 236, 255),
        "glow": (240, 251, 255), "eye": (226, 250, 255),
        "plume_d": (60, 74, 118), "plume": (110, 124, 164), "plume_l": (216, 228, 250),
    },
    "frost": {
        "O": (24, 46, 90),
        "ramp": [(56, 104, 164), (80, 134, 194), (108, 166, 222), (150, 202, 244), (200, 232, 252)],
        "trim_d": (100, 128, 174), "trim": (154, 180, 218), "trim_l": (240, 249, 255),
        "acc_d": (86, 160, 220), "acc": (138, 208, 250), "acc_l": (188, 234, 255),
        "glow": (250, 255, 255), "eye": (238, 252, 255),
        "plume_d": (150, 194, 232), "plume": (196, 232, 254), "plume_l": (252, 255, 255),
    },
}

FACE_LIGHT = {"top": 0.80, "front": 0.46, "right": 0.34, "left": 0.30, "back": 0.26, "bottom": 0.10}


def clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else hi if v > hi else v


def mix(c1, c2, t):
    t = clamp(t)
    return tuple(int(round(c1[i] + (c2[i] - c1[i]) * t)) for i in range(3))


def ramp_color(ramp, t):
    t = clamp(t) * (len(ramp) - 1)
    i = min(len(ramp) - 2, int(t))
    return mix(ramp[i], ramp[i + 1], t - i)


def scale(c, f):
    return tuple(int(clamp(v * f, 0, 255)) for v in c)


class Painter:
    def __init__(self, set_id):
        self.id = set_id
        self.p = PALETTES[set_id]
        self.cv = [[None] * W for _ in range(H)]

    # ---- 기본 판금 픽셀 (면별 광원 + 세로 그라데이션 + 베벨) ----
    def base(self, face, i, j, w, h, bias=0.0):
        light = FACE_LIGHT[face]
        v = (j + 0.5) / h
        u = (i + 0.5) / w
        t = light + 0.22 * (0.5 - v) - 0.04 * abs(u - 0.5) * 2 + bias
        if j == 0:
            t += 0.08
        if j == h - 1:
            t -= 0.14
        if i == 0 or i == w - 1:
            t -= 0.07
        return ramp_color(self.p["ramp"], clamp(t))

    def trim(self, face, i, j, w, h, kind="mid"):
        p = self.p
        light = FACE_LIGHT[face] + 0.22 * (0.5 - (j + 0.5) / h)
        t = 0.02 + light * 0.72
        if kind == "light":
            t += 0.20
        elif kind == "dark":
            t -= 0.22
        if i == 0 or i == w - 1:
            t -= 0.10
        t = clamp(t)
        if t < 0.5:
            return mix(p["trim_d"], p["trim"], t * 2)
        return mix(p["trim"], p["trim_l"], (t - 0.5) * 2)

    def acc(self, face, i, j, w, h, level="mid"):
        p = self.p
        light = FACE_LIGHT[face] + 0.20 * (0.5 - (j + 0.5) / h)
        t = clamp(0.06 + light * 0.78 + {"dark": -0.28, "mid": 0.0, "light": 0.22}[level])
        if t < 0.5:
            return mix(p["acc_d"], p["acc"], t * 2)
        return mix(p["acc"], p["acc_l"], (t - 0.5) * 2)

    def glow(self, face, level=1.0):
        p = self.p
        f = clamp(FACE_LIGHT[face] * 0.5 + 0.55) * level
        return mix(p["acc_l"], p["glow"], clamp(f))

    def put(self, x, y, c):
        if 0 <= x < W and 0 <= y < H and c is not None:
            self.cv[y][x] = c

    def to_image(self):
        im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        px = im.load()
        for y in range(H):
            for x in range(W):
                c = self.cv[y][x]
                if c is not None:
                    px[x, y] = (c[0], c[1], c[2], 255)
        return im


# 바닐라 64x32 휴머노이드 UV (오른팔·오른다리 영역만; 왼쪽은 렌더러가 미러)
HEAD_FACES = {"top": (8, 0, 8, 8), "bottom": (16, 0, 8, 8),
              "right": (0, 8, 8, 8), "front": (8, 8, 8, 8), "left": (16, 8, 8, 8), "back": (24, 8, 8, 8)}
BODY_FACES = {"top": (20, 16, 8, 4), "bottom": (28, 16, 8, 4),
              "right": (16, 20, 4, 12), "front": (20, 20, 8, 12), "left": (28, 20, 4, 12), "back": (32, 20, 8, 12)}
ARM_FACES = {"top": (44, 16, 4, 4), "bottom": (48, 16, 4, 4),
             "right": (40, 20, 4, 12), "front": (44, 20, 4, 12), "left": (48, 20, 4, 12), "back": (52, 20, 4, 12)}
LEG_FACES = {"top": (4, 16, 4, 4), "bottom": (8, 16, 4, 4),
             "right": (0, 20, 4, 12), "front": (4, 20, 4, 12), "left": (8, 20, 4, 12), "back": (12, 20, 4, 12)}


# ------------------------------------------------------------------ 머리(투구)
def paint_head(pt):
    sid = pt.id
    # top (8x8): 왕관/볏 능선
    x0, y0, w, h = HEAD_FACES["top"]
    for j in range(h):
        for i in range(w):
            c = pt.base("top", i, j, w, h)
            if sid == "flame":
                if i in (2, 3, 4, 5):
                    t = 0.5 + 0.35 * (j / 7.0) - 0.15 * abs(i - 3.5) / 1.5
                    c = mix(pt.p["plume_d"], pt.p["plume_l"], t)
                    if i in (2, 5):
                        c = mix(c, pt.p["O"], 0.35)
                elif i in (1, 6):
                    c = pt.trim("top", i, j, w, h)
            elif sid == "earth":
                if i in (2, 3, 4, 5):
                    c = pt.trim("top", i, j, w, h, "light") if j % 2 == 0 else pt.acc("top", i, j, w, h)
                elif i in (1, 6):
                    c = pt.trim("top", i, j, w, h)
            elif sid == "storm":
                if i in (2, 3, 4, 5):
                    c = pt.trim("top", i, j, w, h, "light")
                elif i in (1, 6):
                    c = pt.trim("top", i, j, w, h)
            else:  # frost
                if i in (2, 3, 4, 5):
                    c = pt.glow("top") if (i in (3, 4) and j % 2 == 0) else pt.trim("top", i, j, w, h, "light")
                elif i in (1, 6):
                    c = pt.trim("top", i, j, w, h)
            pt.put(x0 + i, y0 + j, c)
    # bottom
    x0, y0, w, h = HEAD_FACES["bottom"]
    for j in range(h):
        for i in range(w):
            pt.put(x0 + i, y0 + j, pt.base("bottom", i, j, w, h))

    # front (8x8)
    x0, y0, w, h = HEAD_FACES["front"]
    for j in range(h):
        for i in range(w):
            c = pt.base("front", i, j, w, h)
            mirror_i = min(i, 7 - i)
            if j == 0:
                c = pt.trim("front", i, j, w, h, "light" if mirror_i >= 2 else "mid")
            elif j == 1:
                c = pt.trim("front", i, j, w, h, "light" if mirror_i >= 2 else "mid")
            elif j == 2:
                c = pt.base("front", i, j, w, h, -0.28)
                if sid == "earth" and i in (3, 4):
                    c = pt.acc("front", i, j, w, h, "light")
                elif sid == "flame" and i in (3, 4):
                    c = pt.acc("front", i, j, w, h, "mid")
            elif j == 3:
                if i in (1, 6):
                    c = pt.p["eye"]
                elif i in (2, 5):
                    c = pt.glow("front", 0.85)
                elif i in (3, 4):
                    c = pt.trim("front", i, j, w, h, "light") if sid in ("earth",) else pt.base("front", i, j, w, h, 0.25)
                else:
                    c = pt.base("front", i, j, w, h, -0.35)
            elif j == 4:
                if i in (3, 4):
                    c = pt.base("front", i, j, w, h, 0.30) if sid != "earth" else pt.trim("front", i, j, w, h)
                elif i in (2, 5) and sid in ("flame", "storm", "frost"):
                    c = pt.acc("front", i, j, w, h, "dark")
                elif i in (0, 7):
                    c = pt.base("front", i, j, w, h, -0.25)
            elif j == 5:
                if i in (3, 4):
                    c = pt.base("front", i, j, w, h, 0.20)
                elif i in (1, 6) and sid == "frost":
                    c = pt.acc("front", i, j, w, h, "mid")
                elif i in (1, 6) and sid == "storm":
                    c = pt.acc("front", i, j, w, h, "mid")
            elif j == 6:
                if i in (3, 4) and sid == "earth":
                    c = pt.acc("front", i, j, w, h, "light")
                elif i in (2, 5) and sid == "flame":
                    c = pt.acc("front", i, j, w, h, "mid")
                elif i in (0, 7):
                    c = pt.base("front", i, j, w, h, -0.25)
            elif j == 7:
                if sid == "earth" and i in (3, 4):
                    c = pt.trim("front", i, j, w, h, "mid")
                else:
                    c = pt.base("front", i, j, w, h, -0.30)
            pt.put(x0 + i, y0 + j, c)

    # side (좌/우 공용) & back (8x8)
    for face in ("right", "left", "back"):
        x0, y0, w, h = HEAD_FACES[face]
        for j in range(h):
            for i in range(w):
                c = pt.base(face, i, j, w, h)
                mi = min(i, 7 - i)
                if j == 0:
                    c = pt.trim(face, i, j, w, h, "light" if face == "back" and mi >= 2 else "mid")
                elif j == 1:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 2:
                    c = pt.base(face, i, j, w, h, -0.25)
                    if face == "back" and i in (3, 4) and sid in ("earth", "flame"):
                        c = pt.acc(face, i, j, w, h, "mid")
                elif j == 3:
                    if face == "back":
                        if i in (3, 4):
                            c = pt.acc(face, i, j, w, h, "light" if sid in ("storm", "frost", "earth") else "mid")
                        elif i in (2, 5) and sid in ("storm", "frost"):
                            c = pt.acc(face, i, j, w, h, "dark")
                    else:
                        if i in (3, 4):
                            c = pt.acc(face, i, j, w, h, "mid")
                        elif i in (2, 5) and sid == "flame":
                            c = pt.acc(face, i, j, w, h, "dark")
                elif j == 4:
                    if i in (3, 4) and face == "back" and sid in ("earth", "frost"):
                        c = pt.acc(face, i, j, w, h, "mid")
                elif j == 5:
                    if i in (3, 4) and face != "back" and sid in ("storm", "frost", "flame"):
                        c = pt.acc(face, i, j, w, h, "mid")
                    elif i in (3, 4) and face == "back" and sid in ("storm",):
                        c = pt.acc(face, i, j, w, h, "mid")
                elif j == 6:
                    if i in (3, 4) and face != "back" and sid in ("earth",):
                        c = pt.acc(face, i, j, w, h, "light")
                pt.put(x0 + i, y0 + j, c)


# ------------------------------------------------------------------ 몸통(흉갑/허리)
def paint_body_face(pt, face, rows=None, bias_extra=0.0):
    x0, y0, w, h = BODY_FACES[face]
    sid = pt.id
    rng = range(h) if rows is None else rows
    for j in rng:
        for i in range(w):
            c = pt.base(face, i, j, w, h, bias_extra)
            if face == "front":
                if j == 0:
                    # 깃(목) 트림 — 가운데는 목 구멍
                    c = pt.base(face, i, j, w, h, -0.30) if i in (3, 4) else pt.trim(face, i, j, w, h, "light")
                elif j == 1:
                    c = pt.trim(face, i, j, w, h) if i in (1, 6) else c
                    if i in (2, 5):
                        c = pt.base(face, i, j, w, h, 0.25)
                elif j == 2:
                    if sid in ("storm", "frost") and i in (2, 5):
                        c = pt.acc(face, i, j, w, h, "mid")
                elif j == 3:
                    if i in (3, 4):
                        c = pt.acc(face, i, j, w, h, "light")
                    elif i in (2, 5):
                        c = pt.acc(face, i, j, w, h, "dark")
                elif j == 4:
                    if i in (3, 4):
                        c = pt.glow(face)
                    elif i in (2, 5):
                        c = pt.acc(face, i, j, w, h, "mid")
                elif j == 5:
                    if i in (3, 4):
                        c = pt.acc(face, i, j, w, h, "light")
                    elif i in (2, 5):
                        c = pt.acc(face, i, j, w, h, "dark")
                    elif i in (1, 6) and sid == "flame":
                        c = pt.acc(face, i, j, w, h, "dark")
                elif j == 6:
                    if i in (3, 4):
                        c = pt.acc(face, i, j, w, h, "mid")
                    elif i in (1, 6) and sid in ("earth", "storm", "frost"):
                        c = pt.acc(face, i, j, w, h, "dark")
                elif j == 7:
                    c = pt.trim(face, i, j, w, h, "light" if i in (3, 4) else "mid")
                elif j == 8:
                    if i in (1, 6):
                        c = pt.base(face, i, j, w, h, -0.22)
                elif j == 9:
                    if i in (3, 4):
                        c = pt.base(face, i, j, w, h, 0.16)
                    elif i in (1, 6):
                        c = pt.base(face, i, j, w, h, -0.18)
                elif j == 10:
                    c = pt.acc(face, i, j, w, h, "light") if i in (3, 4) else pt.trim(face, i, j, w, h, "mid")
                elif j == 11:
                    c = pt.base(face, i, j, w, h, -0.28)
            elif face == "back":
                if j == 0:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 1:
                    c = pt.trim(face, i, j, w, h) if i in (1, 6) else c
                elif 2 <= j <= 6 and i in (2, 3, 4, 5):
                    # 등 중앙 문양 (척추 라인)
                    if i in (3, 4):
                        lvl = "light" if j in (3, 4, 5) else "mid"
                        if j == 4:
                            c = pt.glow(face) if sid in ("flame", "storm") else pt.acc(face, i, j, w, h, "light")
                        else:
                            c = pt.acc(face, i, j, w, h, lvl)
                    elif i in (2, 5) and j in (3, 5) and sid in ("earth", "storm", "frost"):
                        c = pt.acc(face, i, j, w, h, "dark")
                elif j == 7:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 10:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 11:
                    c = pt.base(face, i, j, w, h, -0.28)
            elif face in ("right", "left"):
                if j == 0:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 2:
                    c = pt.base(face, i, j, w, h, 0.14)
                elif j == 4:
                    if i in (1, 2):
                        c = pt.acc(face, i, j, w, h, "dark")
                elif j == 7:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 10:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 11:
                    c = pt.base(face, i, j, w, h, -0.28)
            elif face == "top":
                if j in (0, 3) or i in (1, 6):
                    c = pt.trim(face, i, j, w, h, "light" if j == 0 else "mid")
                elif i in (2, 3, 4, 5) and j in (1, 2):
                    c = pt.base(face, i, j, w, h, -0.45)
            pt.put(x0 + i, y0 + j, c)


def paint_arm(pt, face):
    x0, y0, w, h = ARM_FACES[face]
    sid = pt.id
    for j in range(h):
        for i in range(w):
            c = pt.base(face, i, j, w, h)
            if face == "top":
                if i in (0, 3) or j in (0, 3):
                    c = pt.trim(face, i, j, w, h, "mid")
                else:
                    c = pt.acc(face, i, j, w, h, "mid") if sid in ("flame", "earth") else pt.trim(face, i, j, w, h, "light")
                pt.put(x0 + i, y0 + j, c)
                continue
            if face == "bottom":
                pt.put(x0 + i, y0 + j, pt.base(face, i, j, w, h, -0.2))
                continue
            if j == 0:
                c = pt.trim(face, i, j, w, h, "light")
            elif j == 1:
                c = pt.trim(face, i, j, w, h, "light" if i in (1, 2) else "mid")
            elif j == 2:
                c = pt.acc(face, i, j, w, h, "mid") if i in (1, 2) else c
            elif j == 3:
                c = pt.base(face, i, j, w, h, -0.26)
            elif j == 4:
                c = pt.base(face, i, j, w, h, 0.14)
            elif j == 5:
                c = pt.base(face, i, j, w, h, -0.04)
            elif j == 6:
                c = pt.base(face, i, j, w, h, 0.06)
            elif j == 7:
                c = pt.trim(face, i, j, w, h, "mid")
            elif j == 8:
                c = pt.base(face, i, j, w, h, -0.22)
            elif j == 9:
                c = pt.base(face, i, j, w, h, 0.16)
            elif j == 10:
                c = pt.acc(face, i, j, w, h, "mid") if i in (1, 2) else c
            else:  # j == 11
                c = pt.trim(face, i, j, w, h, "dark")
            pt.put(x0 + i, y0 + j, c)


def paint_leg(pt, face, rows, mode="leggings"):
    x0, y0, w, h = LEG_FACES[face]
    for j in rows:
        for i in range(w):
            c = pt.base(face, i, j, w, h)
            if face == "top":
                c = pt.base(face, i, j, w, h, 0.1)
                pt.put(x0 + i, y0 + j, c)
                continue
            if face == "bottom":
                # 바닥면 = 부츠 밑창 (mode 무관)
                if i in (0, 3) or j in (0, 3):
                    c = pt.trim(face, i, j, w, h, "dark")
                else:
                    c = pt.acc(face, i, j, w, h, "dark") if (i == 1 and j == 1) else pt.base(face, i, j, w, h, -0.25)
                pt.put(x0 + i, y0 + j, c)
                continue
            if mode == "boots":
                if j == 6:
                    c = pt.trim(face, i, j, w, h, "light")
                elif j == 7:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 8:
                    c = pt.base(face, i, j, w, h, 0.12)
                elif j == 9:
                    c = pt.acc(face, i, j, w, h, "mid") if i in (1, 2) else c
                elif j == 10:
                    c = pt.base(face, i, j, w, h, -0.22)
                else:  # j == 11
                    c = pt.trim(face, i, j, w, h, "light") if i in (1, 2) else pt.trim(face, i, j, w, h, "mid")
            else:
                if j == 0:
                    c = pt.trim(face, i, j, w, h, "mid")
                elif j == 1:
                    c = pt.base(face, i, j, w, h, 0.12)
                elif j == 2:
                    c = pt.base(face, i, j, w, h, 0.10)
                elif j == 3:
                    c = pt.base(face, i, j, w, h, -0.24)
                elif j == 4:
                    c = pt.base(face, i, j, w, h, 0.16)
                elif j == 5:
                    c = pt.base(face, i, j, w, h, 0.04)
                elif j == 6:
                    c = pt.trim(face, i, j, w, h, "light") if i not in (1, 2) else pt.acc(face, i, j, w, h, "light")
                elif j == 7:
                    c = pt.base(face, i, j, w, h, -0.24)
                elif j == 8:
                    c = pt.base(face, i, j, w, h, 0.10)
                elif j == 9:
                    c = pt.acc(face, i, j, w, h, "dark") if i in (1, 2) else c
                elif j == 10:
                    c = pt.base(face, i, j, w, h, 0.04)
                else:  # j == 11
                    c = pt.trim(face, i, j, w, h, "dark")
            pt.put(x0 + i, y0 + j, c)


def build_humanoid(set_id):
    pt = Painter(set_id)
    paint_head(pt)
    for face in ("top", "bottom", "front", "right", "left", "back"):
        paint_body_face(pt, face)
    for face in ("top", "bottom", "front", "right", "left", "back"):
        paint_arm(pt, face)
    for face in ("front", "right", "left", "back"):
        paint_leg(pt, face, range(6, 12), mode="boots")
    paint_leg(pt, "bottom", range(4), mode="boots")
    return pt.to_image()


def build_leggings(set_id):
    pt = Painter(set_id)
    # 허리(몸통 아래 4행) — 흉갑 레이어와 같은 픽셀
    for face in ("front", "right", "left", "back"):
        paint_body_face(pt, face, rows=range(8, 12))
    pt_x, pt_y, pw, ph = BODY_FACES["bottom"]
    for j in range(ph):
        for i in range(pw):
            pt.put(pt_x + i, pt_y + j, pt.base("bottom", i, j, pw, ph))
    for face in ("front", "right", "left", "back"):
        paint_leg(pt, face, range(12), mode="leggings")
    paint_leg(pt, "top", range(4), mode="leggings")
    return pt.to_image()


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = os.path.abspath(args[0]) if args else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    out = os.path.join(root, "assets", "roymc", "textures", "entity", "equipment")
    for set_id in PALETTES:
        for kind, fn in (("humanoid", build_humanoid), ("humanoid_leggings", build_leggings)):
            d = os.path.join(out, kind)
            os.makedirs(d, exist_ok=True)
            fn(set_id).save(os.path.join(d, set_id + ".png"))
    print("v2.7.0 착용 레이어 8장 생성 완료:", out)


if __name__ == "__main__":
    main()
