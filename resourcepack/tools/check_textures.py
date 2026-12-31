#!/usr/bin/env python3
"""RoyMC 리소스팩 PNG 자동 품질 검사 (v2.4.0).

사용법:
    python3 resourcepack/tools/check_textures.py [리소스팩 루트] [--strict-all] [--json]

- 기본 실행: `resourcepack/` 루트를 검사한다.
- **재제작(신규) 텍스처(에고 갓이터 3장 + v2.3.0 RoyMob 전용 강화재료 4종)는 엄격(FAIL) 기준**을 적용하고,
  기존에 정상 운영 중인 다른 에고 무기(`적염도`/`천뢰부`/`빙월궁`/`진천`)는 같은 항목을
  **WARN**으로만 보고한다(이번 버전에서 기존 파일을 수정하지 않으므로). `--strict-all`을 주면
  모든 에고 무기에 엄격 기준을 적용한다.
- FAIL이 1건 이상이면 종료 코드 1, 없으면 0.

검사 항목:
  A. 해상도/모드        : 모든 에고 무기 PNG 가 128x128 (v2.4.0) · RGBA 인가.
                           RoyMob 전용 재료·보스 왕관/투구 PNG 는 64x64 · RGBA 인가.
  B. 알파 비율          : alpha==0 / alpha>=250(불투명) / 반투명(0<alpha<250) 비율 리포트.
  C. bounding box       : 크기(w x h)와 t0/t1/t2 등급 간 편차.
  D. 평균 밝기          : 회색 슬롯(#8b8b8b)에서 묻히지 않는지(휘도 하한).
  E. 연결 성분          : 고립된 부스러기 픽셀/끊어진 칼날(8-방향 connected components),
                           내부 구멍(투명 픽셀), 45° 대각선 정렬(PCA 주축 각도).
  F. JSON 참조 정합성   : items/*.json -> models/*.json -> textures/*.png 경로 존재,
                           에고 무기 5종 모델 display(v2.4.0) — 회전은 바닐라 그대로 · 길이 sx=sy ·
                           두께 sz(로컬 Z 압출 두께) 상향 · scale 변화 보정 후 손잡이 고정점 불변 ·
                           진천은 128px 텍스처에서 잰 '손잡이 한가운데'가 손 원점에 옴 ·
                           같은 무기의 등급/프레임(빙월궁 12장)은 완전히 동일한 display · gui 오버라이드 없음.
  G. pack.mcmeta        : min_format [97, 1] / max_format 97 확인.
  H. 보스 왕관/투구 4종 (v2.4.0, 항상 엄격 FAIL) : 64x64 RGBA · 45° 대각선 기준 대신
                           실루엣 좌우 대칭(>= 90%) · bbox 중심 x = 31.5 ± 1.5 · bbox 44~60 ·
                           연결 성분 1 · 내부 구멍 0 · 밝기 하한 · 모델 parent=item/generated ·
                           display.head(머리 착용 최적화) / display.fixed(ItemDisplay용) 값이 4종 공통 표와 일치.
"""
from __future__ import annotations

import json
import os
import sys
from collections import deque

try:
    import numpy as np
    from PIL import Image
except Exception as exc:  # pragma: no cover
    print("필수 패키지(numpy, Pillow)가 없습니다:", exc)
    sys.exit(2)

