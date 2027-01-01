#!/usr/bin/env python3
"""v2.8.0 전설 방어구 최종 조합 반영 — 017 시안(제미나이) 아이콘 채택 + 염화(flame) 3D 레이어 붉은 기 보정.

사용법:
    python3 resourcepack/tools/apply_armor_v280.py [리소스팩 루트=resourcepack]

입력(저장소 밖 원본 — 환경변수로 경로 변경 가능):
  ARMOR_017_SRC   = /workspace/tmp/armor_017_compare/gemini  (017 회신 제미나이 아이콘·레이어 26건)
  ARMOR_V270_BASE = /workspace/tmp/v280_final_release/v270_base (v2.7.0 flame 레이어 2장 원본 — 커밋 4f51cd3)

출력(리소스팩 안에서 덮어쓰는 파일 10장):
  1) 인벤 아이콘 8장 — textures/item/armor/{flame,earth}_{helmet,chestplate,leggings,boots}.png (64x64 RGBA)
     - flame 4장: 제미나이안 + **세트 공통 감마 0.96** (Rec.709 평균 휘도 70.3~76.5 → 72.5 이상, 색상(hue) 불변)
     - earth 4장: 제미나이안 그대로 (기준 전 항목 통과)
     - storm·frost 8장: 피클 v2.7.0 그대로 (변경 없음)
  2) 3D 착용 레이어 2장 — textures/entity/equipment/humanoid{,_leggings}/flame.png (64x32 RGBA)
     - 피클 v2.7.0 기반 + HSV 보정으로 판금(저채도 보라회색)을 크림슨/진홍 계열로, 주황·적색 트림을 더 붉게
       · 저채도 판금(s<0.32): 색상 345~360°(진홍) · 채도 ×2.4+0.12(≤0.62) · 명도 ×1.30
       · 주황·적색 트림(h<30°): 색상 ×0.46(더 붉게) · 채도 ×1.06 · 명도 ×1.03
       · 골드 트림(30°≤h<70°): 색상 30+(h-30)×0.82 유지(골드 보존) · 명도 ×1.06
     - alpha(0/255)·UV·픽셀 수는 손대지 않음 → 26면 UV·역할 면 정확(여분 0px) 그대로
     - earth·storm·frost 레이어 6장: 피클 v2.7.0 그대로 (변경 없음)

결정적(난수 없음) — 재실행 시 바이트 동일.
"""
from __future__ import annotations

import colorsys
import os
import sys

import numpy as np
from PIL import Image

SRC = os.environ.get("ARMOR_017_SRC", "/workspace/tmp/armor_017_compare/gemini")
BASE = os.environ.get("ARMOR_V270_BASE", "/workspace/tmp/v280_final_release/v270_base")

ICON_SLOTS = ["helmet", "chestplate", "leggings", "boots"]
FLAME_GAMMA = 0.96           # flame 아이콘 4장 공통 감마 (어둡게 죽은 붉은색을 미세하게 올림)
FIRE_SETS = ["flame", "earth"]   # 제미나이안 채택 세트 (storm·frost 는 피클 v2.7.0 유지)


def _lum(a: np.ndarray) -> float:
    rgb = a[..., :3].astype(float)
    al = a[..., 3]
    L = 0.2126 * rgb[..., 0] + 0.7152 * rgb[..., 1] + 0.0722 * rgb[..., 2]
    return float(L[al > 0].mean())


def process_icons(root: str):
    out_dir = os.path.join(root, "assets", "roymc", "textures", "item", "armor")
    for set_id in FIRE_SETS:
        for slot in ICON_SLOTS:
            src = os.path.join(SRC, f"{set_id}_{slot}.png")
            im = Image.open(src).convert("RGBA")
            a = np.array(im)
            before = _lum(a)
            if set_id == "flame":
                v = a[..., :3].astype(float) / 255.0
                a[..., :3] = np.round(255.0 * np.power(v, FLAME_GAMMA)).clip(0, 255).astype(np.uint8)
            Image.fromarray(a, "RGBA").save(os.path.join(out_dir, f"{set_id}_{slot}.png"))
            print(f"icon  {set_id}_{slot}: lum {before:.2f} -> {_lum(a):.2f}")


def tint_pixel(r: float, g: float, b: float):
    """HSV 보정: 판금=진홍, 주황·적색 트림=더 붉게, 골드 트림=골드 유지."""
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    hd = h * 360.0
    if s < 0.32:                       # 저채도 판금(보라회색 270~340°) → 진홍 345~360°
        t = float(np.clip((hd - 260.0) / 85.0, 0.0, 1.0))
        h2 = ((345.0 + t * 15.0) % 360.0) / 360.0
        s2 = min(0.62, s * 2.4 + 0.12)
        v2 = min(1.0, v * 1.30)
    elif hd < 30.0:                    # 주황·적색 트림 → 더 붉게
        h2 = (hd * 0.46) / 360.0
        s2 = min(1.0, s * 1.06)
        v2 = min(1.0, v * 1.03)
    elif hd < 70.0:                    # 골드 트림 → 골드 유지(약간만 따뜻하게)
        h2 = (30.0 + (hd - 30.0) * 0.82) / 360.0
        s2 = s
        v2 = min(1.0, v * 1.06)
    else:
        h2, s2, v2 = h, s, v
    return colorsys.hsv_to_rgb(h2, s2, v2)


def process_flame_layers(root: str):
    out_dir = os.path.join(root, "assets", "roymc", "textures", "entity", "equipment")
    for layer in ("humanoid", "humanoid_leggings"):
        src = os.path.join(BASE, f"flame_{layer}.png")
        im = Image.open(src).convert("RGBA")
        a = np.array(im)
        m = a[..., 3] > 0
        rgb = a[m][:, :3].astype(float) / 255.0
        new = np.array([tint_pixel(*px) for px in rgb])
        b = a.copy()
        b[m, :3] = np.round(new * 255.0).clip(0, 255).astype(np.uint8)
        dst = os.path.join(out_dir, layer, "flame.png")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        Image.fromarray(b, "RGBA").save(dst)
        px = b[m][:, :3].astype(int)
        uniq = len(np.unique(px, axis=0))
        print(f"layer {layer}/flame: 그려진 픽셀 {int(m.sum())} · 고유 색 {uniq} · 평균 휘도 {_lum(a):.1f} -> {_lum(b):.1f}")


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    root = os.path.abspath(args[0]) if args else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    process_icons(root)
    process_flame_layers(root)
    print("v2.8.0 전설 방어구 최종 조합 반영 완료:", root)


if __name__ == "__main__":
    main()
