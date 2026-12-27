package com.roy.roycore.portal;

import java.awt.Color;
import org.bukkit.entity.Player;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;

/**
 * 귀환 주문서 {@code FILLED_MAP} 전용 128×128 픽셀 아트 렌더러 (1.2.1).
 *
 * <p>양피지 배경 + 보라/금색 테두리 + 중앙 마법진·포탈 소용돌이 + 한글 도트 글자
 * <b>귀환</b>(16×16 비트맵)을 Paper API만으로 코드에서 그립니다. 외부 리소스팩·이미지 파일이 필요 없습니다.</p>
 *
 * <p>{@link #render(MapView, MapCanvas, Player)}는 맵 뷰(플레이어)마다 한 번만 그리도록
 * 플래그를 두어, 지도를 보고 있을 때마다 다시 그리지 않습니다.</p>
 */
public final class ScrollMapRenderer extends MapRenderer {
    public static final int MAP_SIZE = 128;

    // ---- 팔레트 ----
    private static final Color BG = new Color(0xF3, 0xE2, 0xB3);
    private static final Color BG_LIGHT = new Color(0xFA, 0xEF, 0xCB);
    private static final Color BG_SHADE = new Color(0xE3, 0xC8, 0x8E);
    private static final Color INK = new Color(0x2A, 0x12, 0x4F);
    private static final Color PURPLE_DARK = new Color(0x2E, 0x10, 0x65);
    private static final Color PURPLE = new Color(0x6D, 0x28, 0xD9);
    private static final Color PURPLE_LIGHT = new Color(0xA7, 0x8B, 0xFA);
    private static final Color GOLD = new Color(0xE0, 0xA5, 0x26);
    private static final Color GOLD_DARK = new Color(0x9A, 0x6B, 0x12);
    private static final Color GOLD_BRIGHT = new Color(0xFF, 0xD4, 0x3B);
    private static final Color SWIRL_DARK = new Color(0x1E, 0x1B, 0x4B);
    private static final Color SWIRL_MID = new Color(0x7C, 0x3A, 0xED);
    private static final Color SPARK = new Color(0x67, 0xE8, 0xF9);

    // ---- 중앙 마법진 ----
    private static final int CIRCLE_X = 64;
    private static final int CIRCLE_Y = 50;

    // ---- 한글 도트 글자 "귀환" (16×16, '#' = 잉크) ----
    public static final String[] GLYPH_GUI = {
            ".#########...##.",
            ".#########...##.",
            "........##...##.",
            "........##...##.",
            "........##...##.",
            "........##...##.",
            "........##...##.",
            "############.##.",
            "############.##.",
            ".....##......##.",
            ".....##......##.",
            ".....##......##.",
            ".....##......##.",
            ".....##......##.",
            ".....##......##.",
            ".....##......##."
    };
    public static final String[] GLYPH_HWAN = {
            "..###.......##..",
            "#######.....##..",
            "#######.....##..",
            "..###.......##..",
            ".#...#......####",
            ".#...#......####",
            ".#...#..##..##..",
            "..###...##..##..",
            "........##..##..",
            ".....#########..",
            ".....#########..",
            ".##.........##..",
            ".##.........##..",
            ".##.............",
            ".###########....",
            ".###########...."
    };
    /** 글자 시작 x 좌표 (두 글자 16+4+16=36 → 가운데 정렬). */
    public static final int TEXT_X = (MAP_SIZE - (16 + 4 + 16)) / 2;
    /** 글자 시작 y 좌표. */
    public static final int TEXT_Y = 97;
    /** 글자 사이 간격. */
    public static final int TEXT_GAP = 4;

    private volatile boolean drawn;

    public ScrollMapRenderer() {
        // contextual=false: 맵마다 렌더러 하나가 공유됩니다.
        super(false);
    }

    @Override
    public void render(MapView map, MapCanvas canvas, Player player) {
        if (drawn) {
            return;
        }
        synchronized (this) {
            if (drawn) {
                return;
            }
            paint(canvas);
            drawn = true;
        }
    }

    /** 이미 한 번 그렸는지 여부 (테스트·디버그용). */
    public boolean isDrawn() {
        return drawn;
    }

    /** 다시 그리도록 플래그를 초기화합니다 (맵 데이터가 초기화된 경우 등). */
    public void resetDrawn() {
        drawn = false;
    }

