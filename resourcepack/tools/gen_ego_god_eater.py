"""RoyMC 리소스팩 v2.4.0 — [에고] 갓이터(ego_god_eater_01 / _t1 / _t2) 128x128 픽셀아트 생성기.

v2.3.1의 64x64 디자인을 128x128로 올리고 **'생선/몽둥이' 느낌을 없앤 정통 직선형 양날 대검**으로 재설계했습니다.
바닐라 표준 45° 대각선(좌하=폼멜 → 우상=칼끝, 축: u = ((X-32)-(Y-32))/√2, v = ((X-32)+(Y-32))/√2,
X·Y 는 64px 등가 좌표 = 128px 픽셀중심/2 → 1 설계 단위 = 128px 에서 2px)에 맞춘 불투명(alpha 255) 픽셀아트.

  - 폼멜   : 각진 마름모 카운터웨이트 (보라 코어)
  - 그립   : 길고 가는 흑요석 손잡이 (리본 감김 + 강철 밴드 3개)
  - 가드   : 넓고 각진 십자 가드 — 칼끝 쪽으로 휘어 뻗어 끝이 뾰족한 두 날개 + 중앙 코어 보석
  - 검신   : **가드 앞에서 폭이 최대(반폭 7.3)이고 칼끝까지 완전히 직선으로 예리하게 좁아지는** 양날 대검
             (불룩한 배·둥근 중간부 없음 · 양쪽 날 모두 은백색 엣지 하이라이트 · 128px 금속 브러시 광택)
             · 중앙에 곧게 뻗은 공허 풀러(혈조) + 중앙 룬선
             · 풀러에서 양쪽 날로 갈라지는 시듬(void) 균열
  - t0 (기본) : 절제된 어두운 균열 + 드문드문한 보라 룬 + 어두운 보석 (외곽 오라 없음)
  - t1 (3강)  : 균열·룬 발광, 칼등 쪽 부분 보라 오라, 밝아진 가드 날개·보석
  - t2 (5강)  : 칼등·날 양쪽을 감싸는 연자주 에너지 오라, 백보라 룬·균열, 밝은 가드/폼멜

사용법:
    python3 resourcepack/tools/gen_ego_god_eater.py [출력 폴더]
    기본 출력 폴더: resourcepack/assets/roymc/textures/item/ego
    (실행 후 resourcepack/tools/check_textures.py 로 FAIL 0건을 확인한다.)
"""
from PIL import Image
import math
import os
import sys

S = 128                 # 출력 해상도 128x128
K = S / 64.0            # 128px 좌표 → 64px 등가 설계 좌표(=2)
SQ = 1.0 / math.sqrt(2.0)

# ---- 팔레트 ----
OUTLINE = (14, 10, 26)      # 어두운 윤곽
OBS_0 = (26, 22, 44)        # 흑요석 가장 어두움
OBS_1 = (42, 36, 68)        # 흑요석 중간
OBS_2 = (64, 56, 98)        # 흑요석 밝음
OBS_3 = (88, 82, 126)       # 흑요석 슬레이트 밝음
WTH_0 = (92, 112, 140)      # 위더 청회색 어두움
WTH_1 = (114, 140, 168)     # 위더 청회색 중간
WTH_2 = (152, 180, 206)     # 위더 청회색 밝음
STL_0 = (142, 158, 186)     # 강철 어두움
STL_1 = (188, 202, 224)     # 강철 중간
STL_2 = (226, 236, 249)     # 강철 밝음
STL_3 = (249, 252, 255)     # 은백색 하이라이트
P_0 = (84, 44, 158)         # 보라 어두움
P_1 = (122, 66, 222)        # 보라
P_2 = (158, 98, 244)        # 보라 중간
P_3 = (192, 142, 255)       # 보라 밝음
P_4 = (228, 208, 255)       # 연자주
P_5 = (248, 242, 255)       # 백보라
FULLER_D = (13, 9, 26)      # 공허 풀러 바닥
FULLER_RIM = (32, 26, 56)   # 풀러 테두리

# ---- 설계 좌표 (64px 등가 단위 · 1 단위 = 128px 2px) ----
POMMEL_TIP_U = -39.5
POMMEL_END_U = -35.9
GRIP_END_U = -25.6
COLLAR_END_U = -24.5
GUARD_END_U = -20.0
BLADE_START_U = -19.8
BLADE_TIP_U = 39.6
BLADE_MAX_HW = 7.3          # 가드 앞 최대 반폭 (칼끝까지 직선 테이퍼)
FULLER_U0, FULLER_U1 = -16.6, 30.2
FULLER_HW = 0.80