# ------------------------------------------------------------------ 기준값
STRICT_WEAPONS = ["ego_god_eater_01", "ego_god_eater_01_t1", "ego_god_eater_01_t2"]
LEGACY_WEAPONS = [
    "ego_sword_01", "ego_sword_01_t1", "ego_sword_01_t2",
    "ego_thunder_axe_01", "ego_thunder_axe_01_t1", "ego_thunder_axe_01_t2",
    "ego_frost_bow_01", "ego_frost_bow_01_t1", "ego_frost_bow_01_t2",
    "ego_frost_bow_01_pulling_0", "ego_frost_bow_01_pulling_1", "ego_frost_bow_01_pulling_2",
    "ego_frost_bow_01_t1_pulling_0", "ego_frost_bow_01_t1_pulling_1", "ego_frost_bow_01_t1_pulling_2",
    "ego_frost_bow_01_t2_pulling_0", "ego_frost_bow_01_t2_pulling_1", "ego_frost_bow_01_t2_pulling_2",
    "ego_jincheon_01", "ego_jincheon_01_t1", "ego_jincheon_01_t2",
]
# v2.3.0: RoyMob 전용 강화재료 4종 (64x64 RGBA · 불투명 픽셀아트 · 항상 엄격 FAIL 기준)
MOB_MATERIALS = [
    "ember_core",       # 염화의 핵 (ignis · 적염도)
    "colossus_heart",   # 거신의 심장 (gigantos · 진천)
    "storm_essence",    # 뇌신의 정수 (ragnar · 천뢰부)
    "frost_crystal",    # 빙결의 결정 (nivea · 빙월궁)
]
# v2.4.0: RoyMob 보스 4종 전용 왕관/투구 (64x64 RGBA · 불투명 픽셀아트 · 항상 엄격 FAIL 기준)
#   - 같은 폴더(textures/item/mob/)에 두고, 엄격 검사만 왕관/투구 기준(대각선 대신 좌우 대칭·중심)으로 바꿉니다.
BOSS_GEAR = [
    "boss_crown_ignis",    # 염화의 왕관 (ignis)
    "boss_helm_gigantos",  # 거신의 투구 (gigantos)
    "boss_crown_ragnar",   # 뇌신의 관 (ragnar)
    "boss_crown_nivea",    # 설원의 왕관 (nivea)
]
# 머리 착용(display.head) 최적화 값 — 4종 공통 (Minecraft 26.3 CustomHeadLayer 실측 계산:
#   translate(0,-0.25,0) · rotateY(180) · scale(0.625,-0.625,-0.625) 뒤 ItemTransform.apply(head) 순서).
#   중심 = (0, -4 - 0.625*ty, 0.625*tz) px → (0, -11.0, -0.94) px: 머리(8px 큐브, top=-8px) 위에 2.5px 물림.
BOSS_GEAR_HEAD = {"rotation": [0, 180, 0], "translation": [0, 11.2, -1.5], "scale": [1.1, 1.1, 1.1]}
# ItemDisplay(FIXED) 전용 — 기가토스 투구를 머리 위에 띄울 때 모델 자체 변환은 항등.
BOSS_GEAR_FIXED = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
BOSS_GEAR_SYM_MIN = 0.90      # 실루엣(alpha>=128) 좌우 미러 일치율 하한
BOSS_GEAR_CENTER_TOL = 1.5    # bbox 중심 x의 31.5 편차 허용 (px)
# 서로 같은 실루엣이어야 하는 등급 묶음(t0/t1/t2)
TIER_GROUPS = [
    ("flame_sword", ["ego_sword_01", "ego_sword_01_t1", "ego_sword_01_t2"]),
    ("thunder_axe", ["ego_thunder_axe_01", "ego_thunder_axe_01_t1", "ego_thunder_axe_01_t2"]),
    ("jincheon", ["ego_jincheon_01", "ego_jincheon_01_t1", "ego_jincheon_01_t2"]),
    ("god_eater", STRICT_WEAPONS),
    ("frost_bow", ["ego_frost_bow_01", "ego_frost_bow_01_t1", "ego_frost_bow_01_t2"]),
]

SIZE = 128                      # 에고 무기 PNG 128x128 고정 (v2.4.0)
MOB_SIZE = 64                   # RoyMob 재료·보스 왕관/투구 64x64 고정
SEMI_WARN = 5.0                 # 반투명 비율 경고 (%)
SEMI_FAIL = 15.0                # 반투명 비율 차단 (%)
OPAQUE_WARN = 12.0              # 불투명(alpha>=250) 비율 경고 하한 (%)
OPAQUE_FAIL = 8.0               # 불투명 비율 차단 하한 (%)
LUM_WARN = 72.0                 # 평균 휘도 경고 하한
LUM_FAIL = 65.0                 # 평균 휘도 차단 하한
BBOX_MIN = 88                   # bounding box 최소 변 길이(px) — 128px 기준 (64px 기준 44)
BBOX_MAX = 124                  # bounding box 최대 변 길이(px) — 128px 기준 (64px 기준 60)
MOB_BBOX_MIN = 44               # 64px 모브 텍스처 bbox 최소
MOB_BBOX_MAX = 60               # 64px 모브 텍스처 bbox 최대
TIER_DEV_WARN = 8               # 등급 간 bbox 편차 경고 (px) — 128px 기준 (64px 기준 4)
TIER_DEV_FAIL = 16              # 등급 간 bbox 편차 차단 (px) — 128px 기준 (64px 기준 8)
COMPS_WARN = 1                  # 고립 성분 허용(경고) 개수
COMPS_FAIL = 1                  # 고립 성분 허용(차단) 개수  (> 이면 차단)
MAIN_COVER_FAIL = 0.80          # 최대 연결 성분이 전체 픽셀의 이 비율 미만이면 '끊어진 칼날' 차단
HOLES_FAIL = 0                  # 내부 투명 구멍 허용 개수
ANGLE_WARN = 6.0                # 45° 대각선 주축 각도 편차 경고 (도)
ANGLE_FAIL = 10.0               # 45° 대각선 주축 각도 편차 차단 (도)

VANILLA_HANDHELD = {
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": 0.68},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": 0.68},
    "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": 0.85},
    "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4.0, 0.5], "scale": 0.85},
}
VANILLA_BOW = {
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": 0.68},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": 0.68},
    "thirdperson_righthand": {"rotation": [-80, 260, -40], "translation": [-1, -2, 2.5], "scale": 0.9},
    "thirdperson_lefthand": {"rotation": [-80, -280, 40], "translation": [-1, -2, 2.5], "scale": 0.9},
}