    /** 128×128 귀환 주문서 그림을 캔버스에 그립니다. */
    public static void paint(MapCanvas canvas) {
        if (canvas == null) {
            return;
        }
        // 1) 양피지 배경 + 미세한 종이 결
        for (int y = 0; y < MAP_SIZE; y++) {
            for (int x = 0; x < MAP_SIZE; x++) {
                Color c = BG;
                if (((x * 13 + y * 7) % 23) == 0) {
                    c = BG_SHADE;
                } else if (((x * 5 + y * 11) % 37) == 0) {
                    c = BG_LIGHT;
                }
                canvas.setPixelColor(x, y, c);
            }
        }

        // 2) 보라/금색 장식 테두리 (가장자리에서의 거리로 결정)
        for (int y = 0; y < MAP_SIZE; y++) {
            for (int x = 0; x < MAP_SIZE; x++) {
                int d = Math.min(Math.min(x, y), Math.min(MAP_SIZE - 1 - x, MAP_SIZE - 1 - y));
                if (d <= 1) {
                    canvas.setPixelColor(x, y, INK);
                } else if (d <= 3) {
                    canvas.setPixelColor(x, y, GOLD);
                } else if (d == 4) {
                    canvas.setPixelColor(x, y, ((x + y) & 1) == 0 ? GOLD_BRIGHT : GOLD);
                } else if (d == 5) {
                    canvas.setPixelColor(x, y, PURPLE_DARK);
                } else if (d == 6) {
                    canvas.setPixelColor(x, y, PURPLE);
                } else if (d == 7) {
                    canvas.setPixelColor(x, y, PURPLE_DARK);
                }
            }
        }

        // 3) 네 모서리 금색 다이아 장식
        diamond(canvas, 16, 16, 7);
        diamond(canvas, 111, 16, 7);
        diamond(canvas, 16, 111, 7);
        diamond(canvas, 111, 111, 7);

        // 4) 중앙 마법진 (바깥 보라 링 · 금색 링 · 16방향 룬 눈금)
        for (int y = 0; y < MAP_SIZE; y++) {
            for (int x = 0; x < MAP_SIZE; x++) {
                int dx = x - CIRCLE_X;
                int dy = y - CIRCLE_Y;
                double r = Math.sqrt(dx * dx + dy * dy);
                if (r >= 29.5 && r <= 31.8) {
                    canvas.setPixelColor(x, y, PURPLE_DARK);
                } else if (r >= 27.0 && r < 29.5) {
                    canvas.setPixelColor(x, y, PURPLE);
                } else if (r >= 25.8 && r < 27.0) {
                    canvas.setPixelColor(x, y, GOLD);
                } else if (r >= 20.5 && r < 21.8) {
                    canvas.setPixelColor(x, y, PURPLE_DARK);
                } else if (r >= 19.5 && r < 20.5) {
                    canvas.setPixelColor(x, y, GOLD);
                }
                if (r >= 22.5 && r <= 25.5) {
                    double seg = (Math.atan2(dy, dx) + Math.PI) / (2 * Math.PI) * 16.0;
                    if (Math.abs(seg - Math.round(seg)) < 0.10) {
                        canvas.setPixelColor(x, y, GOLD_BRIGHT);
                    }
                }
            }
        }

        // 5) 마법진 안 8방향 룬 눈금 (짧은 금색/연보라 선)
        for (int k = 0; k < 8; k++) {
            double ang = k * Math.PI / 4 + Math.PI / 8;
            for (int rr = 15; rr <= 18; rr++) {
                int x = (int) Math.round(CIRCLE_X + Math.cos(ang) * rr);
                int y = (int) Math.round(CIRCLE_Y + Math.sin(ang) * rr);
                setPixel(canvas, x, y, (k & 1) == 0 ? GOLD : PURPLE_LIGHT);
            }
        }

        // 6) 포탈 소용돌이 (3바퀴 나선, 2×2 두께)
        final int spiralSteps = 900;
        for (int t = 0; t < spiralSteps; t++) {
            double frac = t / (double) spiralSteps;
            double ang = frac * Math.PI * 2 * 3.0;
            double rr = 3.0 + frac * 13.5;
            int x = (int) Math.round(CIRCLE_X + Math.cos(ang) * rr);
            int y = (int) Math.round(CIRCLE_Y + Math.sin(ang) * rr);
            Color c = ((int) (frac * 6) % 2 == 0) ? PURPLE_LIGHT : SWIRL_MID;
            setPixel(canvas, x, y, c);
            setPixel(canvas, x + 1, y, c);
            setPixel(canvas, x, y + 1, c);
            setPixel(canvas, x + 1, y + 1, c);
        }
        // 소용돌이 중심 어두운 구 + 청록 빛 점
        for (int y = CIRCLE_Y - 4; y <= CIRCLE_Y + 4; y++) {
            for (int x = CIRCLE_X - 4; x <= CIRCLE_X + 4; x++) {
                int dd = (x - CIRCLE_X) * (x - CIRCLE_X) + (y - CIRCLE_Y) * (y - CIRCLE_Y);
                if (dd <= 12) {
                    canvas.setPixelColor(x, y, SWIRL_DARK);
                }
            }
        }
        for (int y = CIRCLE_Y - 2; y <= CIRCLE_Y + 2; y++) {
            for (int x = CIRCLE_X - 2; x <= CIRCLE_X + 2; x++) {
                int dd = (x - CIRCLE_X) * (x - CIRCLE_X) + (y - CIRCLE_Y) * (y - CIRCLE_Y);
                if (dd <= 2) {
                    canvas.setPixelColor(x, y, SPARK);
                }
            }
        }

        // 7) 마법진 위·아래·양옆 작은 반짝이 별
        sparkle(canvas, CIRCLE_X, CIRCLE_Y - 35);
        sparkle(canvas, CIRCLE_X - 35, CIRCLE_Y);
        sparkle(canvas, CIRCLE_X + 35, CIRCLE_Y);
        sparkle(canvas, CIRCLE_X, CIRCLE_Y + 35);

        // 8) 한글 도트 글자 "귀환" (금색 그림자 + 남보라 잉크)
        drawGlyphShadow(canvas, GLYPH_GUI, TEXT_X, TEXT_Y);
        drawGlyphShadow(canvas, GLYPH_HWAN, TEXT_X + 16 + TEXT_GAP, TEXT_Y);
        drawGlyph(canvas, GLYPH_GUI, TEXT_X, TEXT_Y);
        drawGlyph(canvas, GLYPH_HWAN, TEXT_X + 16 + TEXT_GAP, TEXT_Y);

        // 9) 글자 아래 장식 점선
        for (int dx = -14; dx <= 14; dx += 2) {
            setPixel(canvas, CIRCLE_X + dx, TEXT_Y + 18, Math.abs(dx) > 4 ? GOLD : PURPLE_DARK);
        }
    }