# 폼멜 반폭 프로파일 (u, hw)
POMMEL_PTS = [(-39.5, 0.00), (-38.7, 1.25), (-37.6, 2.15), (-36.5, 1.55), (-35.9, 1.20)]


def lerp(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def piecewise(pts, u):
    if u < pts[0][0] or u > pts[-1][0]:
        return 0.0
    for i in range(len(pts) - 1):
        u0, h0 = pts[i]
        u1, h1 = pts[i + 1]
        if u0 <= u <= u1:
            t = 0.0 if u1 == u0 else (u - u0) / (u1 - u0)
            return h0 + (h1 - h0) * t
    return 0.0


def blade_hw(u):
    """검신 반폭 — 가드 앞(BLADE_START_U)에서 최대, 칼끝까지 완전 직선으로 0까지 감소."""
    if u < BLADE_START_U - 0.9 or u > BLADE_TIP_U:
        return 0.0
    if u < BLADE_START_U:
        # 가드에 물리는 밑동 숄더 (0.9 단위에 걸쳐 4.4 → 7.3 로 벌어짐)
        t = (u - (BLADE_START_U - 0.9)) / 0.9
        return 4.4 + (BLADE_MAX_HW - 4.4) * max(0.0, min(1.0, t))
    return BLADE_MAX_HW * (BLADE_TIP_U - u) / (BLADE_TIP_U - BLADE_START_U)


def dist_seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return math.hypot(px - ax, py - ay)
    t = ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)
    t = max(0.0, min(1.0, t))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def build_cracks():
    """풀러에서 양쪽 날로 갈라지는 지그재그 시듬 균열 (u, v) 경로 목록 — 128px 용으로 촘촘하게."""
    cracks = []
    # (시작 u, 방향 side, 도달 비율, 지그재그 폭)
    specs_pos = [(-14.2, 0.86, 0.50), (-4.6, 0.80, 0.46), (5.6, 0.84, 0.50), (15.4, 0.72, 0.42),
                 (24.6, 0.58, 0.34), (31.8, 0.42, 0.22)]
    specs_neg = [(-16.2, 0.84, 0.46), (-7.2, 0.80, 0.44), (2.4, 0.86, 0.50), (11.4, 0.72, 0.40),
                 (20.2, 0.64, 0.36), (28.0, 0.52, 0.28)]
    for side, specs in ((1.0, specs_pos), (-1.0, specs_neg)):
        for u0, reach, zig in specs:
            pts = [(u0, 1.0 * side)]
            v = 1.0
            k = 0
            while True:
                vmax = blade_hw(u0 + k * 0.5) * reach
                if v >= vmax:
                    break
                v += 0.72
                # 칼끝 쪽으로 비스듬히 뻗는 지그재그 균열 (사다리 꼴 방지: u 드리프트 + 작은 지그재그)
                uu = u0 + 0.58 * (k + 1) + ((zig if k % 2 == 0 else -zig * 0.85) * 0.58)
                pts.append((uu, v * side))
                k += 1
                if k > 12:
                    break
            cracks.append(pts)
    return cracks


CRACKS = build_cracks()


def crack_dist(u, v):
    best = 1e9
    for pl in CRACKS:
        for i in range(len(pl) - 1):
            d = dist_seg(u, v, pl[i][0], pl[i][1], pl[i + 1][0], pl[i + 1][1])
            if d < best:
                best = d
                if best <= 0.0:
                    return best
    return best


def tier_shade(col, tier):
    """등급 밝기: t0 절제(어둡게) · t1 기본 · t2 밝게."""
    if tier == 0:
        return lerp(col, (22, 18, 40), 0.28)
    if tier == 2:
        return lerp(col, (255, 255, 255), 0.10)
    return col


