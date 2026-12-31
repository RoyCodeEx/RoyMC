package com.roy.royvisual.ego;

import com.roy.royrpg.api.event.RoyEgoEnhanceEvent;
import com.roy.royrpg.api.event.RoyEgoSkillEvent;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.util.Vector;

import java.util.function.ToIntFunction;

/**
 * 에고 스킬·강화 연출 (RoyVisual).
 *
 * <p>0.2.0 — {@link RoyEgoSkillEvent} · {@link RoyEgoEnhanceEvent} 첫 연동(에고별 단일 파티클).</p>
 * <p>0.2.1 — 에고 5종 고유 스킬 연출로 확장: 무기별 파티클 종류·색(DUST)·형태(전방/링/회오리/오라)를
 * 구분하고, {@code getSkillKey()} 로 같은 무기의 두 스킬도 다르게 표현한다.
 * (갓이터 {@code corrosive_slash}=부식의 참격 · {@code devour}=포식 회복 오라 포함)</p>
 *
 * <ul>
 *   <li>파티클은 시전자 본인에게만 전송한다({@code player.spawnParticle}).</li>
 *   <li>개인 토글({@code /royvisual particles on|low|off} · PDC {@code royvisual:season_particles})을
 *       그대로 존중한다 — off(0) 0개, low(2) 각 count의 1/2(최소 1), on(1) 전체 count.</li>
 *   <li>{@code getLevel()} 은 강화 단계(0~5)이며 높을수록 count가 커진다.</li>
 * </ul>
 */
public final class EgoVisualListener implements Listener {

    // ---- 색 팔레트 ----
    /** 적염도 — 주황 불꽃·용암 */
    private static final Color ORANGE = Color.fromRGB(0xFF7A1A);
    private static final Color EMBER = Color.fromRGB(0xFFC24A);
    /** 천뢰부 — 청백 번개 스파크 */
    private static final Color CYAN_WHITE = Color.fromRGB(0x7CE8FF);
    private static final Color SPARK_WHITE = Color.fromRGB(0xFFFFFF);
    /** 빙월궁 — 서리·청록 얼음 기운 */
    private static final Color ICE_WHITE = Color.fromRGB(0xE0F2FE);
    private static final Color ICE_TEAL = Color.fromRGB(0x38BDF8);
    /** 진천 — 묵직한 암금색·백색 충격파 */
    private static final Color DARK_GOLD = Color.fromRGB(0xC9A227);
    private static final Color GOLD_SHADE = Color.fromRGB(0x8A6A12);
    private static final Color IMPACT_WHITE = Color.fromRGB(0xF2F2F2);
    /** 갓이터 — 보라빛/어두운 위더 부식 기운 */
    private static final Color CORRUPT_PURPLE = Color.fromRGB(0x7B3FE4);
    private static final Color CORRUPT_LAVENDER = Color.fromRGB(0xB47CFF);
    private static final Color DEVOUR_GLOW = Color.fromRGB(0xE2CCFF);

    private final ToIntFunction<Player> toggle;

    public EgoVisualListener(ToIntFunction<Player> toggle) {
        this.toggle = toggle;
    }

    // ------------------------------------------------------------------
    // 스킬 (RoyEgoSkillEvent — 발동 순간 1회)
    // ------------------------------------------------------------------

    @EventHandler
    public void onSkill(RoyEgoSkillEvent event) {
        Player p = event.getPlayer();
        if (p == null) {
            return;
        }
        int t = toggle.applyAsInt(p);
        if (t == 0) {
            return;
        }
        boolean low = t == 2;
        int lv = Math.max(0, Math.min(5, event.getLevel()));
        String ego = event.getEgoId() == null ? "" : event.getEgoId();
        String skill = event.getSkillKey() == null ? "" : event.getSkillKey();
        Location origin = event.getOrigin();
        if (origin == null) {
            origin = p.getLocation();
        }
        Location at = origin.clone().add(0, 1, 0);
        switch (ego) {
            case "flame_sword" -> flameSword(p, at, skill, lv, low);
            case "thunder_axe" -> thunderAxe(p, at, skill, lv, low);
            case "frost_bow" -> frostBow(p, at, skill, lv, low);
            case "jincheon" -> jincheon(p, at, skill, lv, low);
            case "god_eater" -> godEater(p, at, skill, lv, low);
            default -> burst(p, at, Particle.CRIT, cnt(low, 60 + lv * 15), 1.2, 0.8, 1.2, 0.06);
        }
    }