    private static void diamond(MapCanvas canvas, int cx, int cy, int radius) {
        for (int y = cy - radius; y <= cy + radius; y++) {
            for (int x = cx - radius; x <= cx + radius; x++) {
                int dd = Math.abs(x - cx) + Math.abs(y - cy);
                if (dd <= radius) {
                    setPixel(canvas, x, y, INK);
                }
                if (dd <= radius - 2) {
                    setPixel(canvas, x, y, GOLD_BRIGHT);
                }
                if (dd <= 1) {
                    setPixel(canvas, x, y, PURPLE);
                }
            }
        }
    }

    private static void sparkle(MapCanvas canvas, int cx, int cy) {
        setPixel(canvas, cx, cy, GOLD_BRIGHT);
        setPixel(canvas, cx - 1, cy, GOLD);
        setPixel(canvas, cx + 1, cy, GOLD);
        setPixel(canvas, cx, cy - 1, GOLD);
        setPixel(canvas, cx, cy + 1, GOLD);
    }

    private static void drawGlyph(MapCanvas canvas, String[] glyph, int ox, int oy) {
        for (int gy = 0; gy < glyph.length; gy++) {
            String row = glyph[gy];
            for (int gx = 0; gx < row.length(); gx++) {
                if (row.charAt(gx) == '#') {
                    setPixel(canvas, ox + gx, oy + gy, INK);
                }
            }
        }
    }

    private static void drawGlyphShadow(MapCanvas canvas, String[] glyph, int ox, int oy) {
        for (int gy = 0; gy < glyph.length; gy++) {
            String row = glyph[gy];
            for (int gx = 0; gx < row.length(); gx++) {
                if (row.charAt(gx) == '#') {
                    setPixel(canvas, ox + gx + 1, oy + gy + 1, GOLD_DARK);
                }
            }
        }
    }

    private static void setPixel(MapCanvas canvas, int x, int y, Color color) {
        if (x >= 0 && x < MAP_SIZE && y >= 0 && y < MAP_SIZE) {
            canvas.setPixelColor(x, y, color);
        }
    }
}