# ---- v2.3.1 에고 무기 5종 display 사양 ----
# scale = [길이 sx, 길이 sy, 두께 sz] — item/generated(handheld·bow)는 PNG를 z=[7.5, 8.5](1/16 블록)로 압출하므로
# display의 세 번째 값(sz, 회전 전 모델 로컬 Z축)이 실제 칼의 두께다.
DISPLAY_GROUPS = {
    "sword": ("minecraft:item/handheld", VANILLA_HANDHELD, [
        "ego_sword_01", "ego_sword_01_t1", "ego_sword_01_t2"]),
    "thunder_axe": ("minecraft:item/handheld", VANILLA_HANDHELD, [
        "ego_thunder_axe_01", "ego_thunder_axe_01_t1", "ego_thunder_axe_01_t2"]),
    "jincheon": ("minecraft:item/handheld", VANILLA_HANDHELD, [
        "ego_jincheon_01", "ego_jincheon_01_t1", "ego_jincheon_01_t2"]),
    "god_eater": ("minecraft:item/handheld", VANILLA_HANDHELD, [
        "ego_god_eater_01", "ego_god_eater_01_t1", "ego_god_eater_01_t2"]),
    "frost_bow": ("minecraft:item/bow", VANILLA_BOW, [
        "ego_frost_bow_01" + t + p for t in ("", "_t1", "_t2") for p in ("", "_pulling_0", "_pulling_1", "_pulling_2")]),
}
# v2.4.0 목표 스케일: (3인칭 길이 sx=sy, 1인칭 길이 sx=sy, 두께 sz)
#   인게임 피드백(두께 sz=1.6~1.9가 안 바뀐 것처럼 보임) → MC 26.3 허용 상한(4.0) 안에서 sz를 확실히 두툼하게,
#   빙월궁·진천은 크기(3인칭/1인칭)도 추가 상향.
SCALE_SPEC = {
    "sword": (1.18, 0.92, 2.80),
    "thunder_axe": (1.32, 0.96, 2.80),
    "jincheon": (1.80, 1.26, 3.20),
    "god_eater": (1.28, 0.96, 2.80),
    "frost_bow": (1.50, 1.08, 2.40),
}
# v2.4.0 진천 손 위치 보정 — 128x128 텍스처에서 픽셀 단위로 잰 '손잡이(붉은 자루) 한가운데' 평균 픽셀 좌표
# (t0/t1/t2 3장 각각의 자루 마스크 중심 → 평균 (17.44, 107.55) px). 모델 좌표(16px=1블록 · 중심 원점)로 변환해
# 모든 보기(컨텍스트)에서 이 점이 손 원점에 오도록 translation 을 계산합니다 (t0/t1/t2 display 완전 동일).
JINCHEON_GRIP_PX128 = (17.44, 107.55)
JINCHEON_GRIP_Q = np.array([(JINCHEON_GRIP_PX128[0] / 128.0 - 0.5) * 16.0,
                            (0.5 - JINCHEON_GRIP_PX128[1] / 128.0) * 16.0, 0.0])
# v2.3.0(직전 버전) display: 갓이터·적염도·천뢰부·빙월궁은 바닐라 값, 진천만 3인칭 1.15 · 1인칭 0.85
V230_JINCHEON_SCALE = {"thirdperson_righthand": 1.15, "thirdperson_lefthand": 1.15,
                       "firstperson_righthand": 0.85, "firstperson_lefthand": 0.85}
DISPLAY_CTX = ("firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand")
ANCHOR_TOL = 0.05        # 손잡이 고정점 어긋남 허용 (1/16 블록 단위 → 64px 텍스처로 0.2px)


def _rx(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]], float)


def _ry(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]], float)


def _rz(d):
    a = np.radians(d); c, s = np.cos(a), np.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]], float)


def _applied(entry, left):
    """Minecraft 26.3 ItemTransform.apply가 실제로 적용하는 (R, T, S).
    왼손(applyLeftHandFix)은 translation.x · rotation.y · rotation.z의 부호를 반전한다.
    Quaternionf().rotationXYZ(rx, ry, rz) = qx*qy*qz → R = Rx·Ry·Rz.
    T는 JSON과 같은 1/16 블록 단위."""
    rx, ry, rz = entry["rotation"]
    if left:
        ry, rz = -ry, -rz
    R = _rx(rx) @ _ry(ry) @ _rz(rz)
    tx, ty, tz = entry["translation"]
    if left:
        tx = -tx
    return R, np.array([tx, ty, tz], float), np.array(entry["scale"], float)


def _hand_point(entry, left):
    """그 display에서 '손 원점(hand origin)'에 놓이는 텍스처 위 점 (센터 기준 모델 단위)."""
    R, T, S = _applied(entry, left)
    return -(R.T @ T) / S


def _world(entry, left, q):
    """센터 기준 모델 점 q의 손 프레임 상 위치(1/16 블록 단위)."""
    R, T, S = _applied(entry, left)
    return T + R @ (S * q)


def _old_v230_entry(family, ctx):
    """v2.3.0 시점 그 무기의 display (손잡이 고정점 계산 기준)."""
    ref = VANILLA_BOW if family == "frost_bow" else VANILLA_HANDHELD
    s = V230_JINCHEON_SCALE[ctx] if family == "jincheon" else ref[ctx]["scale"]
    return {"rotation": ref[ctx]["rotation"][:], "translation": ref[ctx]["translation"][:],
            "scale": [s, s, s]}