    /** 🔥 적염도 — 화염/용암 불꽃 계열 */
    private void flameSword(Player p, Location at, String skill, int lv, boolean low) {
        burst(p, at, Particle.FLAME, cnt(low, 24 + lv * 4), 1.0, 0.7, 1.0, 0.05);
        burst(p, at, Particle.SOUL_FIRE_FLAME, cnt(low, 12 + lv * 2), 0.9, 0.6, 0.9, 0.04);
        dust(p, at, ORANGE, 1.0f, cnt(low, 18 + lv * 3), 1.1, 0.7, 1.1);
        dust(p, at, EMBER, 0.8f, cnt(low, 10 + lv * 2), 1.0, 0.6, 1.0);
        burst(p, at, Particle.LAVA, cnt(low, 5 + lv), 0.8, 0.5, 0.8, 0.0);
        switch (skill) {
            case "flame_path" -> {
                // 전방 5.5칸 불길 — 지면을 따라 FLAME·SMALL_FLAME
                Vector dir = forward(p);
                int n = cnt(low, 8 + lv);
                for (int i = 0; i < n; i++) {
                    Location l = at.clone().add(dir.clone().multiply(1.0 + 0.55 * i));
                    l.setY(at.getY() - 1.0);
                    p.spawnParticle(Particle.FLAME, l, 1, 0.15, 0.05, 0.15, 0.01);
                    p.spawnParticle(Particle.SMALL_FLAME, l, 1, 0.15, 0.05, 0.15, 0.01);
                }
            }
            case "flame_whirlwind" -> {
                // 반경 3.0 회전 불길 고리
                ring(p, at, 3.0, Particle.FLAME, cnt(low, 18 + lv * 3));
                ring(p, at, 3.0, Particle.SOUL_FIRE_FLAME, cnt(low, 10 + lv * 2));
                ringDust(p, at, 3.0, ORANGE, 1.1f, cnt(low, 12 + lv * 2));
            }
            default -> { }
        }
    }

    /** ⚡ 천뢰부 — 전격/청백 번개 스파크 계열 */
    private void thunderAxe(Player p, Location at, String skill, int lv, boolean low) {
        burst(p, at, Particle.ELECTRIC_SPARK, cnt(low, 30 + lv * 5), 1.4, 0.9, 1.4, 0.15);
        burst(p, at, Particle.END_ROD, cnt(low, 10 + lv * 2), 1.2, 0.8, 1.2, 0.05);
        dust(p, at, CYAN_WHITE, 1.1f, cnt(low, 16 + lv * 3), 1.3, 0.9, 1.3);
        dust(p, at, SPARK_WHITE, 0.9f, cnt(low, 10 + lv * 2), 1.1, 0.8, 1.1);
        switch (skill) {
            case "chain_lightning" -> {
                // 전방 지그재그 번개줄기 — ELECTRIC_SPARK + END_ROD
                Vector dir = forward(p);
                Vector side = new Vector(-dir.getZ(), 0, dir.getX());
                int n = cnt(low, 7 + lv);
                for (int i = 0; i < n; i++) {
                    double zig = (i % 2 == 0 ? 0.55 : -0.55);
                    Location l = at.clone().add(dir.clone().multiply(1.0 + 0.7 * i))
                            .add(side.clone().multiply(zig));
                    p.spawnParticle(Particle.ELECTRIC_SPARK, l, 2, 0.08, 0.08, 0.08, 0.02);
                    p.spawnParticle(Particle.END_ROD, l, 1, 0.02, 0.02, 0.02, 0.0);
                }
            }
            case "thunder_strike" -> {
                // 머리 위로 떨어지는 낙뢰 기둥
                int n = cnt(low, 8 + lv);
                for (int i = 0; i < n; i++) {
                    Location l = at.clone().add(0, 0.3 + 0.45 * i, 0);
                    p.spawnParticle(Particle.ELECTRIC_SPARK, l, 2, 0.12, 0.05, 0.12, 0.03);
                    p.spawnParticle(Particle.END_ROD, l, 1, 0.04, 0.02, 0.04, 0.0);
                }
                ring(p, at, 3.0, Particle.ELECTRIC_SPARK, cnt(low, 12 + lv * 2));
            }
            default -> { }
        }
    }

