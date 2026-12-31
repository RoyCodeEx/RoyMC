"""RoyMC 리소스팩 v2.3.1 — [에고] 갓이터(ego_god_eater_01 / _t1 / _t2) 64x64 픽셀아트 생성기.

v2.2.1의 '둥근 몽둥이' 실루엣을 버리고 **신을 베는 대검(위더/시듬)** 실루엣으로 전면 재제작.
바닐라 표준 45° 대각선(좌하=폼멜 → 우상=칼끝, 축: x - y = 0, u = (x-y)/√2, v = (x+y-64)/√2)에 맞춘
불투명(alpha 255) 픽셀아트.

  - 폼멜: 얇고 각진 마름모 폼멜 (보라 코어)
  - 그립: 가는 흑요석 손잡이 + 강철 밴드 2개
  - 가드: 날개형 십자 가드 (앞(칼끝 쪽)으로 휘어 뻗는 뾰족한 두 날개 + 중앙 코어 보석)
  - 검신: 밑동이 넓고 칼끝으로 갈수록 매끄럽게 좁아지는 양날 대검 (긴 테이퍼 → 바늘 같은 칼끝)
      · v < 0 (칼등): 흑요석 어두운 면 + 청회색 베벨 + 어두운 윤곽
      · v > 0 (날):   청회색 → 강철 → 은백색 하이라이트의 예리한 날
      · 중앙: 깊은 공허 풀러(혈조) + 갈라진 시듬 균열
  - t0 (기본)      : 절제된 어두운 균열 + 드문드문한 보라 룬 + 어두운 보석 (외곽 오라 없음)
  - t1 (3강)       : 균열·룬 발광(P2/P3), 칼등 쪽 보라 오라(부분), 밝아진 가드 날개·보석
  - t2 (5강)       : 칼등·날 양쪽을 감싸는 연자주 에너지 오라, 백보라 룬·균열, 밝은 가드/폼멜

사용법:
    python3 resourcepack/tools/gen_ego_god_eater.py [출력 폴더]
    기본 출력 폴더: resourcepack/assets/roymc/textures/item/ego
    (실행 후 resourcepack/tools/check_textures.py 로 FAIL 0건을 확인한다.)
"""
from PIL import Image
import math
import os
import sys

S = 64
SQ = 1.0 / math.sqrt(2.0)

# ---- 팔레트 ----
OUTLINE = (14, 10, 26)      # 어두운 윤곽
OBS_0 = (26, 22, 44)        # 흑요석 가장 어두움
OBS_1 = (42, 36, 68)        # 흑요석 중간
OBS_2 = (64, 56, 98)        # 흑요석 밝음
OBS_3 = (86, 80, 124)       # 흑요석 슬레이트 밝음
WTH_0 = (92, 112, 140)      # 위더 청회색 어두움
WTH_1 = (112, 138, 166)     # 위더 청회색 중간
WTH_2 = (150, 178, 204)     # 위더 청회색 밝음
STL_0 = (140, 156, 184)     # 강철 어두움
STL_1 = (186, 200, 222)     # 강철 중간
STL_2 = (224, 234, 248)     # 강철 밝음
STL_3 = (248, 251, 255)     # 은백색 하이라이트
P_0 = (84, 44, 158)         # 보라 어두움
P_1 = (122, 66, 222)        # 보라
P_2 = (158, 98, 244)        # 보라 중간
P_3 = (190, 140, 255)       # 보라 밝음
P_4 = (228, 208, 255)       # 연자주
P_5 = (248, 242, 255)       # 백보라
FULLER_D = (13, 9, 26)      # 공허 풀러 바닥
FULLER_RIM = (32, 26, 56)   # 풀러 테두리

# ---- 검신 반폭 프로파일: (u, 반폭 hw) — 밑동 넓음 → 칼끝 뾰족 (연속 테이퍼) ----
BLADE_PTS = [
    (-19.8, 0.00), (-19.4, 1.60), (-18.0, 2.60), (-16.0, 3.60),
    (-13.0, 4.45), (-9.0, 5.10), (-4.0, 5.60), (1.0, 5.78),
    (6.0, 5.62), (11.0, 5.26), (16.0, 4.78), (20.5, 4.22),
    (24.5, 3.62), (28.0, 3.02), (31.0, 2.42), (33.5, 1.84),
    (35.5, 1.28), (37.0, 0.76), (38.0, 0.40), (39.0, 0.00),
]
FULLER_U0, FULLER_U1 = -17.4, 31.0      # 풀러(혈조) 범위
FULLER_HW = 1.05