def components(mask):
    """8-방향 connected components 크기 목록(내림차순)."""
    h, w = mask.shape
    seen = np.zeros_like(mask, dtype=bool)
    sizes = []
    for y in range(h):
        for x in range(w):
            if mask[y, x] and not seen[y, x]:
                q = deque([(y, x)])
                seen[y, x] = True
                c = 0
                while q:
                    cy, cx = q.popleft()
                    c += 1
                    for dy in (-1, 0, 1):
                        for dx in (-1, 0, 1):
                            ny, nx = cy + dy, cx + dx
                            if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                                seen[ny, nx] = True
                                q.append((ny, nx))
                sizes.append(c)
    sizes.sort(reverse=True)
    return sizes


def interior_holes(mask):
    """실루엣 내부에 갇힌 투명(비마스크) 픽셀 수 — 테두리에서 연결되지 않는 빈칸."""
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
    return int(np.count_nonzero((~mask) & (~outside)))


def pca_angle(mask):
    """실루엣 픽셀 주축 각도(도, 표준 수학 좌표계: 우상 방향이 +45°)."""
    ys, xs = np.where(mask)
    if len(xs) < 3:
        return 0.0
    pts = np.stack([xs.astype(float), -ys.astype(float)], axis=1)  # y 위쪽을 +
    pts -= pts.mean(axis=0)
    cov = np.cov(pts.T)
    vals, vecs = np.linalg.eigh(cov)
    v = vecs[:, np.argmax(vals)]
    ang = float(np.degrees(np.arctan2(v[1], v[0])))
    if ang < 0:
        ang += 180.0
    # 축은 방향 무관이므로 0~180 → 0~90 범위의 대각선 각도로 정규화
    if ang > 90.0:
        ang = 180.0 - ang
    return ang


def analyze_png(path):
    im = Image.open(path)
    mode = im.mode
    im_rgba = im.convert("RGBA")
    a = np.array(im_rgba).astype(float)
    al = a[..., 3]
    total = al.size
    zero = float((al == 0).sum() / total * 100.0)
    opaque = float((al >= 250).sum() / total * 100.0)
    semi = float(((al > 0) & (al < 250)).sum() / total * 100.0)
    lum = 0.2126 * a[..., 0] + 0.7152 * a[..., 1] + 0.0722 * a[..., 2]
    visible = al > 0
    mean_lum = float(lum[visible].mean()) if visible.any() else 0.0
    mask = al >= 128
    if mask.any():
        ys, xs = np.where(mask)
        bbox = (int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max()))
        bw, bh = bbox[2] - bbox[0] + 1, bbox[3] - bbox[1] + 1
    else:
        bbox = None
        bw = bh = 0
    comps = components(mask)
    holes = interior_holes(mask)
    angle = pca_angle(mask)
    center_x = (bbox[0] + bbox[2]) / 2.0 if bbox else -1.0
    mask_sym = float((mask == mask[:, ::-1]).mean()) if mask.any() else 0.0
    return {
        "size": im.size, "mode": mode,
        "zero": zero, "opaque": opaque, "semi": semi,
        "mean_lum": mean_lum,
        "bbox": bbox, "bw": bw, "bh": bh,
        "comps": comps, "holes": holes, "angle": angle,
        "center_x": center_x, "mask_sym": mask_sym,
    }


class Report:
    def __init__(self):
        self.fail = 0
        self.warn = 0
        self.pass_ = 0
        self.lines = []

    def add(self, level, scope, msg):
        if level == "FAIL":
            self.fail += 1
        elif level == "WARN":
            self.warn += 1
        else:
            self.pass_ += 1
        self.lines.append(f"[{level}] {scope}: {msg}")


def check_alpha(r, name, m, strict):
    sev_warn = "FAIL" if strict else "WARN"
    if m["semi"] > SEMI_FAIL:
        r.add(sev_warn if strict else "WARN", name,
              f"반투명 픽셀 과다 {m['semi']:.1f}% (기준 > {SEMI_FAIL:.0f}% 차단)")
    elif m["semi"] > SEMI_WARN:
        r.add("WARN", name, f"반투명 픽셀 {m['semi']:.1f}% (기준 > {SEMI_WARN:.0f}% 경고)")
    else:
        r.add("PASS", name, f"반투명 {m['semi']:.1f}% (기준 <= {SEMI_WARN:.0f}%)")
    if m["opaque"] < OPAQUE_FAIL:
        r.add(sev_warn, name, f"불투명(alpha>=250) 비율 {m['opaque']:.1f}% < {OPAQUE_FAIL:.0f}% 차단 기준")
    elif m["opaque"] < OPAQUE_WARN:
        r.add("WARN", name, f"불투명 비율 {m['opaque']:.1f}% < {OPAQUE_WARN:.0f}% 경고 기준")
    else:
        r.add("PASS", name, f"불투명 {m['opaque']:.1f}% (기준 >= {OPAQUE_WARN:.0f}%)")


