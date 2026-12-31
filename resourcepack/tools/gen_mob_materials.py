#!/usr/bin/env python3
"""RoyMob 전용 강화재료 4종 64x64 픽셀아트 생성기 (리소스팩 v2.3.0).

사용법:
    python3 resourcepack/tools/gen_mob_materials.py [출력 루트=resourcepack/assets/roymc/textures/item/mob]

생성 파일 (64x64 RGBA · 완전 불투명 실루엣 · 반투명 0%):
    ember_core.png      — 염화의 핵 (붉은/주황 불꽃 크리스탈 · ignis)
    colossus_heart.png  — 거신의 심장 (흑회색/금빛 균열 바위 코어 · gigantos)
    storm_essence.png   — 뇌신의 정수 (청백/하늘색 번개 에너지 결정 · ragnar)
    frost_crystal.png   — 빙결의 결정 (선명한 빙청/흰색 얼음 결정 · nivea)

설계: 45° 대각선(좌하→우상)으로 길쭉한 마름모 크리스탈 실루엣 — check_textures.py 의
연결 성분 1개 · 내부 구멍 0 · bbox 44~60 · PCA 주축 45° ± 6° · 평균 밝기 ≥ 72 기준을 통과합니다.
실행 시 결정적(난수 없음) — 같은 입력이면 바이트 동일.
"""
from __future__ import annotations

import os
import sys

from PIL import Image

SIZE = 64
CX = (SIZE - 1) / 2.0
CY = (SIZE - 1) / 2.0
LONG = 38.0   # 긴 반지름 (45° 대각선 방향 · bbox ≈ 54px)
SHORT = 20.0  # 짧은 반지름
INV_SQRT2 = 0.7071067811865476


def local(x: float, y: float) -> tuple[float, float]:
    """(x,y) → 45° 대각선 정규화 좌표 (A: 좌하→우상, B: 좌상→우하)."""
    dx = x - CX
    dy = y - CY
    a = (dx * INV_SQRT2 + dy * -INV_SQRT2) / LONG
    b = (dx * INV_SQRT2 + dy * INV_SQRT2) / SHORT
    return a, b


def inside(a: float, b: float) -> bool:
    return abs(a) + abs(b) <= 1.0


def mix(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(c1[i] + (c2[i] - c1[i]) * t)) for i in range(3))


# ---------------------------------------------------------------- 팔레트

def ember_pixel(a, b):
    """염화의 핵 — 붉은/주황 불꽃 크리스탈."""
    light = (255, 138, 61)
    dark = (200, 30, 58)
    rim = (255, 208, 138)
    core_light = (255, 236, 150)
    core_dark = (255, 150, 40)
    edge = abs(a) + abs(b)
    # 윗면(좌상, b<0) 밝게 · 아랫면(우하, b>0) 어둡게
    base = light if b < 0 else dark
    col = mix(base, (255, 255, 255), max(0.0, 0.20 - edge) * 1.2 if b < 0 else 0.0)
    # 테두리 하이라이트
    if edge > 0.86:
        col = mix(col, rim, 0.75)
    # 중앙 불꽃 코어 (정규화 마름모 안 + 위로 번지는 불꽃)
    core = abs(a) * 1.55 + abs(b + 0.05) * 2.1
    flame_tip = abs(a - 0.12) * 3.0 + abs(b + 0.28) * 3.4
    if core <= 0.52 or (flame_tip <= 0.34 and b < 0.05):
        col = core_light if (b < 0.05 and abs(a) < 0.34) else core_dark
        if flame_tip <= 0.14 and b < 0.02:
            col = (255, 250, 210)
    # 반짝임: 좌상 능선 근처 점
    if -0.62 < a < -0.42 and -0.30 < b < -0.12:
        col = (255, 232, 190)
    return col