# ---- 시듬 균열(혈조에서 갈라져 나가는 지그재그) ----
CRACKS = [
    # 칼등(v<0) 쪽: 풀러에서 칼등 윤곽까지 지그재그
    [(-14.5, -1.0), (-13.4, -1.9), (-14.3, -2.7), (-13.2, -3.5), (-14.0, -4.2)],
    [(-5.8, -1.0), (-4.8, -1.9), (-5.7, -2.6), (-4.7, -3.4)],
    [(3.5, -1.0), (2.5, -1.8), (3.4, -2.6), (2.6, -3.4), (3.2, -4.0)],
    [(12.5, -1.0), (13.4, -1.8), (12.6, -2.5), (13.3, -3.2)],
    [(22.5, -1.0), (21.8, -1.7), (22.6, -2.3)],
    # 날(v>0) 쪽: 은빛 엣지 직전까지
    [(-10.0, 1.0), (-9.0, 1.8), (-9.9, 2.5), (-9.0, 3.2)],
    [(0.0, 1.0), (1.0, 1.7), (0.2, 2.4), (1.1, 3.1)],
    [(9.0, 1.0), (9.9, 1.8), (9.1, 2.5), (10.0, 3.1)],
    [(18.5, 1.0), (19.3, 1.6), (18.6, 2.2)],
]

# t0 절제 룬 위치 (풀러 중심선)
RUNE_T0 = [-15.6, -9.4, -2.2, 5.4, 12.6, 19.8, 26.4, 29.6]


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def blade_hw(u):
    """검신 반폭(조각별 선형)."""
    if u < BLADE_PTS[0][0] or u > BLADE_PTS[-1][0]:
        return 0.0
    for i in range(len(BLADE_PTS) - 1):
        u0, h0 = BLADE_PTS[i]
        u1, h1 = BLADE_PTS[i + 1]
        if u0 <= u <= u1:
            t = 0.0 if u1 == u0 else (u - u0) / (u1 - u0)
            return h0 + (h1 - h0) * t
    return 0.0


def dist_seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return math.hypot(px - ax, py - ay)
    t = ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)
    t = max(0.0, min(1.0, t))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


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


# ------------------------------------------------------------------ 검신
def fuller_color(u, v, av, tier):
    """공허 풀러(혈조) + 중앙 룬선. t1/t2는 풀러 가장자리로 보라 발광이 배어 나온다."""
    if av > 1.02:                       # 풀러 바깥 발광 림
        if tier == 0:
            return FULLER_RIM
        if tier == 1:
            return P_0
        return P_1
    if av > 0.84:                       # 풀러 안쪽 가장자리
        if tier == 0:
            return FULLER_RIM
        if tier == 1:
            return P_0 if int(u) % 2 == 0 else FULLER_D
        return P_2 if int(u) % 2 == 0 else P_1
    if av <= 0.48:                      # 중앙 룬선
        if tier == 0:
            on = any(abs(u - r) <= 0.70 for r in RUNE_T0)
            return P_1 if on else FULLER_D
        if tier == 1:
            seg = (u - FULLER_U0) % 6.0
            return P_3 if seg < 1.6 else FULLER_D
        seg = (u - FULLER_U0) % 4.8
        if seg < 2.4:
            return P_5 if (seg < 0.9) else P_4
        return P_2
    if tier == 2 and av <= 1.30:        # t2: 풀러 바깥 2차 발광
        return P_0 if int(u) % 2 == 0 else P_1
    return FULLER_D