def check_shape(r, name, m, strict, diagonal=True, bbox_min=BBOX_MIN, bbox_max=BBOX_MAX):
    if m["bbox"] is None:
        r.add("FAIL" if strict else "WARN", name, "가시 픽셀이 없습니다")
        return
    if not (bbox_min <= m["bw"] <= bbox_max and bbox_min <= m["bh"] <= bbox_max):
        r.add("FAIL" if strict else "WARN", name,
              f"bounding box {m['bw']}x{m['bh']} 가 허용 범위({bbox_min}~{bbox_max}) 밖")
    else:
        r.add("PASS", name, f"bbox {m['bw']}x{m['bh']} (허용 {bbox_min}~{bbox_max})")

    # 밝기 (휘도 하한)
    if m["mean_lum"] < LUM_FAIL:
        r.add("FAIL" if strict else "WARN", name,
              f"평균 밝기 {m['mean_lum']:.1f} < {LUM_FAIL:.0f} 차단 하한 (회색 슬롯에서 묻힘)")
    elif m["mean_lum"] < LUM_WARN:
        r.add("WARN", name, f"평균 밝기 {m['mean_lum']:.1f} < {LUM_WARN:.0f} 경고 하한")
    else:
        r.add("PASS", name, f"평균 밝기 {m['mean_lum']:.1f} (하한 {LUM_WARN:.0f})")

    # 연결 성분 / 부스러기 / 끊어진 칼날
    comps = m["comps"]
    n = len(comps)
    main_cover = (comps[0] / sum(comps)) if comps else 0.0
    if n > COMPS_FAIL or main_cover < MAIN_COVER_FAIL:
        r.add("FAIL" if strict else "WARN", name,
              f"연결 성분 {n}개 · 최대 성분 {comps[0] if comps else 0}px({main_cover * 100:.0f}%) "
              f"— 고립 부스러기/끊어진 칼날 (허용 성분 {COMPS_FAIL}개, 최대 성분 >= {MAIN_COVER_FAIL * 100:.0f}%)")
    else:
        r.add("PASS", name, f"연결 성분 {n}개 · 최대 {comps[0]}px({main_cover * 100:.0f}%) — 끊김/부스러기 없음")

    # 내부 구멍
    if m["holes"] > HOLES_FAIL:
        r.add("FAIL" if strict else "WARN", name, f"실루엣 내부 투명 구멍 {m['holes']}px (허용 {HOLES_FAIL})")
    else:
        r.add("PASS", name, "내부 구멍 0px")

    if not diagonal:
        # 보스 왕관/투구: 대각선 무기 기준 대신 중심 정렬 + 좌우 대칭 실루엣
        cdev = abs(m["center_x"] - 31.5)
        if cdev > BOSS_GEAR_CENTER_TOL:
            r.add("FAIL" if strict else "WARN", name,
                  f"bbox 중심 x {m['center_x']:.1f} (31.5 편차 {cdev:.1f} > {BOSS_GEAR_CENTER_TOL})")
        else:
            r.add("PASS", name, f"bbox 중심 x {m['center_x']:.1f} (31.5 ±{BOSS_GEAR_CENTER_TOL})")
        if m["mask_sym"] < BOSS_GEAR_SYM_MIN:
            r.add("FAIL" if strict else "WARN", name,
                  f"실루엣 좌우 대칭 {m['mask_sym'] * 100:.1f}% < {BOSS_GEAR_SYM_MIN * 100:.0f}%")
        else:
            r.add("PASS", name, f"실루엣 좌우 대칭 {m['mask_sym'] * 100:.1f}% (>= {BOSS_GEAR_SYM_MIN * 100:.0f}%)")
        return

    # 45° 대각선 정렬
    dev = abs(m["angle"] - 45.0)
    if dev > ANGLE_FAIL:
        r.add("FAIL" if strict else "WARN", name, f"주축 각도 {m['angle']:.1f}° (45° 편차 {dev:.1f}° > {ANGLE_FAIL:.0f}°)")
    elif dev > ANGLE_WARN:
        r.add("WARN", name, f"주축 각도 {m['angle']:.1f}° (45° 편차 {dev:.1f}°)")
    else:
        r.add("PASS", name, f"주축 각도 {m['angle']:.1f}° (45° ±{ANGLE_WARN:.0f}°)")


def check_tiers(r, pack_root):
    tex_dir = os.path.join(pack_root, "assets", "roymc", "textures", "item", "ego")
    for group, names in TIER_GROUPS:
        metrics = []
        missing = False
        for n in names:
            p = os.path.join(tex_dir, n + ".png")
            if not os.path.exists(p):
                missing = True
                break
            metrics.append(analyze_png(p))
        if missing:
            continue
        strict = group == "god_eater"
        ws = [m["bw"] for m in metrics]
        hs = [m["bh"] for m in metrics]
        dw, dh = max(ws) - min(ws), max(hs) - min(hs)
        dev = max(dw, dh)
        msg = f"{group} t0/t1/t2 bbox 편차 W {dw}px · H {dh}px (허용 경고 {TIER_DEV_WARN} · 차단 {TIER_DEV_FAIL})"
        if dev > TIER_DEV_FAIL:
            r.add("FAIL" if strict else "WARN", "tier-deviation", msg)
        elif dev > TIER_DEV_WARN:
            r.add("WARN", "tier-deviation", msg)
        else:
            r.add("PASS", f"tier-deviation ({group})", msg)