def colossus_pixel(a, b):
    """거신의 심장 — 흑회색/금빛 균열 바위 코어."""
    light = (154, 160, 168)
    dark = (107, 112, 120)
    rim = (200, 204, 210)
    gold = (214, 178, 94)
    gold_hi = (242, 210, 122)
    crack_dark = (70, 74, 80)
    edge = abs(a) + abs(b)
    col = light if b < 0 else dark
    # 돌결 노이즈(결정적)
    g = ((int((a * 9.0 + 13) * 3.1) * 7 + int((b * 9.0 + 11) * 4.3)) % 5) / 5.0
    col = mix(col, rim if b < 0 else crack_dark, 0.16 * g)
    if edge > 0.87:
        col = mix(col, rim, 0.72)
    # 중앙 바위 코어 링
    core = abs(a) * 1.35 + abs(b) * 1.65
    if core <= 0.56:
        col = mix(crack_dark, dark, 0.35)
    # 금빛 균열 — 지그재그 균열 3줄기 + 중앙 심장 모양
    zig = 0.10 * abs(((a * 7.0) % 2.0) - 1.0) - 0.05
    if core <= 0.56 and (abs(b - zig) < 0.10 or abs(b + 0.02) < 0.055 and abs(a) < 0.42):
        col = gold_hi if abs(b - zig) < 0.045 else gold
    # 좌우 갈림 균열
    if abs(a) > 0.30 and abs(a) < 0.48 and abs(b - (0.28 if a > 0 else -0.28)) < 0.09 and edge < 0.86:
        col = gold
    # 금빛 점(심장 중심)
    if abs(a) < 0.10 and abs(b) < 0.16:
        col = gold_hi
    return col


def storm_pixel(a, b):
    """뇌신의 정수 — 청백/하늘색 번개 에너지 결정."""
    light = (125, 211, 252)
    dark = (37, 99, 235)
    rim = (224, 242, 254)
    bolt = (255, 255, 255)
    bolt_glow = (186, 230, 253)
    edge = abs(a) + abs(b)
    col = light if b < 0 else dark
    if edge > 0.86:
        col = mix(col, rim, 0.8)
    # 번개 줄기 — A 축을 따라 지그재그 (B = zig(A))
    seg = ((a + 1.0) * 4.5)
    tri = abs((seg % 2.0) - 1.0) * 0.42 - 0.21
    d = abs(b - tri)
    if abs(a) < 0.80 and d < 0.22:
        col = bolt if d < 0.085 else bolt_glow
    # 좌상 윗면 하이라이트
    if b < -0.35 and edge < 0.80:
        col = mix(col, rim, 0.35)
    # 중심 에너지 점
    if abs(a) < 0.08 and abs(b) < 0.18:
        col = (255, 255, 255)
    return col


def frost_pixel(a, b):
    """빙결의 결정 — 선명한 빙청/흰색 얼음 결정 (눈꽃 코어)."""
    light = (186, 230, 253)
    dark = (56, 189, 248)
    rim = (255, 255, 255)
    core = (240, 249, 255)
    facet = (125, 211, 252)
    edge = abs(a) + abs(b)
    col = light if b < 0 else dark
    # 내부 면 분할 (결정면)
    if abs(b) < 0.20 * (1.0 - abs(a) * 0.5):
        col = facet
    if edge > 0.86:
        col = mix(col, rim, 0.85)
    # 눈꽃 코어: 중심 + 4방향(대각선 A·B 축) 가지
    if abs(a) <= 0.30 and abs(b) <= 0.30:
        if abs(a) < 0.055 or abs(b) < 0.055 or abs(a - b) < 0.05 or abs(a + b) < 0.05:
            col = core
        elif abs(a) + abs(b) < 0.13:
            col = core
    # A 축 끝 가지 (긴 축을 따라 뻗은 서리)
    if abs(b) < 0.075 and 0.30 < abs(a) < 0.62:
        col = core
    # B 축 짧은 가지
    if abs(a) < 0.06 and 0.30 < abs(b) < 0.55:
        col = core
    return col


SPECS = [
    ("ember_core", ember_pixel),
    ("colossus_heart", colossus_pixel),
    ("storm_essence", storm_pixel),
    ("frost_crystal", frost_pixel),
]


def render(name: str, fn) -> Image.Image:
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for y in range(SIZE):
        for x in range(SIZE):
            a, b = local(x, y)
            if not inside(a, b):
                continue
            r, g, bl = fn(a, b)
            px[x, y] = (max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, bl)), 255)
    return img


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = args[0] if args else os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "..", "assets", "roymc", "textures", "item", "mob")
    root = os.path.abspath(root)
    os.makedirs(root, exist_ok=True)
    for name, fn in SPECS:
        path = os.path.join(root, name + ".png")
        img = render(name, fn)
        img.save(path, "PNG", optimize=True)
        print("wrote", path, img.size, img.mode)


if __name__ == "__main__":
    main()