# ------------------------------------------------------------------ 검신
def fuller_color(u, v, av, tier):
    if av > 0.98:                        # 풀러 바깥 발광 림
        if tier == 0:
            return FULLER_RIM
        if tier == 1:
            return P_0
        return P_1
    if av > FULLER_HW:                   # 풀러 테두리
        if tier == 0:
            return FULLER_RIM
        return P_0 if tier == 1 else P_2
    if av <= 0.30:                       # 중앙 룬선
        if tier == 0:
            on = (int(round((u + 40.0) * 1.2)) % 9) < 2 and -16.0 <= u <= 28.0
            return P_1 if on else FULLER_D
        if tier == 1:
            seg = (u - FULLER_U0) % 4.4
            return P_3 if seg < 1.5 else FULLER_D
        seg = (u - FULLER_U0) % 3.2
        if seg < 1.9:
            return P_5 if seg < 0.8 else P_4
        return P_2
    if tier == 2 and av <= 1.16:         # t2: 풀러 2차 발광
        return P_1 if int(u * 2) % 2 == 0 else P_0
    return FULLER_D


def blade_color(u, v, hw, tier):
    """검신 픽셀 색. v<0 = 칼등(푸른 강철), v>0 = 날(밝은 은백 강철) — 양쪽 날 모두 은빛 엣지."""
    av = abs(v)
    d = v / hw
    # 1) 시듬 균열 (풀러 위도 가로질러 이어지고, 날 가장자리 하이라이트 띠는 건드리지 않음)
    if FULLER_U0 - 1.2 <= u <= FULLER_U1 + 6.5 and abs(d) <= 0.90:
        cd = crack_dist(u, v)
        if cd <= 0.26:
            if tier == 0:
                return (10, 7, 18)
            return P_3 if tier == 1 else P_5
        if cd <= 0.52:
            if tier == 0:
                return (58, 46, 104)
            return P_2 if tier == 1 else P_4
        if cd <= 0.78 and tier == 2:
            return P_3
        if cd <= 0.62 and tier == 1:
            return P_0
    # 2) 풀러(혈조)
    if FULLER_U0 <= u <= FULLER_U1 and av <= FULLER_HW + 0.2 and hw >= 2.0:
        return fuller_color(u, v, av, tier)
    # 3) 검신 면 — 양쪽 날 은빛 엣지 + 브러시드 강철 결
    brush = int(u * 2.3 + v * 0.9) % 7
    if v > 0:
        # 밝은 날 쪽
        if d > 0.925:
            return STL_3 if brush not in (0, 4) else STL_2
        if d > 0.80:
            return STL_2 if brush not in (1,) else STL_1
        if d > 0.64:
            return STL_1 if brush not in (2,) else STL_0
        if d > 0.50:
            return lerp(WTH_2, STL_1, 0.45) if brush != 3 else WTH_2
        if d > 0.34:
            return WTH_1 if brush not in (0,) else WTH_2
        if d > 0.20:
            return WTH_0 if brush not in (5,) else WTH_1
        if d > 0.10:
            return OBS_3 if brush not in (2,) else WTH_0
        return OBS_2
    # 칼등 쪽 (푸른 강철 — 살짝 어둡지만 날은 은빛)
    if d < -0.925:
        return STL_2 if brush not in (0, 3) else STL_1
    if d < -0.80:
        return STL_1 if brush not in (1,) else STL_0
    if d < -0.64:
        return lerp(STL_0, WTH_2, 0.35) if brush != 4 else STL_0
    if d < -0.48:
        return WTH_1 if brush not in (2,) else WTH_2
    if d < -0.32:
        return WTH_0 if brush not in (5,) else WTH_1
    if d < -0.18:
        return OBS_3 if brush not in (1,) else WTH_0
    if d < -0.08:
        return OBS_3 if brush == 0 else OBS_2
    return OBS_2


def aura_color(u, v, hw, tier):
    """검신 바깥 1px 오라 (t1 = 칼등 부분, t2 = 칼등+날 전체)."""
    if hw <= 0.0:
        return None
    if v < 0:
        if -17.5 <= u <= 36.0 and -(hw + 1.02) <= v < -hw:
            if tier == 1:
                if u <= 31.0 and int(u * 2) % 8 < 5:
                    return P_2 if int(u * 2) % 4 == 0 else P_1
            elif tier == 2:
                return P_4 if int(u * 2) % 8 < 5 else P_3
    else:
        if tier == 2 and -17.5 <= u <= 37.0 and hw < v <= hw + 0.95:
            return P_3 if int(u * 2) % 7 < 4 else P_2
    return None