def collect_model_refs(node, out):
    """items/*.json 의 중첩 모델 정의(condition · range_dispatch · select …)에서 roymc 모델 참조를 모두 수집."""
    if isinstance(node, dict):
        for k, v in node.items():
            if k == "model" and isinstance(v, str):
                out.append(v)
            else:
                collect_model_refs(v, out)
    elif isinstance(node, list):
        for v in node:
            collect_model_refs(v, out)


def check_json_refs(r, pack_root):
    assets = os.path.join(pack_root, "assets", "roymc")
    items_dir = os.path.join(assets, "items")
    models_dir = os.path.join(assets, "models")
    tex_root = os.path.join(assets, "textures")
    item_files = sorted(f for f in os.listdir(items_dir) if f.endswith(".json")) if os.path.isdir(items_dir) else []
    checked_models = set()
    errors = 0
    for f in item_files:
        p = os.path.join(items_dir, f)
        try:
            data = json.load(open(p, encoding="utf-8"))
        except Exception as e:
            r.add("FAIL", "json:" + f, f"JSON 파싱 실패: {e}")
            errors += 1
            continue
        refs = []
        collect_model_refs(data, refs)
        if not refs:
            r.add("FAIL", "json:" + f, "model 참조가 없습니다")
            errors += 1
            continue
        for model in refs:
            if not model.startswith("roymc:"):
                continue  # 바닐라 모델 참조는 이 검사 대상 밖
            rel = model.split(":", 1)[1]
            mp = os.path.join(models_dir, rel + ".json")
            if not os.path.exists(mp):
                r.add("FAIL", "json:" + f, f"모델 없음: {rel}.json")
                errors += 1
            else:
                checked_models.add(rel)

    # models/*.json → textures/*.png
    for dirpath, _dirs, files in os.walk(models_dir):
        for f in sorted(files):
            if not f.endswith(".json"):
                continue
            mp = os.path.join(dirpath, f)
            rel = os.path.relpath(mp, models_dir)[:-5].replace(os.sep, "/")
            try:
                data = json.load(open(mp, encoding="utf-8"))
            except Exception as e:
                r.add("FAIL", "json:models/" + rel, f"JSON 파싱 실패: {e}")
                errors += 1
                continue
            texs = data.get("textures", {})
            for k, v in texs.items():
                if not isinstance(v, str) or not v.startswith("roymc:"):
                    continue
                trel = v.split(":", 1)[1]
                tp = os.path.join(tex_root, trel + ".png")
                if not os.path.exists(tp):
                    r.add("FAIL", "json:models/" + rel, f"텍스처 없음: {trel}.png (layer {k})")
                    errors += 1
    if errors == 0:
        r.add("PASS", "json-refs", f"items {len(item_files)}개 → models {len(checked_models)}개 → textures 참조 모두 존재")

    # v2.3.1 에고 무기 5종 display 사양 (회전·두께·손잡이 고정점·등급/프레임 동일성)
    check_display(r, pack_root)
    # v2.4.0 보스 왕관/투구 4종 모델 사양 (head 최적화 · fixed ItemDisplay용)
    check_boss_gear_models(r, pack_root)