    /** ❄ 빙월궁 — 서리/눈꽃/청록 얼음 기운 계열 */
    private void frostBow(Player p, Location at, String skill, int lv, boolean low) {
        burst(p, at, Particle.SNOWFLAKE, cnt(low, 28 + lv * 5), 1.3, 0.9, 1.3, 0.05);
        burst(p, at, Particle.WHITE_ASH, cnt(low, 10 + lv * 2), 1.1, 0.7, 1.1, 0.02);
        dust(p, at, ICE_WHITE, 1.0f, cnt(low, 16 + lv * 3), 1.2, 0.8, 1.2);
        dust(p, at, ICE_TEAL, 1.1f, cnt(low, 14 + lv * 3), 1.3, 0.9, 1.3);
        switch (skill) {
            case "frost_burst" -> {
                // 조준선 직선 3연발 — 눈꽃 + 청록 서리
                Vector dir = forward(p);
                int n = cnt(low, 9 + lv);
                for (int i = 0; i < n; i++) {
                    Location l = at.clone().add(dir.clone().multiply(1.0 + 0.6 * i));
                    p.spawnParticle(Particle.SNOWFLAKE, l, 1, 0.08, 0.08, 0.08, 0.01);
                    p.spawnParticle(Particle.DUST, l, 1, 0.1, 0.1, 0.1, 0, new Particle.DustOptions(ICE_TEAL, 1.0f));
                }
            }
            case "frost_field" -> {
                // 반경 3.0 서리 장판 고리
                ring(p, at.clone().add(0, -0.8, 0), 3.0, Particle.SNOWFLAKE, cnt(low, 16 + lv * 3));
                ringDust(p, at.clone().add(0, -0.8, 0), 3.0, ICE_TEAL, 1.2f, cnt(low, 12 + lv * 2));
                ring(p, at.clone().add(0, -0.6, 0), 3.0, Particle.WHITE_ASH, cnt(low, 8 + lv * 2));
            }
            default -> { }
        }
    }