# ------------------------------------------------------------------ 가드 (넓고 각진 십자 가드)
GUARD_C = -22.4
GUARD_HALF_U = 2.15
GUARD_BLOCK_V = 3.45
WING_REACH = 13.4
WING_T0 = 3.4


def guard_color(u, v, tier):
    av = abs(v)
    du = u - GUARD_C
    # 1) 중앙 블록 (모서리 깎인 각진 판)
    if abs(du) <= GUARD_HALF_U and av <= GUARD_BLOCK_V:
        if av > 2.55 and abs(du) > 1.45:
            return None  # 모서리 컷
        # 코어 보석 (세로 다이아)
        r = abs(du) / 1.42 + av / 2.55
        if r <= 1.0:
            if r <= 0.30:
                return [P_2, P_4, P_5][tier]
            if r <= 0.62:
                return [P_1, P_3, P_4][tier] if du > 0 else [P_1, P_2, P_4][tier]
            return [P_1, P_2, P_3][tier] if du < 0 else [P_0, P_1, P_2][tier]
        # 블록 테두리 (은빛/강철)
        if abs(du) >= 1.62 or av >= 2.95:
            if av >= 2.95 and abs(du) <= 0.3:
                return [P_1, P_3, P_4][tier]  # 위아래 룬 점
            return [STL_0, STL_1, STL_2][tier] if du > 0 else [STL_0, STL_1, STL_1][tier]
        # 블록 몸체 (각진 베벨)
        if du > 0.35:
            return [OBS_3, STL_0, STL_1][tier]
        return [OBS_2, OBS_3, STL_0][tier]
    # 2) 날개: |v| 3.3 → 12.2, 칼끝 쪽으로 휘어 뻗으며 뾰족하게
    if WING_T0 <= av <= WING_REACH:
        t = av - WING_T0
        span = WING_REACH - WING_T0
        uc = GUARD_C + 0.07 * t + 0.026 * t * t          # 칼끝 쪽으로 완만하게 휘어 오름
        th = 1.85 * (1.0 - (t / span) ** 1.35) + 0.22
        w = (u - uc) / th
        if abs(w) <= 1.0:
            if w > 0.42:                                # 앞쪽(칼끝 쪽) 날 — 은빛
                return [STL_1, STL_2, STL_3][tier]
            if w > 0.12:                                # 강철 몸체
                return [STL_0, STL_1, STL_1][tier] if int(t * 2) % 3 != 0 else [OBS_3, STL_0, STL_1][tier]
            if w >= -0.34:                              # 중심 룬선
                if tier == 0:
                    return P_1 if int(t * 1.6) % 4 == 0 else OBS_1
                return [P_1, P_3, P_4][tier] if int(t * 1.6) % 3 != 0 else [P_1, P_2, P_3][tier]
            if w >= -0.72:                              # 뒤쪽 몸체
                return [OBS_1, OBS_2, OBS_2][tier]
            return OUTLINE if tier < 2 else P_1         # 뒤쪽 윤곽 (t2는 보라 기운)
    return None


# ------------------------------------------------------------------ 손잡이·폼멜
def grip_color(u, v, tier):
    av = abs(v)
    # 가드-손잡이 연결 철환
    if GRIP_END_U <= u < COLLAR_END_U and av <= 1.75:
        if av > 1.35:
            return OUTLINE
        return [STL_0, STL_1, STL_2][tier] if av > 0.62 else [OBS_2, STL_0, STL_1][tier]
    if POMMEL_END_U <= u < GRIP_END_U and av <= 1.18:
        # 강철 밴드 3개
        for bu in (-34.0, -31.0, -28.0):
            if abs(u - bu) <= 0.28 and av <= 1.36:
                if av > 1.10:
                    return OUTLINE
                return [STL_0, STL_1, STL_2][tier] if av > 0.5 else [P_1, P_2, P_3][tier]
        if av > 1.02:
            return OUTLINE if v < 0 else OBS_2
        # 리본 감김 (대각선 줄무늬)
        wrap = int((u + v * 1.35) * 2.4) % 4
        if v > 0.42:
            return OBS_2 if wrap != 0 else OBS_3
        if v < -0.35:
            return OBS_0 if wrap != 0 else OBS_1
        return OBS_1 if wrap != 0 else OBS_2
    return None