def check_display(r, pack_root):
    """에고 무기 5종 display(v2.3.1) 검증.
    - 회전은 바닐라 공식 그대로, 길이 sx=sy=SCALE_SPEC, 두께 sz=SCALE_SPEC(로컬 Z)
    - gui 오버라이드 없음, translation은 Minecraft 클램프(±80) 이내
    - scale 변화 보정 검증: v2.3.0에서 손 원점에 있던 텍스처 위 점(그립 고정점)이
      v2.3.1에서도 같은 손 위치(원점)에 남는지 행렬로 직접 계산 (허용 {ANCHOR_TOL} × 1/16블록 = 64px 기준 0.2px)
    - 같은 무기의 t0/t1/t2(빙월궁은 pulling 9장 포함 12장)은 완전히 동일한 display"""
    models_dir = os.path.join(pack_root, "assets", "roymc", "models", "item", "ego")
    for fam, (parent, ref, files) in DISPLAY_GROUPS.items():
        s3, s1, sz = SCALE_SPEC[fam]
        problems = []
        disp_seen = None
        worst = 0.0
        for n in files:
            mp = os.path.join(models_dir, n + ".json")
            if not os.path.exists(mp):
                problems.append(f"{n}: 모델 JSON 없음")
                continue
            data = json.load(open(mp, encoding="utf-8"))
            if data.get("parent") != parent:
                problems.append(f"{n}: parent={data.get('parent')}")
            disp = data.get("display", {})
            if "gui" in disp:
                problems.append(f"{n}: gui 오버라이드 존재")
            if disp_seen is None:
                disp_seen = disp
            elif json.dumps(disp, sort_keys=True) != json.dumps(disp_seen, sort_keys=True):
                problems.append(f"{n}: display가 같은 무기의 다른 모델과 다름")
            for ctx in DISPLAY_CTX:
                d = disp.get(ctx)
                if not isinstance(d, dict):
                    problems.append(f"{n}.{ctx} 누락")
                    continue
                left = ctx.endswith("lefthand")
                if d.get("rotation") != ref[ctx]["rotation"]:
                    problems.append(f"{n}.{ctx}.rotation={d.get('rotation')} != {ref[ctx]['rotation']}")
                sc = [float(x) for x in d.get("scale", [1, 1, 1])]
                want = [s3 if "third" in ctx else s1] * 2 + [sz]
                if any(abs(sc[i] - want[i]) > 1e-6 for i in range(3)):
                    problems.append(f"{n}.{ctx}.scale={sc} != {want}")
                tr = [float(x) for x in d.get("translation", [0, 0, 0])]
                if any(abs(x) > 80.0 for x in tr):
                    problems.append(f"{n}.{ctx}.translation={tr} 이 클램프(±80) 밖")
                if any(abs(x) > 4.0 for x in sc):
                    problems.append(f"{n}.{ctx}.scale={sc} 이 클램프(±4) 밖")
                # 손잡이 고정점 불변 검증 (v2.4.0: 진천은 128px 텍스처에서 잰 '손잡이 한가운데' 기준)
                if fam == "jincheon":
                    q0 = JINCHEON_GRIP_Q
                else:
                    old_e = _old_v230_entry(fam, ctx)
                    q0 = _hand_point(old_e, left)
                w = _world({"rotation": d["rotation"], "translation": tr, "scale": sc}, left, q0)
                res = float(np.linalg.norm(w))
                worst = max(worst, res)
                if res > ANCHOR_TOL:
                    anchor_name = "손잡이 중심" if fam == "jincheon" else "손잡이 고정점"
                    problems.append(f"{n}.{ctx}: {anchor_name} {res:.3f} 이동(> {ANCHOR_TOL})")
        if problems:
            r.add("FAIL", "display:" + fam, "; ".join(problems[:6]) + (" …" if len(problems) > 6 else ""))
        else:
            anchor_desc = (f"진천 손잡이 중심 q=({JINCHEON_GRIP_Q[0]:+.2f},{JINCHEON_GRIP_Q[1]:+.2f}) px128{JINCHEON_GRIP_PX128}"
                           if fam == "jincheon" else "손잡이 고정점(v2.3.0)")
            r.add("PASS", "display:" + fam,
                  f"{len(files)}개 모델 동일 display · 3p {s3} / 1p {s1} / 두께 sz {sz} · 회전=바닐라 · "
                  f"{anchor_desc} 잔차 최대 {worst:.3f} (≤{ANCHOR_TOL}, 1/16블록)")


def check_boss_gear_models(r, pack_root):
    """v2.4.0 보스 왕관/투구 4종 모델 JSON 검증 — item_model → model → texture 연결,
    parent=minecraft:item/generated, display.head(머리 착용 최적화)·display.fixed(ItemDisplay용) 값이
    4종 모두 BOSS_GEAR_HEAD / BOSS_GEAR_FIXED 와 정확히 같고 서로 동일한지 확인합니다."""
    assets = os.path.join(pack_root, "assets", "roymc")
    problems = []
    for n in BOSS_GEAR:
        ip = os.path.join(assets, "items", n + ".json")
        mp = os.path.join(assets, "models", "item", "mob", n + ".json")
        if not os.path.exists(ip):
            problems.append(f"{n}: items/{n}.json 없음")
            continue
        if not os.path.exists(mp):
            problems.append(f"{n}: models/item/mob/{n}.json 없음")
            continue
        item_data = json.load(open(ip, encoding="utf-8"))
        model_data = json.load(open(mp, encoding="utf-8"))
        want_model = f"roymc:item/mob/{n}"
        if item_data.get("model", {}).get("type") != "minecraft:model" or item_data.get("model", {}).get("model") != want_model:
            problems.append(f"{n}: items JSON model != {want_model}")
        if model_data.get("parent") != "minecraft:item/generated":
            problems.append(f"{n}: parent={model_data.get('parent')}")
        if model_data.get("textures", {}).get("layer0") != want_model:
            problems.append(f"{n}: layer0={model_data.get('textures', {}).get('layer0')}")
        disp = model_data.get("display", {})
        if json.dumps(disp.get("head"), sort_keys=True) != json.dumps(BOSS_GEAR_HEAD, sort_keys=True):
            problems.append(f"{n}: display.head={disp.get('head')} != {BOSS_GEAR_HEAD}")
        if json.dumps(disp.get("fixed"), sort_keys=True) != json.dumps(BOSS_GEAR_FIXED, sort_keys=True):
            problems.append(f"{n}: display.fixed={disp.get('fixed')} != {BOSS_GEAR_FIXED}")
        for ctx in ("head", "fixed"):
            d = disp.get(ctx, {})
            tr = [float(x) for x in d.get("translation", [0, 0, 0])]
            sc = [float(x) for x in d.get("scale", [1, 1, 1])]
            if any(abs(x) > 80.0 for x in tr):
                problems.append(f"{n}.{ctx}.translation={tr} 클램프(±80) 밖")
            if any(abs(x) > 4.0 for x in sc):
                problems.append(f"{n}.{ctx}.scale={sc} 클램프(±4) 밖")
    if problems:
        r.add("FAIL", "boss-gear-models", "; ".join(problems[:6]) + (" …" if len(problems) > 6 else ""))
    else:
        r.add("PASS", "boss-gear-models",
              f"{len(BOSS_GEAR)}종 items→model→texture · parent item/generated · display.head {BOSS_GEAR_HEAD} · "
              f"display.fixed {BOSS_GEAR_FIXED} (4종 공통)")


