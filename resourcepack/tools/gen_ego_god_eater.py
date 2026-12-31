"""RoyMC 리소스팩 v2.2.1 — [에고] 갓이터(ego_god_eater_01 / _t1 / _t2) 64x64 픽셀아트 생성기.

바닐라 표준 45° 대각선(좌하=손잡이 → 우상=칼끝, 축: x + y = 63)에 맞춰
불투명(alpha 255) 픽셀아트로 새로 그린다.
- t0 (기본)      : 짙은 흑요석/슬레이트 칼날 + 은빛 엣지 + 절제된 부식 균열/보라 포인트
- t1 (각성)      : 균열에서 보라 기운 확장 + 가드/코어 발광 강화 + 보라 테두리
- t2 (최종 각성) : 선명한 보라/연자주 룬 + 깔끔한 기운 이펙트(외곽 광채, 부스러기 0)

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
OUTLINE = (18, 13, 31)
OBS_D = (41, 34, 58)      # 흑요석 어두움
OBS_M = (59, 52, 84)      # 흑요석 중간
OBS_L = (79, 72, 108)     # 흑요석 밝음
STEEL_SH = (137, 150, 176)
STEEL_M = (185, 197, 218)
STEEL_B = (233, 239, 249)
STEEL_W = (250, 252, 255)
WITHER_D = (111, 132, 154)  # 위더 청회색
WITHER_L = (170, 195, 214)
FULLER = (24, 19, 40)
P_DIM = (123, 63, 228)     # #7b3fe4
P_MID = (155, 92, 240)
P_BRI = (180, 124, 255)    # #b47cff
P_LAV = (226, 204, 255)
P_WHT = (246, 238, 255)


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


# 축 좌표: u = (x - y)/√2 (좌하 -36 → 우상 +38), v = (x + y - 63)/√2 (+ = 우하)
BLADE_START = -16.0
BLADE_TIP = 38.0
GUARD_C = -18.8
GUARD_SWEEP = 0.36
GUARD_HALF = 10.4
POMMEL_U = -36.2


def blade_hw(u):
    """칼날 반폭. 가드(-16) → 칼끝(38)."""
    if u < BLADE_START or u > BLADE_TIP:
        return 0.0
    if u <= 4.0:
        return 4.5
    if u <= 17.0:
        return 4.5 + (5.7 - 4.5) * (u - 4.0) / 13.0
    if u <= 28.0:
        return 5.7 + (4.6 - 5.7) * (u - 17.0) / 11.0
    if u <= 35.5:
        return 4.6 + (2.0 - 4.6) * (u - 28.0) / 7.5
    return 2.0 + (0.35 - 2.0) * (u - 35.5) / 2.5


def spine_tooth(u):
    """등(spine) 쪽 톱니 3개 — '신을 먹는 이빨' 실루엣. u 0~20."""
    if u < 0.0 or u > 20.5:
        return 0.0
    ph = (u % 6.8)
    if ph < 2.8:
        return 1.9 * (1.0 - ph / 2.8)
    return 0.0


# (u, v) 폴리라인 균열 — 가드 쪽에서 칼날 안쪽으로 뻗는 부식 균열
CRACKS = [
    [(-11.0, -3.4), (-9.0, -2.0), (-7.4, -0.6), (-8.2, 0.8), (-6.0, 2.2), (-4.4, 3.2)],
    [(3.0, -4.4), (4.0, -2.6), (2.4, -1.0), (3.6, 0.8), (2.8, 2.4)],
    [(14.0, 5.0), (12.8, 3.2), (14.4, 1.6), (13.2, 0.0)],
    [(23.0, -4.6), (24.0, -2.8), (22.6, -1.2), (23.8, 0.4)],
]

# t0 절제 보라 룬 3점
RUNE_BASE = [-6.0, 7.0, 20.0]


def dist_seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    if dx == 0 and dy == 0:
        return math.hypot(px - ax, py - ay)
    t = ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)
    t = max(0.0, min(1.0, t))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def crack_dist(u, v, cracks):
    best = 1e9
    for pl in cracks:
        for i in range(len(pl) - 1):
            d = dist_seg(u, v, pl[i][0], pl[i][1], pl[i + 1][0], pl[i + 1][1])
            if d < best:
                best = d
    return best


def render(tier):
    """tier: 0 기본, 1 각성, 2 최종 각성."""
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    px = img.load()
    for y in range(S):
        for x in range(S):
            cx, cy = x + 0.5, y + 0.5
            u = ((cx - 32.0) - (cy - 32.0)) * SQ
            v = ((cx - 32.0) + (cy - 32.0)) * SQ
            c = None

            # ---------- 1) 칼날 ----------
            hw = blade_hw(u)
            tooth = spine_tooth(u) if v < 0 else 0.0
            hw_s = hw + tooth
            if hw > 0 and abs(v) <= hw_s + 1e-9:
                if v < -hw:
                    # 톱니(이빨) 부분 — 흑요석 + 보라 끝단
                    c = OUTLINE if abs(v) > hw_s - 0.9 else (P_MID if tier >= 1 else OBS_M)
                else:
                    d = v / hw
                    if d < -0.84:
                        c = OUTLINE
                    elif d < -0.60:
                        c = OBS_D
                    elif d < -0.24:
                        c = OBS_M
                    elif d < 0.16:
                        c = FULLER
                    elif d < 0.50:
                        c = OBS_L
                    elif d < 0.78:
                        c = STEEL_SH
                    elif d < 0.91:
                        c = STEEL_M if (int(u) % 3) else STEEL_SH
                    else:
                        c = STEEL_B if (int(u) % 5) else STEEL_W

                    # 위더 청회색 코어 띠 (칼날 안쪽, 흰 테두리)
                    if -0.24 <= d < -0.15 and -14.0 <= u <= 2.0:
                        c = WITHER_D
                    if 0.42 <= d < 0.50 and -12.0 <= u <= 8.0 and (int(u) % 4 < 2):
                        c = WITHER_L

                    # 풀러(중심 홈) 룬
                    if abs(v) < 1.55 and -14.5 <= u <= 35.0:
                        if tier == 0:
                            on = any(abs(u - ru) <= 1.0 for ru in RUNE_BASE)
                            c = P_DIM if on else FULLER
                        elif tier == 1:
                            seg = (u + 14.5) % 6.0
                            if seg < 2.0:
                                c = P_BRI if (int(u) % 2 == 0) else P_MID
                            elif seg < 2.8:
                                c = P_DIM
                            else:
                                c = FULLER
                        else:
                            seg = (u + 14.5) % 6.0
                            if seg < 1.8:
                                c = P_LAV if (int(u) % 2 == 0) else P_BRI
                            elif seg < 2.8:
                                c = P_BRI if (int(u) % 2 == 0) else P_MID
                            else:
                                c = FULLER

                    # 칼끝 보라빛 팁
                    if u > 33.0 and abs(v) <= hw:
                        tipc = [P_MID, P_BRI, P_LAV][tier]
                        if abs(v) < hw * 0.5:
                            c = tipc
                        elif v > 0.25 * hw:
                            c = P_MID if tier == 0 else (P_BRI if tier == 1 else P_LAV)

                    # 등(spine) 쪽 보라 포인트
                    if -0.84 <= d < -0.76 and tier >= 1 and u >= -12.0:
                        if tier == 1:
                            if int(u) % 7 < 2:
                                c = P_MID
                        else:
                            if int(u) % 6 < 3:
                                c = P_BRI
                            elif int(u) % 6 == 5:
                                c = P_MID

                    # 균열
                    cd = crack_dist(u, v, CRACKS)
                    if cd < 0.62 and d < 0.84:
                        if tier == 0:
                            c = (20, 15, 34) if d < 0.5 else (54, 46, 74)
                        elif tier == 1:
                            c = P_BRI if d < 0.45 else P_MID
                        else:
                            c = P_BRI if d < 0.45 else P_MID
            else:
                # ---------- 2) 칼날 외곽 기운 ----------
                if hw > 0 and -15.0 <= u <= 36.0:
                    if tier == 2:
                        # t2: 등쪽 외곽 얇고 깔끔한 연자주 광채 1px (날쪽은 은빛 엣지가 그대로 보이게)
                        if v < 0 and abs(v) <= hw_s + 1.05:
                            c = P_LAV if int(u) % 6 < 4 else P_BRI
                    elif tier == 1:
                        # t1: 등쪽 부분 보라 기운(칼날 앞쪽 절반)
                        if v < 0 and abs(v) <= hw_s + 0.85 and 4.0 <= u <= 31.0 and int(u) % 6 < 4:
                            c = P_DIM if int(u) % 2 else P_MID

            # ---------- 3) 가드(십자 가드 · 위로 휘는 뿔) ----------
            if c is None and abs(v) <= GUARD_HALF:
                gu = u - GUARD_C
                if abs(v) > 2.0:
                    gu -= GUARD_SWEEP * (abs(v) - 2.0)
                thick = 2.35 if abs(v) <= 7.8 else max(0.75, 2.35 - (abs(v) - 7.8) * 0.62)
                if abs(gu) <= thick:
                    if abs(gu) <= 1.7 and abs(v) <= 2.2:
                        # 중앙 코어 보석
                        core = [P_DIM, P_BRI, P_LAV][tier]
                        hi = [P_MID, P_LAV, P_WHT][tier]
                        c = hi if (gu > 0.2 and v < 0.3) else core
                    elif abs(gu) >= thick - 1.05:
                        c = [STEEL_SH, STEEL_M, STEEL_B][tier]
                    elif abs(v) >= 7.0:
                        c = P_MID if tier >= 1 else OBS_L
                    else:
                        c = OBS_D
                        if tier >= 1 and abs(v) > 3.6 and int(abs(v)) % 3 == 0:
                            c = P_DIM if tier == 1 else P_MID
                elif tier == 2 and abs(gu) <= thick + 0.6 and abs(v) <= 6.0:
                    c = P_BRI

            # ---------- 4) 손잡이 ----------
            if c is None and -33.6 <= u < -20.2 and abs(v) <= 1.85:
                c = OBS_D
                if int(u * 1.2) % 3 == 0:
                    c = OBS_L if tier == 0 else (P_DIM if tier == 1 else P_MID)
                if abs(v) >= 1.45:
                    c = OBS_M
            # 가드-손잡이 연결 철환
            if c is None and -20.8 <= u < -19.6 and abs(v) <= 2.5:
                c = STEEL_SH if tier >= 1 else OBS_L

            # ---------- 5) 폼멜(보석 장식) ----------
            du = (u - POMMEL_U) / 2.4
            dv = v / 2.9
            r2 = du * du + dv * dv
            if r2 <= 1.0:
                if r2 > 0.60:
                    c = OUTLINE if tier == 0 else P_DIM
                elif du + dv < -0.35:
                    c = [P_BRI, P_LAV, P_WHT][tier]
                else:
                    c = [P_DIM, P_BRI, P_LAV][tier]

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
    for y in range(S):
        for x in range(S):
            if arr[x, y][3] == 0 and not outside[y][x]:
                col = None
                for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1),
                               (x - 1, y - 1), (x + 1, y - 1), (x - 1, y + 1), (x + 1, y + 1)):
                    if 0 <= nx < S and 0 <= ny < S and arr[nx, ny][3] == 255:
                        col = arr[nx, ny]
                        break
                arr[x, y] = col if col is not None else OBS_D + (255,)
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
