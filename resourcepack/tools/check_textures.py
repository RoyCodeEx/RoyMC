#!/usr/bin/env python3
"""RoyMC 리소스팩 PNG 자동 품질 검사 (v2.3.0).

사용법:
    python3 resourcepack/tools/check_textures.py [리소스팩 루트] [--strict-all] [--json]

- 기본 실행: `resourcepack/` 루트를 검사한다.
- **재제작(신규) 텍스처(에고 갓이터 3장 + v2.3.0 RoyMob 전용 강화재료 4종)는 엄격(FAIL) 기준**을 적용하고,
  기존에 정상 운영 중인 다른 에고 무기(`적염도`/`천뢰부`/`빙월궁`/`진천`)는 같은 항목을
  **WARN**으로만 보고한다(이번 버전에서 기존 파일을 수정하지 않으므로). `--strict-all`을 주면
  모든 에고 무기에 엄격 기준을 적용한다.
- FAIL이 1건 이상이면 종료 코드 1, 없으면 0.

검사 항목:
  A. 해상도/모드        : 모든 에고 무기 PNG 가 64x64 · RGBA 인가.
  B. 알파 비율          : alpha==0 / alpha>=250(불투명) / 반투명(0<alpha<250) 비율 리포트.
  C. bounding box       : 크기(w x h)와 t0/t1/t2 등급 간 편차.
  D. 평균 밝기          : 회색 슬롯(#8b8b8b)에서 묻히지 않는지(휘도 하한).
  E. 연결 성분          : 고립된 부스러기 픽셀/끊어진 칼날(8-방향 connected components),
                           내부 구멍(투명 픽셀), 45° 대각선 정렬(PCA 주축 각도).
  F. JSON 참조 정합성   : items/*.json -> models/*.json -> textures/*.png 경로 존재,
                           갓이터 모델 display = 바닐라 공식 handheld(gui 오버라이드 없음).
  G. pack.mcmeta        : min_format [97, 1] / max_format 97 확인.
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
# 서로 같은 실루엣이어야 하는 등급 묶음(t0/t1/t2)
TIER_GROUPS = [
    ("flame_sword", ["ego_sword_01", "ego_sword_01_t1", "ego_sword_01_t2"]),
    ("thunder_axe", ["ego_thunder_axe_01", "ego_thunder_axe_01_t1", "ego_thunder_axe_01_t2"]),
    ("jincheon", ["ego_jincheon_01", "ego_jincheon_01_t1", "ego_jincheon_01_t2"]),
    ("god_eater", STRICT_WEAPONS),
    ("frost_bow", ["ego_frost_bow_01", "ego_frost_bow_01_t1", "ego_frost_bow_01_t2"]),
]

SIZE = 64                       # 64x64 고정
SEMI_WARN = 5.0                 # 반투명 비율 경고 (%)
SEMI_FAIL = 15.0                # 반투명 비율 차단 (%)
OPAQUE_WARN = 12.0              # 불투명(alpha>=250) 비율 경고 하한 (%)
OPAQUE_FAIL = 8.0               # 불투명 비율 차단 하한 (%)
LUM_WARN = 72.0                 # 평균 휘도 경고 하한
LUM_FAIL = 65.0                 # 평균 휘도 차단 하한
BBOX_MIN = 44                   # bounding box 최소 변 길이(px)
BBOX_MAX = 60                   # bounding box 최대 변 길이(px)
TIER_DEV_WARN = 4               # 등급 간 bbox 편차 경고 (px)
TIER_DEV_FAIL = 8               # 등급 간 bbox 편차 차단 (px)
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
    return {
        "size": im.size, "mode": mode,
        "zero": zero, "opaque": opaque, "semi": semi,
        "mean_lum": mean_lum,
        "bbox": bbox, "bw": bw, "bh": bh,
        "comps": comps, "holes": holes, "angle": angle,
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


def check_shape(r, name, m, strict):
    if m["bbox"] is None:
        r.add("FAIL" if strict else "WARN", name, "가시 픽셀이 없습니다")
        return
    if not (BBOX_MIN <= m["bw"] <= BBOX_MAX and BBOX_MIN <= m["bh"] <= BBOX_MAX):
        r.add("FAIL" if strict else "WARN", name,
              f"bounding box {m['bw']}x{m['bh']} 가 허용 범위({BBOX_MIN}~{BBOX_MAX}) 밖")
    else:
        r.add("PASS", name, f"bbox {m['bw']}x{m['bh']} (허용 {BBOX_MIN}~{BBOX_MAX})")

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

    # 갓이터 모델 display = 바닐라 공식 handheld (1인칭 z=25 · 3인칭 z=55 · gui 오버라이드 없음)
    for n in STRICT_WEAPONS:
        mp = os.path.join(models_dir, "item", "ego", n + ".json")
        if not os.path.exists(mp):
            r.add("FAIL", "model:" + n, "모델 JSON 없음")
            continue
        data = json.load(open(mp, encoding="utf-8"))
        disp = data.get("display", {})
        ok = True
        detail = []
        if data.get("parent") != "minecraft:item/handheld":
            ok = False
            detail.append(f"parent={data.get('parent')}")
        if "gui" in disp:
            ok = False
            detail.append("gui 오버라이드 존재")
        for key, exp in VANILLA_HANDHELD.items():
            d = disp.get(key)
            if not isinstance(d, dict):
                ok = False
                detail.append(f"{key} 누락")
                continue
            if d.get("rotation") != exp["rotation"]:
                ok = False
                detail.append(f"{key}.rotation={d.get('rotation')} != {exp['rotation']}")
            if any(abs(float(d.get("translation", [0, 0, 0])[i]) - exp["translation"][i]) > 1e-6 for i in range(3)):
                ok = False
                detail.append(f"{key}.translation={d.get('translation')} != {exp['translation']}")
            sc = d.get("scale", [1, 1, 1])
            if any(abs(float(sc[i]) - exp["scale"]) > 1e-6 for i in range(3)):
                ok = False
                detail.append(f"{key}.scale={sc} != {exp['scale']}")
        if ok:
            r.add("PASS", "display:" + n, "바닐라 공식 item/handheld 그대로 (1인칭 z=25 · 3인칭 z=55 · gui 오버라이드 없음)")
        else:
            r.add("FAIL", "display:" + n, "; ".join(detail))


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
    all_textures = all_weapons + MOB_MATERIALS
    metrics = {}
    print(f"== RoyMC 리소스팩 PNG 검사: {pack_root}")
    print(f"   엄격(FAIL) 대상: {', '.join(STRICT_WEAPONS + MOB_MATERIALS)}  |  기존 파일은 WARN만"
          + (" (--strict-all: 전체 엄격)" if strict_all else ""))
    print("-" * 100)
    print(f"{'texture':34s} {'size':>8s} {'mode':5s} {'zero%':>6s} {'opaque%':>8s} {'semi%':>6s} {'lum':>6s} {'bbox':>14s} {'comps':>6s} {'holes':>6s} {'angle':>6s}")
    for name in all_textures:
        is_mob = name in MOB_MATERIALS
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
        if m["size"] != (SIZE, SIZE):
            r.add("FAIL", name, f"해상도 {m['size']} != {SIZE}x{SIZE}")
        elif m["mode"] != "RGBA":
            r.add("FAIL", name, f"모드 {m['mode']} != RGBA")
        else:
            r.add("PASS", name, "64x64 RGBA")
        check_alpha(r, name, m, strict)
        check_shape(r, name, m, strict)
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