    /** ⚔ 진천 — 묵직한 암금색/백색 충격파·회오리 계열 */
    private void jincheon(Player p, Location at, String skill, int lv, boolean low) {
        burst(p, at, Particle.CRIT, cnt(low, 20 + lv * 4), 1.2, 0.9, 1.2, 0.08);
        burst(p, at, Particle.SWEEP_ATTACK, cnt(low, 6 + lv), 1.0, 0.4, 1.0, 0.0);
        burst(p, at, Particle.CLOUD, cnt(low, 8 + lv * 2), 1.2, 0.6, 1.2, 0.02);
        dust(p, at, DARK_GOLD, 1.3f, cnt(low, 18 + lv * 3), 1.3, 0.8, 1.3);
        dust(p, at, IMPACT_WHITE, 1.0f, cnt(low, 12 + lv * 2), 1.1, 0.7, 1.1);
        switch (skill) {
            case "shockwave" -> {
                // 땅을 타고 퍼지는 암금색 충격파 고리
                Location base = at.clone().add(0, -0.9, 0);
                ring(p, base, 3.5, Particle.SWEEP_ATTACK, cnt(low, 12 + lv * 2));
                ringDust(p, base, 3.5, DARK_GOLD, 1.5f, cnt(low, 14 + lv * 3));
                ringDust(p, base, 3.5, IMPACT_WHITE, 1.0f, cnt(low, 10 + lv * 2));
                burst(p, at, Particle.EXPLOSION, cnt(low, 2 + lv / 2), 0.4, 0.2, 0.4, 0.0);
            }
            case "cheonbung" -> {
                // 중심으로 휘몰리는 회오리 — CLOUD + 암금색 DUST
                int n = cnt(low, 14 + lv * 2);
                for (int i = 0; i < n; i++) {
                    double angle = i * 0.9;
                    double radius = 2.5 * (1.0 - (i / (double) (n + 1)));
                    double x = at.getX() + Math.cos(angle) * radius;
                    double z = at.getZ() + Math.sin(angle) * radius;
                    double y = at.getY() + 0.1 + (i % 3) * 0.45;
                    p.spawnParticle(Particle.CLOUD, x, y, z, 1, 0.02, 0.02, 0.02, 0.0);
                    p.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, new Particle.DustOptions(DARK_GOLD, 1.2f));
                }
                ringDust(p, at.clone().add(0, -0.9, 0), 2.6, GOLD_SHADE, 1.3f, cnt(low, 10 + lv * 2));
            }
            default -> { }
        }
    }

    /** 🌑 갓이터 — 보라빛/어두운 위더 부식 기운 (corrosive_slash · devour 회복 오라 포함) */
    private void godEater(Player p, Location at, String skill, int lv, boolean low) {
        burst(p, at, Particle.SMOKE, cnt(low, 20 + lv * 4), 1.1, 0.8, 1.1, 0.06);
        burst(p, at, Particle.WITCH, cnt(low, 10 + lv * 2), 1.0, 0.7, 1.0, 0.02);
        burst(p, at, Particle.SCULK_SOUL, cnt(low, 8 + lv * 2), 0.9, 0.6, 0.9, 0.04);
        dust(p, at, CORRUPT_PURPLE, 1.2f, cnt(low, 18 + lv * 3), 1.2, 0.8, 1.2);
        dust(p, at, CORRUPT_LAVENDER, 1.0f, cnt(low, 12 + lv * 2), 1.1, 0.8, 1.1);
        switch (skill) {
            case "corrosive_slash" -> {
                // 부식의 참격 — 전방 5칸 부채꼴 참격(SWEEP_ATTACK) + 보라 부식 안개
                burst(p, at, Particle.SWEEP_ATTACK, cnt(low, 6 + lv), 1.2, 0.3, 1.2, 0.0);
                Vector dir = forward(p);
                int n = cnt(low, 8 + lv);
                for (int i = 0; i < n; i++) {
                    double offset = (i - (n - 1) / 2.0) * 0.18; // 부채꼴 각도
                    Vector ray = rotateY(dir, offset).multiply(1.2 + 0.5 * (i % 3));
                    Location l = at.clone().add(ray);
                    p.spawnParticle(Particle.WITCH, l, 1, 0.1, 0.1, 0.1, 0.01);
                    p.spawnParticle(Particle.DUST, l, 1, 0.1, 0.1, 0.1, 0,
                            new Particle.DustOptions(CORRUPT_PURPLE, 1.1f));
                }
            }
            case "devour" -> {
                // 포식 — 체력을 삼키는 회복 오라: 위로 솟는 REVERSE_PORTAL + HEART + 연자주 DUST
                ring(p, at.clone().add(0, -1.0, 0), 1.2, Particle.REVERSE_PORTAL, cnt(low, 16 + lv * 3));
                ringDust(p, at.clone().add(0, -1.0, 0), 1.2, DEVOUR_GLOW, 1.1f, cnt(low, 12 + lv * 2));
                burst(p, at.clone().add(0, 0.4, 0), Particle.HEART, cnt(low, 5 + lv), 0.6, 0.5, 0.6, 0.0);
                burst(p, at, Particle.SCULK_SOUL, cnt(low, 6 + lv), 0.6, 0.8, 0.6, 0.05);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------
    // 강화 (RoyEgoEnhanceEvent — 시도당 1회 · 0.2.0 그대로)
    // ------------------------------------------------------------------

    @EventHandler
    public void onEnhance(RoyEgoEnhanceEvent event) {
        Player p = event.getPlayer();
        if (p == null) {
            return;
        }
        int t = toggle.applyAsInt(p);
        if (t == 0) {
            return;
        }
        Particle particle = event.isSuccess() ? Particle.FIREWORK : Particle.SMOKE;
        int count = t == 1 ? 120 : 40;
        p.spawnParticle(particle, p.getLocation().add(0, 1.5, 0), count, 1.0, 1.0, 1.0, 0.08);
    }

    // ------------------------------------------------------------------
    // 공용 헬퍼
    // ------------------------------------------------------------------

    /** 개인 토글 low(2)면 on count의 1/2(최소 1), 아니면 on count 그대로. */
    private static int cnt(boolean low, int on) {
        return low ? Math.max(1, on / 2) : on;
    }

    private static void burst(Player p, Location at, Particle particle, int count,
                              double ox, double oy, double oz, double extra) {
        p.spawnParticle(particle, at, count, ox, oy, oz, extra);
    }

    private static void dust(Player p, Location at, Color color, float size, int count,
                             double ox, double oy, double oz) {
        p.spawnParticle(Particle.DUST, at, count, ox, oy, oz, 0.0, new Particle.DustOptions(color, size));
    }

    /** 중심에서 반경 radius 인 원 위에 균등하게 points개 파티클(각 1개). */
    private static void ring(Player p, Location center, double radius, Particle particle, int points) {
        int n = Math.max(1, points);
        for (int i = 0; i < n; i++) {
            double angle = 2 * Math.PI * i / n;
            double x = center.getX() + Math.cos(angle) * radius;
            double z = center.getZ() + Math.sin(angle) * radius;
            p.spawnParticle(particle, x, center.getY() + 0.2, z, 1, 0.0, 0.05, 0.0, 0.01);
        }
    }

    /** 중심에서 반경 radius 인 원 위에 색 DUST를 균등하게 points개. */
    private static void ringDust(Player p, Location center, double radius, Color color, float size, int points) {
        int n = Math.max(1, points);
        for (int i = 0; i < n; i++) {
            double angle = 2 * Math.PI * i / n;
            double x = center.getX() + Math.cos(angle) * radius;
            double z = center.getZ() + Math.sin(angle) * radius;
            p.spawnParticle(Particle.DUST, x, center.getY() + 0.2, z, 1, 0.0, 0.05, 0.0, 0.0,
                    new Particle.DustOptions(color, size));
        }
    }

    /** 플레이어 수평 시선 방향(길이 1). 바라보는 방향이 수직이면 +X축. */
    private static Vector forward(Player p) {
        Vector dir = p.getLocation() != null ? p.getLocation().getDirection() : null;
        if (dir == null) {
            return new Vector(1, 0, 0);
        }
        dir = dir.clone().setY(0);
        if (dir.lengthSquared() < 1e-6) {
            return new Vector(1, 0, 0);
        }
        return dir.normalize();
    }

    private static Vector rotateY(Vector v, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vector(v.getX() * cos + v.getZ() * sin, 0, -v.getX() * sin + v.getZ() * cos);
    }
}