def blade_color(u, v, hw, tier):
    """검신 픽셀 색. v<0 = 칼등(어두운 슬레이트), v>0 = 날(은백색 엣지)."""
    av = abs(v)
    d = v / hw
    in_fuller = (FULLER_U0 <= u <= FULLER_U1) and av <= FULLER_HW + 0.15 and hw >= 2.0
    # 1) 시듬 균열 (풀러 위도 가로질러 이어지고, 날 가장자리 하이라이트 띠는 건드리지 않음)
    if FULLER_U0 - 1.6 <= u <= FULLER_U1 + 0.5 and abs(d) <= 0.82:
        cd = crack_dist(u, v)
        if cd <= 0.44:
            return (10, 7, 18) if tier == 0 else (P_3 if tier == 1 else P_5)
        if cd <= 0.80:
            return (60, 48, 104) if tier == 0 else (P_2 if tier == 1 else P_4)
        if cd <= 1.05 and tier == 2:
            return P_3
    # 2) 풀러(혈조)
    if in_fuller:
        return fuller_color(u, v, av, tier)
    # 3) 단면 음영 (칼등 → 풀러 / 풀러 → 날)
    if v < 0:
        # 칼등 쪽(d: -1 = 바깥 윤곽, 0 = 중심): 얇은 어두운 윤곽 + 청회색 베벨 + 슬레이트 몸체
        if d <= -0.86:
            return OUTLINE
        if d > -0.86 and d <= -0.62:
            return WTH_0 if (int(u * 1.4) % 3 == 0) else OBS_3
        if d > -0.62 and d <= -0.30:
            return OBS_3 if (int(u * 1.1) % 3 == 0) else OBS_2
        return OBS_2 if (int(u * 1.1) % 3 == 0) else OBS_1
    # 날 쪽: 은백색 엣지 → 강철 → 청회색 → 슬레이트
    if d > 0.86:
        return STL_3 if (int(u * 1.5) % 4 != 0) else STL_2
    if d > 0.64:
        return STL_2 if (int(u * 1.5) % 5 == 0) else STL_1
    if d > 0.48:
        return STL_1 if (int(u * 1.2) % 3 == 0) else STL_0
    if d > 0.34:
        return WTH_1 if (int(u * 1.2) % 4 == 0) else WTH_0
    if d > 0.20:
        return OBS_3 if (int(u) % 3 == 0) else OBS_2
    return OBS_2


def aura_color(u, v, hw, tier):
    """검신 바깥 1px 오라 (t1 = 칼등 부분, t2 = 칼등+날 전체)."""
    if v < 0:
        if -19.0 <= u <= 34.5 and -(hw + 1.05) <= v < -hw:
            if tier == 1:
                if u <= 30.5 and (int(u) % 6 < 4):
                    return P_2 if int(u) % 2 == 0 else P_1
            else:
                return P_4 if int(u) % 6 < 4 else P_3
    else:
        if tier == 2 and -10.0 <= u <= 35.0 and hw < v <= hw + 0.95:
            return P_3 if int(u) % 5 < 3 else P_2
    return None


# ------------------------------------------------------------------ 가드
GUARD_C = -21.7


def guard_color(u, v, tier):
    """날개형 십자 가드: 중앙 블록+코어 보석, 앞으로 휘어 뻗는 뾰족한 두 날개."""
    av = abs(v)
    du = u - GUARD_C
    # 중앙 블록 (베벨 사각형)
    if abs(du) <= 2.0 and av <= 2.65:
        # 코어 보석 (세로 타원형)
        r = (du / 1.55) ** 2 + (v / 1.95) ** 2
        if r <= 1.0:
            if r <= 0.30:
                return [P_2, P_4, P_5][tier]
            return [P_1, P_2, P_3][tier] if du < 0 else [P_1, P_3, P_4][tier]
        # 블록 테두리(은빛/강철)
        if abs(du) >= 1.42 or av >= 2.18:
            return [STL_0, STL_1, STL_2][tier] if v > 0 else [STL_0, STL_1, STL_1][tier]
        return OBS_1
    # 날개: |v| 2.0 → 11.4, 칼끝 쪽으로 휘며 뾰족하게
    if 2.0 <= av <= 11.4:
        t = av - 2.0
        uc = -21.6 + 0.10 * t + 0.045 * t * t
        th = 1.55 * (1.0 - (t / 9.4) ** 1.15) + 0.22
        w = (u - uc) / th
        if abs(w) <= 1.0:
            if w > 0.52:            # 앞쪽(칼끝 쪽) 날 — 은빛
                return [STL_1, STL_2, STL_3][tier]
            if w > 0.20:            # 강철 몸체
                return [STL_0, STL_1, STL_1][tier]
            if w >= -0.30:          # 중심 룬선
                if tier == 0:
                    return P_1 if int(av * 1.25) % 4 == 0 else OBS_1
                return [P_1, P_3, P_4][tier] if int(av * 1.25) % 3 != 0 else [P_1, P_2, P_3][tier]
            if w >= -0.68:          # 뒤쪽 몸체
                return OBS_1
            return OUTLINE if tier < 2 else P_1   # 뒤쪽 윤곽 (t2는 보라 기운)
    return None