def check_pack_meta(r, pack_root):
    p = os.path.join(pack_root, "pack.mcmeta")
    try:
        data = json.load(open(p, encoding="utf-8"))
        pack = data.get("pack", {})
        ok = pack.get("min_format") == [97, 1] and pack.get("max_format") == 97
        if ok:
            r.add("PASS", "pack.mcmeta", "min_format [97, 1] · max_format 97")
        else:
            r.add("FAIL", "pack.mcmeta", f"포맷 불일치: min={pack.get('min_format')} max={pack.get('max_format')}")
    except Exception as e:
        r.add("FAIL", "pack.mcmeta", f"읽기 실패: {e}")


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    strict_all = "--strict-all" in sys.argv
    as_json = "--json" in sys.argv
    pack_root = args[0] if args else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    pack_root = os.path.abspath(pack_root)
    tex_dir = os.path.join(pack_root, "assets", "roymc", "textures", "item", "ego")
    if not os.path.isdir(tex_dir):
        print("리소스팩 폴더를 찾을 수 없습니다:", tex_dir)
        sys.exit(2)
    mob_dir = os.path.join(pack_root, "assets", "roymc", "textures", "item", "mob")

    r = Report()
    all_weapons = STRICT_WEAPONS + LEGACY_WEAPONS
    all_textures = all_weapons + MOB_MATERIALS + BOSS_GEAR
    strict_textures = STRICT_WEAPONS + MOB_MATERIALS + BOSS_GEAR
    metrics = {}
    print(f"== RoyMC 리소스팩 PNG 검사: {pack_root}")
    print(f"   엄격(FAIL) 대상: {', '.join(strict_textures)}  |  기존 파일은 WARN만"
          + (" (--strict-all: 전체 엄격)" if strict_all else ""))
    print("-" * 100)
    print(f"{'texture':34s} {'size':>8s} {'mode':5s} {'zero%':>6s} {'opaque%':>8s} {'semi%':>6s} {'lum':>6s} {'bbox':>14s} {'comps':>6s} {'holes':>6s} {'angle':>6s}")
    for name in all_textures:
        is_mob = name in MOB_MATERIALS or name in BOSS_GEAR
        is_boss_gear = name in BOSS_GEAR
        exp_size = MOB_SIZE if is_mob else SIZE
        bbox_lo, bbox_hi = (MOB_BBOX_MIN, MOB_BBOX_MAX) if is_mob else (BBOX_MIN, BBOX_MAX)
        p = os.path.join(mob_dir if is_mob else tex_dir, name + ".png")
        if not os.path.exists(p):
            r.add("FAIL", name, "PNG 파일 없음")
            continue
        m = analyze_png(p)
        metrics[name] = m
        strict = strict_all or name in STRICT_WEAPONS or is_mob
        bb = "-" if m["bbox"] is None else f"{m['bw']}x{m['bh']}"
        print(f"{name:34s} {str(m['size'][0]) + 'x' + str(m['size'][1]):>8s} {m['mode']:5s} "
              f"{m['zero']:6.1f} {m['opaque']:8.1f} {m['semi']:6.1f} {m['mean_lum']:6.1f} {bb:>14s} "
              f"{len(m['comps']):6d} {m['holes']:6d} {m['angle']:6.1f}")
        # A. 해상도/모드
        if m["size"] != (exp_size, exp_size):
            r.add("FAIL", name, f"해상도 {m['size']} != {exp_size}x{exp_size}")
        elif m["mode"] != "RGBA":
            r.add("FAIL", name, f"모드 {m['mode']} != RGBA")
        else:
            r.add("PASS", name, f"{exp_size}x{exp_size} RGBA")
        check_alpha(r, name, m, strict)
        check_shape(r, name, m, strict, diagonal=not is_boss_gear, bbox_min=bbox_lo, bbox_max=bbox_hi)
    print("-" * 100)
    check_tiers(r, pack_root)
    check_json_refs(r, pack_root)
    check_pack_meta(r, pack_root)

    # 결과 출력 (상세)
    print("== 검사 상세")
    for line in r.lines:
        print("  " + line)
    print("=" * 100)
    print(f"RESULT: PASS {r.pass_} | WARN {r.warn} | FAIL {r.fail}  ->  "
          + ("OK (FAIL 0건)" if r.fail == 0 else "NG (FAIL 존재)"))
    if as_json:
        print(json.dumps({"pass": r.pass_, "warn": r.warn, "fail": r.fail,
                          "metrics": {k: {kk: (list(vv) if isinstance(vv, tuple) else vv)
                                          for kk, vv in v.items() if kk != "comps"} | {"comps": len(v["comps"])}
                                      for k, v in metrics.items()}}, ensure_ascii=False))
    sys.exit(0 if r.fail == 0 else 1)


if __name__ == "__main__":
    main()