def pommel_color(u, v, tier):
    av = abs(v)
    hw = piecewise(POMMEL_PTS, u)
    if hw <= 0 or av > hw:
        return None
    e = hw - av
    if e < 0.34:
        return OUTLINE if v < 0 else [STL_0, STL_1, STL_2][tier]
    r = ((u + 37.7) / 1.05) ** 2 + (v / 1.25) ** 2
    if r <= 1.0:
        if r <= 0.30:
            return [P_2, P_4, P_5][tier]
        return [P_1, P_3, P_4][tier] if u > -37.7 else [P_0, P_2, P_3][tier]
    if av > hw - 0.95 and u < -37.3:
        return [OBS_3, STL_0, STL_1][tier]
    return OBS_2 if v > 0 else OBS_1


# ------------------------------------------------------------------ 렌더
def shade(col, tier):
    return tier_shade(col, tier) if col is not None else None


def render(tier):
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    px = img.load()
    aura_px = []
    for y in range(S):
        for x in range(S):
            cx, cy = x + 0.5, y + 0.5
            X = cx / K
            Y = cy / K
            u = ((X - 32.0) - (Y - 32.0)) * SQ
            v = ((X - 32.0) + (Y - 32.0)) * SQ
            c = None
            hw = blade_hw(u)
            if hw > 0 and abs(v) <= hw:
                c = shade(blade_color(u, v, hw, tier), tier)
                # 엣지 최외곽 1px 어두운 윤곽 (v>0 밝은 날 쪽은 밝은 엣지 유지)
                if abs(v) > hw - 0.22:
                    c = OUTLINE if v < 0 else STL_3 if tier == 2 else STL_2
            elif hw > 0 and tier >= 1:
                ac = aura_color(u, v, hw, tier)
                if ac is not None:
                    aura_px.append((x, y, ac))
            if c is None:
                g = guard_color(u, v, tier)
                c = shade(g, tier) if g is not None else None
            if c is None:
                gr = grip_color(u, v, tier)
                c = shade(gr, tier) if gr is not None else None
            if c is None:
                pm = pommel_color(u, v, tier)
                c = shade(pm, tier) if pm is not None else None
            if c is not None:
                px[x, y] = (int(round(c[0])), int(round(c[1])), int(round(c[2])), 255)
    for (x, y, ac) in aura_px:
        if px[x, y][3] == 0:
            px[x, y] = (ac[0], ac[1], ac[2], 255)

    # 내부에 갇힌 투명 픽셀(구멍)만 테두리 flood-fill 로 찾아 인접 불투명 색으로 메운다 — 구멍 0 보장
    arr = px
    outside = [[False] * S for _ in range(S)]
    stack = []
    for i in range(S):
        for (x, y) in ((i, 0), (i, S - 1), (0, i), (S - 1, i)):
            if arr[x, y][3] == 0 and not outside[y][x]:
                outside[y][x] = True
                stack.append((x, y))
    while stack:
        cx, cy = stack.pop()
        for nx, ny in ((cx - 1, cy), (cx + 1, cy), (cx, cy - 1), (cx, cy + 1)):
            if 0 <= nx < S and 0 <= ny < S and arr[nx, ny][3] == 0 and not outside[ny][nx]:
                outside[ny][nx] = True
                stack.append((nx, ny))
    filled = 0
    for y in range(S):
        for x in range(S):
            if arr[x, y][3] == 0 and not outside[y][x]:
                col = None
                for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1),
                               (x - 1, y - 1), (x + 1, y - 1), (x - 1, y + 1), (x + 1, y + 1)):
                    if 0 <= nx < S and 0 <= ny < S and arr[nx, ny][3] == 255:
                        col = arr[nx, ny]
                        break
                arr[x, y] = col if col is not None else OBS_0 + (255,)
                filled += 1
    if filled:
        print('  (interior hole fill:', filled, 'px)')
    return img


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    default_out = os.path.normpath(os.path.join(here, '..', 'assets', 'roymc', 'textures', 'item', 'ego'))
    out_dir = sys.argv[1] if len(sys.argv) > 1 else default_out
    os.makedirs(out_dir, exist_ok=True)
    for tier, name in enumerate(['ego_god_eater_01', 'ego_god_eater_01_t1', 'ego_god_eater_01_t2']):
        im = render(tier)
        im.save(os.path.join(out_dir, name + '.png'))
        print('wrote', name, im.size)


if __name__ == '__main__':
    main()