# ------------------------------------------------------------------ 손잡이·폼멜
def grip_color(u, v, tier):
    av = abs(v)
    # 가드-손잡이 연결 철환
    if -23.7 <= u < -22.6 and av <= 1.70:
        return [STL_0, STL_1, STL_2][tier] if av > 0.55 else [OBS_2, STL_0, STL_1][tier]
    if -34.5 <= u < -23.7 and av <= 1.30:
        # 강철 밴드 2개
        for bu in (-31.2, -27.0):
            if abs(u - bu) <= 0.60 and av <= 1.64:
                return [STL_0, STL_1, STL_2][tier] if av > 0.5 else [P_1, P_2, P_3][tier]
        if av > 1.04:
            return OUTLINE if v < 0 else OBS_2
        # 원통 음영
        if v > 0.45:
            return OBS_2 if av < 0.95 else OBS_1
        if v < -0.35:
            return OBS_0
        return OBS_1
    return None


POMMEL_PTS = [(-38.8, 0.00), (-37.6, 1.55), (-36.3, 2.75), (-35.2, 2.40), (-34.5, 1.30)]


def pommel_hw(u):
    if u < POMMEL_PTS[0][0] or u > POMMEL_PTS[-1][0]:
        return 0.0
    for i in range(len(POMMEL_PTS) - 1):
        u0, h0 = POMMEL_PTS[i]
        u1, h1 = POMMEL_PTS[i + 1]
        if u0 <= u <= u1:
            t = 0.0 if u1 == u0 else (u - u0) / (u1 - u0)
            return h0 + (h1 - h0) * t
    return 0.0


def pommel_color(u, v, tier):
    av = abs(v)
    hw = pommel_hw(u)
    if hw <= 0 or av > hw:
        return None
    e = hw - av
    if e < 0.72:
        return OUTLINE if v < 0 else [STL_0, STL_1, STL_2][tier]
    r = ((u + 36.2) / 1.25) ** 2 + (v / 1.42) ** 2
    if r <= 1.0:
        if r <= 0.32:
            return [P_2, P_4, P_5][tier]
        return [P_1, P_3, P_4][tier] if u > -36.1 else [P_0, P_2, P_3][tier]
    return OBS_2 if v > 0 else OBS_1


# ------------------------------------------------------------------ 렌더
def render(tier):
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    px = img.load()
    for y in range(S):
        for x in range(S):
            cx, cy = x + 0.5, y + 0.5
            u = ((cx - 32.0) - (cy - 32.0)) * SQ
            v = ((cx - 32.0) + (cy - 32.0)) * SQ
            c = None
            hw = blade_hw(u)
            if hw > 0 and abs(v) <= hw:
                c = blade_color(u, v, hw, tier)
            elif hw > 0 and tier >= 1:
                c = aura_color(u, v, hw, tier)
            if c is None:
                c = guard_color(u, v, tier)
            if c is None:
                c = grip_color(u, v, tier)
            if c is None:
                c = pommel_color(u, v, tier)
            if c is not None:
                px[x, y] = (c[0], c[1], c[2], 255)

    # 내부에 갇힌 투명 픽셀(구멍)만 테두리 flood-fill 로 찾아 인접 불투명 색으로 메운다 — 구멍 0 보장
    arr = img.load()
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
        print('wrote', name)


if __name__ == '__main__':
    main()
