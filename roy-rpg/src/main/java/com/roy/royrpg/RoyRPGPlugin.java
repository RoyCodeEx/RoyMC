package com.roy.royrpg;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceShop;
import com.roy.royrpg.armor.LegendaryArmorGui;
import com.roy.royrpg.armor.LegendaryArmorListener;
import com.roy.royrpg.armor.LegendaryArmorService;
import com.roy.royrpg.bounty.BountyService;
import com.roy.royrpg.cache.PlacedBlockCache;
import com.roy.royrpg.cache.PlacedBlockListener;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.MarkService;
import com.roy.royrpg.combat.ProjectileTagger;
import com.roy.royrpg.combat.RootService;
import com.roy.royrpg.command.JobCommand;
import com.roy.royrpg.command.RoyRpgCommand;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.ego.EgoAnvilGui;
import com.roy.royrpg.ego.EgoCodexGui;
import com.roy.royrpg.ego.EgoListener;
import com.roy.royrpg.ego.EgoNpcGui;
import com.roy.royrpg.ego.EgoNpcService;
import com.roy.royrpg.ego.EgoService;
import com.roy.royrpg.ego.EgoSelectGui;
import com.roy.royrpg.ego.EgoSkillService;
import com.roy.royrpg.ego.EgoTestPanelGui;
import com.roy.royrpg.enchants.AlertService;
import com.roy.royrpg.enchants.AnvilListener;
import com.roy.royrpg.enchants.ArmorEnchantListener;
import com.roy.royrpg.enchants.ArmorEnchantTask;
import com.roy.royrpg.enchants.EnchantBookService;
import com.roy.royrpg.enchants.EnchantCombatListener;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.gui.RoyMenu;
import com.roy.royrpg.hud.SidebarHudService;
import com.roy.royrpg.hud.XpBossBarService;
import com.roy.royrpg.job.ExcavatorAbility;
import com.roy.royrpg.job.FarmerAbility;
import com.roy.royrpg.job.FisherAbility;
import com.roy.royrpg.job.JobPassiveTask;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.LumberjackAbility;
import com.roy.royrpg.job.MinerAbility;
import com.roy.royrpg.party.PartyCommand;
import com.roy.royrpg.party.PartyListener;
import com.roy.royrpg.party.PartyMenu;
import com.roy.royrpg.party.PartyService;
import com.roy.royrpg.quest.QuestBoardGui;
import com.roy.royrpg.quest.QuestService;
import com.roy.royrpg.rest.CampfireRestService;
import com.roy.royrpg.scaling.MobScalingService;
import com.roy.royrpg.settings.PlayerToggleService;
import com.roy.royrpg.skill.SkillChainService;
import com.roy.royrpg.skill.SkillCooldownService;
import com.roy.royrpg.skill.SkillHudService;
import com.roy.royrpg.skill.SkillInputDispatcher;
import com.roy.royrpg.skill.SkillSelectionService;
import com.roy.royrpg.skill.SkillService;
import com.roy.royrpg.special.SpecialMobFactory;
import com.roy.royrpg.special.SpecialMobListener;
import com.roy.royrpg.tower.TowerBoardGui;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.tower.TowerListener;
import com.roy.royrpg.tower.TowerRestGui;
import com.roy.royrpg.tower.TowerService;
import com.roy.royrpg.trader.FrontierTraderService;
import com.roy.royrpg.trader.TraderGui;
import com.roy.royrpg.weapon.WeaponProficiencyService;
import com.roy.royrpg.wave.WaveItemFactory;
import com.roy.royrpg.wave.WaveListener;
import com.roy.royrpg.wave.WaveService;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * RoyRPG 0.5.0 — 0.4.0의 스킬·특수 인챈트 20종·보조직업 5종·/roy 통합 GUI·사이드바·XP 보스바 위에
 * 마을 게시판(등록된 독서대) 일일 퀘스트 2개(사냥 고정 + 채집/농사 랜덤, 05:00 KST 경계),
 * 등록된 마을 반경 보호 연동, 분리 월드(worlds.disabled) 기능 비활성 가드를 더합니다.
 * 0.5.1 — /roy에서 연 달력·상점의 "← 돌아가기" 연결, 사이드바 표시 항목 4개 개별 ON/OFF
 * (보조직업·스킬 모드·출석 코인·일일 퀘스트 2줄) + 내 설정 GUI 토글 4개.
 * 0.6.0 — 파티 시스템(PartyService·/party·/roy 🤝 파티 GUI·사이드바 파티원 줄 sb_party·팀킬 방지·
 * 1타 인정 처치 XP 공유·HUNT 퀘스트 합산) + Frontier 전용 동적 몬스터 난이도(MobScalingService).
 * 0.7.0 — 묶음 B: 정예 몬스터 생성기(SpecialMobFactory·SpecialMobListener — ELITE/BOSS·역할 5종·속성 4종, Frontier 전용)
 * + Frontier 야생 자연 스폰 정예 승격(B안: 4% · 반경 64m 2마리 상한 · 관리자 토글)
 * + 현상수배 퀘스트 ELITE_HUNT와 🧭 토벌 나침반(BountyService — CompassMeta 로데스톤 · 액션바 8방위/거리 · 30m 발광 · royrpg_bounties).
 * 0.7.1 — 무기 숙련도 XP 월드 제한: weapon.frontier-only-xp(기본 true)면 Frontier 월드에서만 무기 숙련도 XP를 획득합니다
 * (Homestead·Haven·분리 월드 0 · 타격·처치·파티 공유 XP 모두 WeaponProficiencyService.addXp 한 곳에서 차단 · config-version 8 유지).
 * 0.8.0 — Frontier Wave 이벤트(C-1): 도전장의 뿔피리(PDC roymc:wave_summon_item) · 5웨이브 · 동시 생존 24마리 상한 ·
 * 마지막 웨이브 BOSS(SpecialMobFactory 재사용) · 파티 자동 참여 · 이탈/전멸/시간초과/취소 정리 · 출석 코인(일일 캡 royrpg_wave_coins)
 * · 무기 숙련도 XP 보너스 · RoyVisual 연동 커스텀 이벤트 4종(com.roy.royrpg.api.event) · XP 보스바 억제/복귀 · 퀘스트 WAVE_CLEAR.
 * 0.9.1 — 농사 퀘스트/수확 패치: 일일 '농사' 퀘스트를 괭이 외 도구·맨손 수확에서도 집계(FarmerAbility.onBreak),
 * 괭이 우클릭 1칸 수확 · Shift+우클릭 Lv.8 3×3 범위 수확(PlayerInteractEvent) 추가 · config-version 10 유지.
 * 0.9.2 — 무한의 탑 사망 리스폰 복귀 버그 수정: 사망 화면(WIPE) 중 참가자를 pendingReturns에 확실히 등록하고
 * PlayerRespawnEvent → onParticipantRespawn에서 로비 복귀(SURVIVAL)를 보장 · 탑 방 내부 returnLocation은 기본 로비로 폴백.
 * 0.10.0 — 화염 에고 무기 v1.0: 화염 에고 검(flame_sword · Lv.20 · 화염 공격 · 사거리 +2 · F체인 좌=화염의 길/우=화염 휠윈드)
 * · 강화 0→5강(성공률표 · 누적 공격력 +16 · 쿨감 -25%) · 재료/파편/각성석 3종 · 귀속(owner_uuid)
 * · 사망 미유실(PlayerDeathEvent HIGH · royrpg_ego_pending) · ego_uid 중복 제거 · Haven 대장장이 NPC + 강화 모루
 * · 무한의 탑 5층 보스 파편 / 10층 재료+각성석 / 20층 에고 검 · 커스텀 이벤트 4종(RoyEgo*Event) · config-version 11.
 * 0.10.1 — 대장장이 NPC 확장: 무한의 탑 입장권 구매(일반 30코인 · OP 무료) + OP 전용 무료 테스트 4칸
 * 0.10.2 — OP(player.isOp) 숙련도 레벨 무시(기본 무기 스킬 8종·에고 검 Lv.20 LEVEL_LOW 통과, NOT_OWNER 유지) · NPC 우클릭 500ms 디바운스 + [NPC-DEBUG] 로그 · /roy 관리자 무기 계열 개별 조정 GUI
 * (재료/파편/각성석 1개·Shift 5개 · 화염 에고 검 1자루) · GUI 27 → 36칸 · config-version 12.
 * 0.10.3 — 에고 검 이름 [에고] 적염도(+lore 첫 줄 등급: 에고) · 이름 변경 반영을 위해 config-version 13(0.10.2 → config-v0.10.2.bak.yml) · NPC Shift+우클릭 조건 ego.npc.require-sneak(기본 true) · skipped=no_sneak + 액션바 힌트(1.5초 쿨다운).
 * 0.11.0 — 에고 무기 4종 확장: [에고] 적염도(기존 100% 보존) + 천뢰부(thunder_axe · 도끼 · 감전/체인 라이트닝/낙뢰 강타) ·
 * 빙월궁(frost_bow · 활 · 화살 불필요 자체 무한/얼음 연발/얼음 장판) · 진천(jincheon · 검 · 보조손 봉인/느린 공속/방어 일부 무시/휩쓸기/파쇄 전용 허용) ·
 * 강화 모루 제목 '🔨 강화 모루 · 에고 무기 강화' · 대장장이 NPC GUI 54칸(4종 제작 · OP 테스트 4종) · /royrpg ego give 4종 별칭/탭 · 강화 모루 4종 강화 ·
 * config-version 14(0.10.3 → config-v0.10.3.bak.yml).
 * 0.12.0 — 5번째 에고 무기 [에고] 갓이터(god_eater · NETHERITE_SWORD · 검 숙련도 Lv.20 · 사거리 +3.0 · 적염도보다 1 낮은 기본 공격력):
 * 평타 나약함(WEAKNESS)+둔화(SLOWNESS) 2.5초 + 나약함 대상 +15% 추가 피해 · 좌클릭 부식의 참격(corrosive_slash — 전방 5칸 부채꼴 + 시듬 4.5초 + 소량 피해) ·
 * 우클릭 포식(devour — 갓이터로 입힌 피해 15% 아이템 PDC 누적 · 최대 20HP 상한 · 회복 후 초기화 · 액션바 게이지) ·
 * 대장장이 NPC GUI 54칸(5종 제작 9/11/13/15/17 · OP 테스트 36/38/40/42/44) · /royrpg ego give god_eater|godeater|갓이터 ·
 * config-version 15(0.11.0 → config-v0.11.0.bak.yml).
 * 0.12.1 — 일일 퀘스트 날짜 시드 상관 버그 수정(Objects.hash → SHA-256(uuid:questDay:salt) 앞 8바이트 long 시드) ·
 * 슬롯 2 랜덤 미션 하루 1회 무료 리롤(게시판 GUI 하단 🔄 버튼 · /royrpg quest reroll · 현재와 다른 QuestType 보장 ·
 * 진행도 0 초기화 · DB royrpg_daily_quest_meta 기록 · 이미 받은 뿔피리 유지/신규 WAVE_CLEAR 1회 지급) ·
 * config-version 16(0.12.0 → config-v0.12.0.bak.yml).
 * 0.12.2 — 빙월궁 화살 0개 버그 수정(주손 보유 중 PDC 임시 화살 1개 사전 유지 + 발사 후 보충/회수·드롭/이동 차단) ·
 * 얼음 연발 레이캐스트 + 냉기 파티클 3연발(화살 엔티티 0 · 6.0×3 · 적중 시 둔화) · HUD/액션바 Shift+좌클릭 표기 ·
 * 얼음 장판 파티클 강화(이중 DUST 링 #E0F2FE/#38BDF8/#FFFFFF · SNOWFLAKE 소용돌이 · 상승 서리 기둥 · 착탄 폭발 파편) ·
 * 진천 스킬명(충격파/천붕격)·저음 사운드 교체 · 에고 5종 밸런스(진천 공속 -3.12·강화 +26, 천뢰부 +4.0·강화 +20, 갓이터 +10%·사거리 +2.0) ·
 * 대장장이 GUI 제작 칸 5개 item_model · 강화 모루 공용 문구 · NPC 클릭 상호작용 OFF + /royrpg ego setnpcname ·
 * 아무 블록 우클릭 대장장이 GUI(/royrpg ego setblock|removeblock|blockinfo) · DB royrpg_ego_settings ·
 * config-version 17(0.12.1 → config-v0.12.1.bak.yml).
 * 0.13.0 — 에고 무기 도감 GUI(/royrpg ego codex · 대장장이 GUI의 📖 도감 버튼 49) ·
 * OP 전용 원클릭 테스트 패널(/royrpg test · 0강/5강 지급 · 쿨타임 초기화 · 재료/각성석/입장권 · 낮밤/맑음비 · 구역 경계) ·
 * 기동 로그 버전 문자열 동적 출력(getPluginMeta().getVersion()) · config-version 18(0.12.2 → config-v0.12.2.bak.yml).
 * 0.14.0 — RoyMob 연동(softdepend): 무한의 탑 5/10층 보스 4종 랜덤 · 파티원 개인별 각성석+전용 재료 · 10층 최초 1회 에고 무기 선택 교환권 ·
 * OP 테스트 패널 보스 서브페이지 · 전용 재료 대체 강화(replace-awakening-stone) · config-version 19(0.13.0 → config-v0.13.0.bak.yml).
 * 0.14.1 — 강화 재료 역할 분리: 1~3강 각성석 전용 · 4~5강 해당 무기의 보스 전용 재료 전용(RoyMob 설치 + boss-material-id) ·
 * 갓이터·RoyMob 미설치 시 각성석 안전 폴백 · ego.enhance.material-mode(tier-split 기본 / legacy) · 강화 모루·도감·무기 로어 필요 재료/보유 수량 표시 ·
 * config-version 20(0.14.0 → config-v0.14.0.bak.yml).
 * 0.14.2 — 일일 퀘스트 리롤 횟수 1회 → 2회 (quests.daily.reroll-limit 기본 2 · GUI 남은/한도 동적 표시 2/2 → 1/2 → 0/2) ·
 * config-version 21(0.14.1 → config-v0.14.1.bak.yml).
 * 0.15.3 — Frontier 유랑 상인(frontier-trader.* — Frontier 월드 전용 · 서버 동시 1명 · 120~180분 랜덤 체크 · 반경 24~48m 안전 평지 ·
 * 출현 서버 전체 방송 · 15분 체류 후 연기 파티클+퇴장 방송 · WanderingTrader 이름표 ✦ 유랑 상인 · 무적 · PDC roymc:wandering_trader ·
 * 시드 1회 고정 품목 5칸 + 8% 희귀 보스 재료 슬롯 · RoyCore 출석 코인 · UUID별 구매 한도 · 대기 보관함 폴백 · /royrpg trader spawn|despawn|info ·
 * OP 테스트 패널 48번 버튼 · 에고 무기 선택 교환권 제외) + 모닥불 휴식 회복 절반 속도(heal-interval-ticks 40 → 80틱 = 4초마다 +1.0 HP) ·
 * config-version 27(0.15.2 → config-v0.15.2.bak.yml).
 * 0.15.2 — 비전투 모닥불 휴식 회복(campfire-rest.* — 전투 태세(스킬 모드) OFF · 최근 10초 공격/피격 없음 · 반경 5블록(수직 ±2) 안 불 켜진 모닥불 · 40틱마다 +1.0 HP · 영혼 모닥불 배율 · HEART 파티클 + 액션바) · config-version 26(0.15.1 → config-v0.15.1.bak.yml).
 * 0.15.1 — 정예(ELITE) 발광 기본 OFF(special.elite.visual.glowing: true → false — 지하 정예가 벽을 뚫고 금색 발광하지 않게 · elite_crest 투구는 유지 · 켜면 기존 GOLD 발광 동작) · config-version 25(0.15.0 → config-v0.15.0.bak.yml).
 * 0.15.0 — 전설 방어구 4세트(염화·거신·뇌신·설원 x 4부위 = 16종 · 다이아 방어구 인챈트 100% 승계 제작 · 에고 파편 4 + 보스 재료 1 ·
 * 2/3/4 세트 효과 · 4세트 풀셋 전용 오라 파티클 · 🛡️ 전설 방어구 공방 GUI(/royrpg armor · 대장장이 NPC 버튼) · OP 테스트 패널 방어구 서브페이지 ·
 * EgoRewardApi.createLegendaryArmor 로 RoyMob 0.3.1 진 보스 확률 드랍 연결 · config-version 24(0.14.4 → config-v0.14.4.bak.yml)).
 * 0.14.3 — XP 보스바 ↔ RoyMob 보스바 충돌 해소(보스바 표시 중 숨김 · 사라지면 자동 복귀) · 정예(ELITE) 외형(elite_crest 투구 + GOLD 발광 팀 royrpg_elite_gold · 스탯 변동 0 · 드랍 0% · 팀 정리 100%) ·
 * 정예 처치 시 마을 귀환 주문서 확률 드랍(special.elite.return-scroll-chance 0.15) · config-version 22(0.14.2 → config-v0.14.2.bak.yml).
 */
public final class RoyRPGPlugin extends JavaPlugin {
    /**
    /**
     * 0.15.4 config-version 28 (0.15.3의 config-version 27은 config-v0.15.3.bak.yml로 백업 후 교체 — 새 키 없음: 모닥불 회복 배율 CozyApi 연동 · 탑 입장 시 외출 보너스 해제 · DB 변경 없음).
     * 0.15.3 config-version 27 (0.15.2의 config-version 26은 config-v0.15.2.bak.yml로 백업 후 교체 — frontier-trader.* 신규 키 · trader-* 메시지 · campfire-rest.heal-interval-ticks 40 → 80 · DB 변경 없음).
     * 0.15.2 config-version 26 (0.15.1의 config-version 25는 config-v0.15.1.bak.yml로 백업 후 교체 — campfire-rest.* 신규 키 · messages.campfire-rest-actionbar · DB 변경 없음).
     * 0.15.1 config-version 25 (0.15.0의 config-version 24는 config-v0.15.0.bak.yml로 백업 후 교체 — special.elite.visual.glowing 기본값 true → false · DB 변경 없음).
     * 0.15.0 config-version 24 (0.14.4의 config-version 23은 config-v0.14.4.bak.yml로 백업 후 교체 — armor.* 신규 키 · armor-* 메시지 · DB 변경 없음).
     * 0.14.4 config-version 23 (0.14.3의 config-version 22는 config-v0.14.3.bak.yml로 백업 후 교체 — wave.leash.* · wave.party-hp-multiplier / party-atk-multiplier · wave.drops.elite-horn-chance 0.05 · boss-horn-chance 0.30 · wave-started 메시지 배율 표시 · DB 변경 없음).
     * 0.14.3 config-version 22 (0.14.2의 config-version 21은 config-v0.14.2.bak.yml로 백업 후 교체 — xp-bossbar.hide-during-boss · special.elite.visual.* · special.elite.return-scroll-chance · DB 변경 없음).
     * 0.14.2 config-version 21 (0.14.1의 config-version 20은 config-v0.14.1.bak.yml로 백업 후 교체 — quests.daily.reroll-limit 기본 2 · quest-reroll-success/used 메시지 갱신 · DB 변경 없음).
     * 0.14.1 config-version 20 (0.14.0의 config-version 19는 config-v0.14.0.bak.yml로 백업 후 교체 — ego.enhance.material-mode · ego.weapons.<id>.boss-material-id · 새 메시지 ego-enhance-need-material/ego-enhance-wrong-material/ego-enhance-wrong-stone-tier).
     * 0.14.0 config-version 19 (0.13.0의 config-version 18은 config-v0.13.0.bak.yml로 백업 후 교체 — tower.boss.* · ego.items.select_ticket · 새 메시지 tower-boss-* / ego-select-ticket-* / ego-claim-* / test-boss-*).
     * 0.12.2 config-version 17 (0.12.1의 config-version 16은 config-v0.12.1.bak.yml로 백업 후 교체 — 에고 5종 밸런스 수치 · frost-burst 레이캐스트 설정(range/hit-radius/slow-*) · ego.block.enabled · 새 메시지 ego-block-* / ego-npc-name-* · DB royrpg_ego_settings).
     * 0.12.1 config-version 16 (0.12.0의 config-version 15는 config-v0.12.0.bak.yml로 백업 후 교체 — quests.daily.reroll-enabled/reroll-limit/reroll-op-bypass-limit 추가 · 새 메시지 quest-reroll-* · DB royrpg_daily_quest_meta).
     * 0.12.0 config-version 15 (0.11.0의 config-version 14는 config-v0.11.0.bak.yml로 백업 후 교체 — ego.weapons.god_eater 추가 · 새 스킬 메시지 ego-skill-corrosive-slash/devour · ego-devour-* · ego-god-eater-gauge · 대장장이 GUI 5종 표현).
     * 0.11.0 config-version 14 (0.10.3의 config-version 13은 config-v0.10.3.bak.yml로 백업 후 교체 — ego.weapons.{thunder_axe,frost_bow,jincheon} 추가 · ego.weapons.flame_sword.attack.shock-* 정리 · 새 스킬 메시지).
     * 0.10.3 config-version 13 (0.10.2의 config-version 12는 config-v0.10.2.bak.yml로 백업 후 교체 — ego 검 기본 이름 변경 [에고] 적염도 · ego.npc.require-sneak · messages.ego-npc-sneak-hint).
     * 0.10.1 config-version 12 (0.10.0의 config-version 11은 config-v0.10.0.bak.yml로 백업 후 교체 — messages.ego-ticket-* · ego-op-* 추가).
     * 0.10.0 config-version 11 (0.9.x의 config-version 10은 config-v0.9.0.bak.yml로 백업 후 교체 — ego.* 추가·tower.rewards.ego-fragment·first-clear.extra-items).
     * 0.9.0 config-version 10 (0.8.0의 config-version 9는 config-v0.8.0.bak.yml로 백업 후 교체 — tower.* 추가).
     * 0.8.0 config-version 9 (0.7.1/0.7.0의 config-version 8은 config-v0.7.1.bak.yml로 백업 후 교체).
     * 0.6.0(config-version 7)은 config-v0.6.0.bak.yml, 0.5.1/0.5.0(config-version 6)은 config-v0.5.1.bak.yml,
     * 0.4.0(config-version 5)은 config-v0.4.0.bak.yml, 0.3.0(config-version 4)은 config-v0.3.0.bak.yml,
     * 0.2.1(config-version 3)은 config-v0.2.1.bak.yml, 0.2.0(config-version 2)은 config-v0.2.0.bak.yml,
     * 0.1.0(config-version 1)은 config-v0.1.0.bak.yml로 자동 백업 후 새 기본값으로 교체합니다.
     */
    public static final int CURRENT_CONFIG_VERSION = 28;

    private static volatile RoyRPGPlugin instance;

    private final Map<String, NamespacedKey> keyCache = new ConcurrentHashMap<>();
    private RpgConfig rpgConfig;
    private RoyRpgDatabase database;
    private PlacedBlockCache placedBlockCache;
    private WeaponProficiencyService weaponProficiency;
    private JobService jobService;
    private CombatState combatState;
    private RootService rootService;
    private MarkService marks;
    private ProjectileTagger projectileTagger;
    private EnchantBookService enchantBooks;
    private SkillCooldownService skillCooldowns;
    private SkillService skills;
    private SkillChainService skillChain;
    private SkillSelectionService skillSelection;
    private SkillHudService skillHud;
    private ArmorEnchantTask armorEnchantTask;
    private ArmorEnchantListener armorEnchantListener;
    private AlertService alertService;
    private com.roy.royrpg.job.LumberjackAbility lumberjackAbility;
    private FarmerAbility farmerAbility;
    private JobPassiveTask jobPassiveTask;
    private SkillInputDispatcher inputDispatcher;
    private XpBossBarService xpBossBar;
    private SidebarHudService sidebarHud;
    private PlayerToggleService toggles;
    private RoyMenu royMenu;
    private QuestService questService;
    private QuestBoardGui questBoardGui;
    private PartyService partyService;
    private PartyMenu partyMenu;
    private PartyListener partyListener;
    private MobScalingService mobScalingService;
    private SpecialMobFactory specialMobFactory;
    private SpecialMobListener specialMobListener;
    // (0.14.3: specialMobListener() getter 노출 — 자동 검증용)
    private BountyService bountyService;
    private WaveService waveService;
    private TowerService towerService;
    private TowerBoardGui towerBoardGui;
    private TowerRestGui towerRestGui;
    private EgoService egoService;
    private EgoSkillService egoSkills;
    private EgoNpcService egoNpcService;
    private EgoNpcGui egoNpcGui;
    private EgoCodexGui egoCodexGui;
    private EgoTestPanelGui egoTestPanelGui;
    /** 0.14.0: 에고 무기 선택 교환권 GUI. */
    private EgoSelectGui egoSelectGui;
    private EgoAnvilGui egoAnvilGui;
    private com.roy.royrpg.ego.EgoAuraService egoAuraService;
    /** 0.15.0: 전설 방어구 4세트 서비스·공방 GUI. */
    private LegendaryArmorService legendaryArmorService;
    private LegendaryArmorGui legendaryArmorGui;
    /** 0.15.2: 비전투 모닥불 휴식 회복 서비스. */
    private CampfireRestService campfireRest;
    /** 0.15.3: Frontier 유랑 상인 서비스·GUI. */
    private FrontierTraderService frontierTraderService;
    private TraderGui traderGui;
    private com.roy.royrpg.ego.EgoFrostBowService egoFrostBowService;
    private com.roy.royrpg.ego.EgoJincheonService egoJincheonService;
    private BukkitTask cacheCleanupTask;
    private BukkitTask questFlushTask;

    public static RoyRPGPlugin getInstance() {
        RoyRPGPlugin current = instance;
        if (current == null) {
            throw new IllegalStateException("RoyRPGPlugin is not enabled");
        }
        return current;
    }

    public static RoyRPGPlugin instanceOrNull() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        migrateConfigIfNeeded();
        saveDefaultConfig();
        rpgConfig = new RpgConfig(this);

        if (RoyCorePlugin.instanceOrNull() == null) {
            getLogger().severe("RoyCore가 활성화되어 있지 않아 RoyRPG를 비활성화합니다. (plugin.yml depend: [RoyCore])");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new RoyRpgDatabase(this);
        try {
            database.initializeSchema();
        } catch (SQLException ex) {
            getLogger().log(Level.SEVERE, "royrpg_ 테이블 초기화 실패. RoyRPG를 비활성화합니다.", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        placedBlockCache = new PlacedBlockCache(this);
        weaponProficiency = new WeaponProficiencyService(this);
        jobService = new JobService(this);
        combatState = new CombatState();
        rootService = new RootService(this);
        marks = new MarkService(this);
        projectileTagger = new ProjectileTagger(this);
        enchantBooks = new EnchantBookService(this);
        skillCooldowns = new SkillCooldownService(this);
        skills = new SkillService(this);
        skillChain = new SkillChainService(this);
        skillSelection = new SkillSelectionService(this);
        skillHud = new SkillHudService(this);
        armorEnchantTask = new ArmorEnchantTask(this);
        armorEnchantListener = new ArmorEnchantListener(this);
        alertService = new AlertService(this);
        lumberjackAbility = new com.roy.royrpg.job.LumberjackAbility(this);
        farmerAbility = new FarmerAbility(this);
        jobPassiveTask = new JobPassiveTask(this);
        inputDispatcher = new SkillInputDispatcher(this);
        xpBossBar = new XpBossBarService(this);
        sidebarHud = new SidebarHudService(this);
        toggles = new PlayerToggleService(this);
        royMenu = new RoyMenu(this);
        questService = new QuestService(this);
        questBoardGui = new QuestBoardGui(this, questService);
        // 0.6.0: 파티 서비스(DB 복원) + Frontier 전용 동적 난이도
        partyService = new PartyService(this);
        partyService.load();
        mobScalingService = new MobScalingService(this);
        partyMenu = new PartyMenu(this);
        partyListener = new PartyListener(this);
        // 0.7.0: 정예 몬스터 생성기(ELITE/BOSS · 역할 5종 · 속성 4종) + 현상수배(ELITE_HUNT · 🧭 토벌 나침반)
        specialMobFactory = new SpecialMobFactory(this);
        specialMobListener = new SpecialMobListener(this, specialMobFactory);
        bountyService = new BountyService(this, specialMobFactory);
        bountyService.load();
        // 0.8.0: Frontier Wave 이벤트 서비스 (C-1) — 뿔피리 소환·5웨이브·보스·커스텀 이벤트 4종
        waveService = new WaveService(this);
        // 0.9.0: 무한의 탑 서비스 (C-2 v1.0) — 5층 1세트 반복·쉼터 체크포인트·부활 티켓·커스텀 이벤트 4종
        towerService = new TowerService(this);
        // 0.15.5: RoyCore 1.8.2 자체 묘비 연동 훅(탑 참가자는 묘비 제외 · 귀환 주문서 텔레포트 차단 · RoyCore 구버전이면 조용히 건너뜀)
        if (com.roy.royrpg.compat.GraveHook.register(towerService::isParticipant)) {
            getLogger().info("RoyRPG GraveHook 등록 — 탑 참가자 묘비 제외·귀환 주문서 차단");
        }
        towerBoardGui = new TowerBoardGui(this, towerService);
        towerRestGui = new TowerRestGui(this, towerService);
        // 0.10.0: 화염 에고 무기 — 화염 에고 검 · 강화 · 귀속 · 사망 미유실 · 대장장이 NPC + 강화 모루
        egoService = new EgoService(this);
        egoSkills = new EgoSkillService(this, egoService);
        egoNpcGui = new EgoNpcGui(this, egoService);
        egoAnvilGui = new EgoAnvilGui(this, egoService);
        // 0.13.0: 에고 무기 도감 GUI + OP 전용 원클릭 테스트 패널
        egoCodexGui = new EgoCodexGui(this, egoService);
        egoTestPanelGui = new EgoTestPanelGui(this, egoService);
        egoSelectGui = new EgoSelectGui(this, egoService);
        egoNpcService = new EgoNpcService(this, egoService, egoNpcGui, egoAnvilGui);
        egoNpcService.load();
        // 0.10.3: 강화 단계별 에고 검 오라(가벼운 파티클 스케줄러)
        egoAuraService = new com.roy.royrpg.ego.EgoAuraService(this, egoService);
        // 0.11.0: 빙월궁 화살 불필요 자체 무한 + 얼음 화살 착탄 · 진천 보조손 봉인
        egoFrostBowService = new com.roy.royrpg.ego.EgoFrostBowService(this, egoService, egoSkills);
        egoJincheonService = new com.roy.royrpg.ego.EgoJincheonService(this, egoService);
        // 0.14.4: RoyMob 0.3.0 진(眞) 보스 확정 보상(0강 에고 무기) · 일반 보스 각성석 확률 드랍용 EgoRewardApi 등록
        //          RoyMob 은 소프트 의존이라 RoyRPG 다음에 활성화될 수 있음 → 다음 틱부터 준비될 때까지 재시도
        //          (RoyMob 미설치 시 Registrar/EgoRewardApi 클래스 자체를 로드하지 않아 안전)
        // 0.15.0: 전설 방어구 4세트 — 세트 효과·오라·제작 공방
        legendaryArmorService = new LegendaryArmorService(this);
        legendaryArmorGui = new LegendaryArmorGui(this, legendaryArmorService);
        // 0.15.2: 비전투 모닥불 휴식 회복 — 불 켜진 모닥불 근처에서 서서히 체력 회복
        campfireRest = new CampfireRestService(this);
        // 0.15.3: Frontier 유랑 상인 — Frontier 월드 전용 떠돌이 상인 + 커스텀 상점 GUI
        frontierTraderService = new FrontierTraderService(this);
        traderGui = new TraderGui(this, frontierTraderService);
        registerEgoRewardWhenReady();

        getServer().getPluginManager().registerEvents(new PlacedBlockListener(this), this);
        getServer().getPluginManager().registerEvents(rootService, this);
        getServer().getPluginManager().registerEvents(inputDispatcher, this);
        getServer().getPluginManager().registerEvents(new EnchantCombatListener(this), this);
        getServer().getPluginManager().registerEvents(new AnvilListener(this), this);
        getServer().getPluginManager().registerEvents(armorEnchantListener, this);
        getServer().getPluginManager().registerEvents(alertService, this);
        getServer().getPluginManager().registerEvents(lumberjackAbility, this);
        getServer().getPluginManager().registerEvents(new MinerAbility(this), this);
        getServer().getPluginManager().registerEvents(new ExcavatorAbility(this), this);
        getServer().getPluginManager().registerEvents(new FisherAbility(this), this);
        getServer().getPluginManager().registerEvents(farmerAbility, this);
        getServer().getPluginManager().registerEvents(royMenu, this);
        getServer().getPluginManager().registerEvents(questBoardGui, this);
        getServer().getPluginManager().registerEvents(partyListener, this);
        getServer().getPluginManager().registerEvents(partyMenu, this);
        getServer().getPluginManager().registerEvents(mobScalingService, this);
        getServer().getPluginManager().registerEvents(specialMobListener, this);
        getServer().getPluginManager().registerEvents(bountyService, this);
        getServer().getPluginManager().registerEvents(new WaveListener(this), this);
        getServer().getPluginManager().registerEvents(towerBoardGui, this);
        getServer().getPluginManager().registerEvents(towerRestGui, this);
        getServer().getPluginManager().registerEvents(new TowerListener(this, towerService, towerRestGui), this);
        // 0.10.0: 에고 무기 리스너 4종 (전투·사망·보관 보호 / 스킬 취소 / NPC·모루 / GUI)
        getServer().getPluginManager().registerEvents(new EgoListener(this, egoService, egoSkills), this);
        getServer().getPluginManager().registerEvents(egoFrostBowService, this);
        getServer().getPluginManager().registerEvents(egoJincheonService, this);
        getServer().getPluginManager().registerEvents(egoNpcService, this);
        getServer().getPluginManager().registerEvents(egoNpcGui, this);
        getServer().getPluginManager().registerEvents(egoAnvilGui, this);
        getServer().getPluginManager().registerEvents(egoCodexGui, this);
        getServer().getPluginManager().registerEvents(egoTestPanelGui, this);
        getServer().getPluginManager().registerEvents(egoSelectGui, this);
        getServer().getPluginManager().registerEvents(new LegendaryArmorListener(this, legendaryArmorService), this);
        getServer().getPluginManager().registerEvents(legendaryArmorGui, this);
        getServer().getPluginManager().registerEvents(campfireRest, this);
        getServer().getPluginManager().registerEvents(frontierTraderService, this);
        getServer().getPluginManager().registerEvents(traderGui, this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(), this);

        registerCommand("royrpg", new RoyRpgCommand(this));
        registerCommand("job", new JobCommand(this));
        registerCommand("roy", royMenu);
        registerCommand("party", new PartyCommand(this));

        skillHud.start();
        sidebarHud.start();
        // 0.14.3: RoyMob 보스바가 보이는 동안 XP 보스바 숨김 · 사라지면 자동 복귀 감시 태스크
        xpBossBar.start();
        marks.start();
        armorEnchantTask.start();
        alertService.start();
        jobPassiveTask.start();
        // 0.7.0: 정예 오라 파티클(경량) + 토벌 나침반 액션바/근접 발광 타이머
        specialMobFactory.start();
        bountyService.start();
        waveService.start();
        towerService.start();
        egoService.start();
        egoNpcService.start();
        egoAuraService.start();
        egoFrostBowService.start();
        legendaryArmorService.start();
        campfireRest.start();
        frontierTraderService.start();
        long cleanupTicks = Math.max(200L, rpgConfig.placedCacheCleanupMillis() / 50L);
        cacheCleanupTask = getServer().getScheduler().runTaskTimer(this, () -> placedBlockCache.cleanup(),
                cleanupTicks, cleanupTicks);

        registerShopIntegration();
        // 무기 숙련도 SQLite 쓰기는 30초마다 묶어서 저장합니다(타격마다 쓰지 않음).
        getServer().getScheduler().runTaskTimer(this, () -> weaponProficiency.flushAll(), 600L, 600L);
        // 0.5.0: 일일 퀘스트 진행도(dirty)도 30초마다 묶어서 저장합니다(완료·수령·퇴장 시에는 즉시 저장).
        questFlushTask = getServer().getScheduler().runTaskTimer(this, () -> questService.flushAll(), 600L, 600L);

        for (Player player : getServer().getOnlinePlayers()) {
            weaponProficiency.load(player);
            jobService.load(player);
            toggles.load(player);
            skillChain.loadFromSaved(player);
            questService.load(player);
        }

        getLogger().info("RoyRPG 활성화 완료 — " + getPluginMeta().getVersion() + " (일일 퀘스트 SHA-256 시드·하루 " + rpgConfig.questRerollLimit() + "회 리롤·스킬 8·에고 무기 5종·에고 스킬 10·인챈트 20종·보조직업 5종·파티·Frontier 동적 난이도·정예 몬스터·현상수배 토벌 나침반·Frontier Wave·무한의 탑·농사 퀘스트·탑 리스폰 복귀·에고 무기/NPC/강화 모루·대장장이 탑 입장권+OP 무료 테스트·OP 숙련도 레벨 무시·NPC 500ms 디바운스+진단로그·NPC Shift+우클릭·에고 도감+OP 테스트 패널, 입력="
                + rpgConfig.skillInputMode().id() + ", 사이드바=" + rpgConfig.sidebarEnabled()
                + ", XP보스바=" + rpgConfig.xpBossBarEnabled() + ", 일일퀘스트=" + rpgConfig.questsEnabled()
                + ", 파티최대=" + rpgConfig.partyMaxSize() + ", 파티저장=" + rpgConfig.partyPersist()
                + ", 동적난이도=" + rpgConfig.scalingEnabled()
                + ", 정예몹=" + rpgConfig.specialEnabled() + "/야생승격" + rpgConfig.specialWildEnabled()
                + ", 현상수배=" + rpgConfig.bountyEnabled()
                + ", 웨이브=" + rpgConfig.waveEnabled() + "/" + rpgConfig.waveTotalWaves() + "웨이브/생존상한" + rpgConfig.waveMaxAliveMobs()
                + ", 무한의탑=" + rpgConfig.towerEnabled() + "/월드:" + rpgConfig.towerWorldName() + "/일일" + rpgConfig.towerDailyEntries() + "회/동시" + rpgConfig.towerMaxParties()
                + ", 무기XP=" + (rpgConfig.weaponFrontierOnlyXp() ? "Frontier전용" : "전월드")
                + ", 에고무기=" + com.roy.royrpg.ego.EgoWeapon.values().length + "종/적염도 사거리+" + rpgConfig.egoReachBonus("flame_sword")
                + "/갓이터 사거리+" + rpgConfig.egoReachBonus("god_eater")
                + "/필요검Lv" + rpgConfig.egoRequiredLevel("flame_sword") + "/최대" + rpgConfig.egoMaxLevel("flame_sword") + "강"
                + ", NPC=" + (egoNpcService.hasNpc() ? "등록" : "미등록") + ", 대장장이블록=" + (egoNpcService.hasBlock() ? "등록" : "미등록")
                + ", 강화모루=" + (egoNpcService.hasAnvil() ? "등록" : "미등록") + ")"
                + ", RoyMob연동=" + (com.roy.royrpg.mob.RoyMobHook.available() ? ("ON(v" + com.roy.royrpg.mob.RoyMobHook.version() + ")") : "OFF")
                + ", 교환권=" + (egoSelectGui != null ? "등록" : "미등록")
                + ", 전설방어구=" + (legendaryArmorService != null && legendaryArmorService.enabled()
                        ? "ON(4세트x4부위·2/3/4셋·오라=" + (rpgConfig.armorAuraEnabled() ? "ON" : "OFF") + ")" : "OFF")
                + ", 모닥불휴식=" + (rpgConfig.campfireRestEnabled()
                        ? "ON(" + rpgConfig.campfireRestHealIntervalTicks() + "틱/+" + rpgConfig.campfireRestHealAmount()
                                + "HP/반경" + rpgConfig.campfireRestRadius() + ")" : "OFF")
                + ", 유랑상인=" + (rpgConfig.frontierTraderEnabled()
                        ? "ON(" + rpgConfig.frontierTraderSpawnIntervalMinMinutes() + "~"
                                + rpgConfig.frontierTraderSpawnIntervalMaxMinutes() + "분/" + rpgConfig.frontierTraderStaySeconds()
                                + "초/슬롯" + rpgConfig.frontierTraderSlots() + "/희귀" + rpgConfig.frontierTraderRareSlotChance() + ")" : "OFF")
                + ", config-version=" + getConfig().getInt("config-version", 0)
                + ", DB=" + (RoyCorePlugin.getInstance().getDatabaseManager().isUsingMemoryFallback() ? "메모리 임시 모드" : "royrpg_ 테이블 준비됨"));
    }

    @Override
    public void onDisable() {
        try {
            if (skillCooldowns != null) {
                skillCooldowns.stop();
            }
            if (skillHud != null) {
                skillHud.stop();
            }
            if (skillChain != null) {
                skillChain.clearAll();
            }
            if (marks != null) {
                marks.clearAll();
            }
            if (armorEnchantTask != null) {
                armorEnchantTask.stop();
            }
            if (armorEnchantListener != null) {
                armorEnchantListener.clearAll();
            }
            if (alertService != null) {
                alertService.stop();
            }
            if (lumberjackAbility != null) {
                lumberjackAbility.stop();
            }
            if (jobPassiveTask != null) {
                jobPassiveTask.stop();
            }
            if (farmerAbility != null) {
                farmerAbility.stop();
            }
            if (sidebarHud != null) {
                sidebarHud.stop();
            }
            if (xpBossBar != null) {
                xpBossBar.stop();
            }
            if (cacheCleanupTask != null) {
                cacheCleanupTask.cancel();
                cacheCleanupTask = null;
            }
            if (questFlushTask != null) {
                questFlushTask.cancel();
                questFlushTask = null;
            }
            if (questService != null) {
                questService.flushAll();
            }
            if (rootService != null) {
                rootService.releaseAll();
            }
            if (jobService != null) {
                jobService.saveAll();
            }
            if (weaponProficiency != null) {
                weaponProficiency.flushAll();
            }
            if (placedBlockCache != null) {
                placedBlockCache.clear();
            }
            if (partyService != null) {
                partyService.onDisable();
            }
            if (specialMobFactory != null) {
                specialMobFactory.stop();
            }
            if (bountyService != null) {
                bountyService.stop();
            }
            if (waveService != null) {
                // 서버 종료: 잔여 Wave 몹 100% 제거 + 보스바 정리 + RoyWaveEndEvent(CANCELLED) 발행
                waveService.shutdown();
            }
            if (towerService != null) {
                // 서버 종료: 참가자 SURVIVAL 복구 + 로비 귀환 + 잔여 탑 몹 제거 + RoyTowerEndEvent(SHUTDOWN) 발행
                towerService.shutdown();
            }
            if (egoSkills != null) {
                egoSkills.cancelAll();
            }
            if (egoService != null) {
                egoService.shutdown();
            }
            if (egoAuraService != null) {
                egoAuraService.stop();
            }
            if (egoFrostBowService != null) {
                egoFrostBowService.stop();
            }
            if (egoNpcService != null) {
                egoNpcService.stop();
            }
            if (legendaryArmorService != null) {
                legendaryArmorService.stop();
            }
            if (campfireRest != null) {
                campfireRest.stop();
                campfireRest.clearAll();
            }
            if (frontierTraderService != null) {
                // 서버 종료·플러그인 disable: 남은 유랑 상인 엔티티를 방송 없이 깨끗이 제거
                frontierTraderService.shutdown();
            }
            if (enchantBooks != null) {
                AttendanceShop shop = RoyCorePlugin.instanceOrNull() == null ? null
                        : RoyCorePlugin.instanceOrNull().getAttendanceShop();
                if (shop != null) {
                    shop.registerHandler("royrpg:skill_book", null);
                    shop.registerGuard("royrpg:skill_book", null);
                    shop.registerHandler("royrpg:wave_horn", null);
                    shop.registerGuard("royrpg:wave_horn", null);
                    shop.registerHandler("royrpg:tower_ticket", null);
                    shop.registerGuard("royrpg:tower_ticket", null);
                    shop.registerHandler("royrpg:tower_revive_ticket", null);
                    shop.registerGuard("royrpg:tower_revive_ticket", null);
                }
            }
        } finally {
            try {
                getServer().getServicesManager().unregisterAll(this);
            } catch (RuntimeException ignored) {
                // 무시
            }
            instance = null;
        }
    }

    /**
     * 0.14.4: RoyMob 0.3.0 이 서비스하는 {@code RoyMobApi} 가 준비되는 즉시 {@code EgoRewardApi} 구현을 등록합니다.
     * softdepend 특성상 RoyRPG 가 RoyMob 보다 먼저 활성화될 수 있어 1틱 뒤부터 10틱 간격으로 최대 40회(약 20초) 재시도합니다.
     */
    private void registerEgoRewardWhenReady() {
        final int[] tries = {0};
        getServer().getScheduler().runTaskTimer(this, task -> {
            tries[0]++;
            boolean done = com.roy.royrpg.mob.RoyMobHook.registerEgoRewardService(this);
            boolean absent = getServer().getPluginManager().getPlugin("RoyMob") == null;
            if (done || absent || tries[0] >= 40) {
                task.cancel();
                if (done) {
                    getLogger().info("RoyMob EgoRewardApi 서비스 등록 완료 (진(眞) 보스 확정 보상 · 일반 보스 각성석)");
                }
            }
        }, 1L, 10L);
    }

    private void registerCommand(String name, org.bukkit.command.TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("plugin.yml에 명령어 '" + name + "'이 등록되어 있지 않습니다.");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void registerShopIntegration() {
        RoyCorePlugin core = RoyCorePlugin.getInstance();
        AttendanceShop shop = core.getAttendanceShop();
        if (shop == null) {
            return;
        }
        shop.registerHandler("royrpg:skill_book", (player, item) -> {
            SpecialEnchant enchant = pickShopEnchant();
            if (enchant == null) {
                return false;
            }
            int amount = Math.max(1, item.rewardAmount());
            // 0.2.0: ENCHANTED_BOOK은 최대 스택 1 → 수량만큼 단품 목록으로 지급합니다.
            List<ItemStack> books = enchantBooks.createBooks(enchant, amount);
            return core.getAttendanceService().grantItemsSafely(player, books, "shop:" + item.id());
        });
        shop.registerGuard("royrpg:skill_book", (player, item) -> true);
        // 0.8.0: 출석 상점 50코인 Wave 소환 아이템(도전장의 뿔피리) — RoyCore 1.4.2 shop.wave_horn.action
        shop.registerHandler("royrpg:wave_horn", (player, item) -> {
            int amount = Math.max(1, item.rewardAmount());
            return core.getAttendanceService().grantItemsSafely(player, WaveItemFactory.createStacks(amount),
                    "shop:" + item.id());
        });
        shop.registerGuard("royrpg:wave_horn", (player, item) -> true);
        // 0.9.0: 출석 상점 30코인 무한의 탑 입장권 / 20코인 부활 티켓 — RoyCore 1.5.0 shop.tower_ticket · tower_revive_ticket.action
        shop.registerHandler("royrpg:tower_ticket", (player, item) -> {
            int amount = Math.max(1, item.rewardAmount());
            return core.getAttendanceService().grantItemsSafely(player, TowerItemFactory.createTicketStacks(amount),
                    "shop:" + item.id());
        });
        shop.registerGuard("royrpg:tower_ticket", (player, item) -> true);
        shop.registerHandler("royrpg:tower_revive_ticket", (player, item) -> {
            int amount = Math.max(1, item.rewardAmount());
            return core.getAttendanceService().grantItemsSafely(player, TowerItemFactory.createReviveStacks(amount),
                    "shop:" + item.id());
        });
        shop.registerGuard("royrpg:tower_revive_ticket", (player, item) -> true);
    }

    /** 0.4.0 출석 상점 특수 인챈트 북·탑 최초 돌파 보너스에서 함께 쓰는 무작위 특수 인챈트 1종. */
    public SpecialEnchant pickShopEnchant() {
        String configured = getConfig().getString("skill-book-shop.enchant", "random");
        if (configured != null && !configured.equalsIgnoreCase("random")) {
            SpecialEnchant fixed = SpecialEnchant.fromId(configured);
            if (fixed != null) {
                return fixed;
            }
        }
        List<SpecialEnchant> pool = new ArrayList<>();
        for (String name : getConfig().getStringList("skill-book-shop.pool")) {
            SpecialEnchant enchant = SpecialEnchant.fromId(name);
            if (enchant != null) {
                pool.add(enchant);
            }
        }
        if (pool.isEmpty()) {
            for (SpecialEnchant enchant : SpecialEnchant.values()) {
                pool.add(enchant);
            }
        }
        return pool.get((int) (Math.random() * pool.size()));
    }

    /** Reloads config.yml (services read config values dynamically) and restarts the timer-based tasks. */
    public void reloadRpg() {
        reloadConfig();
        if (skillHud != null) {
            skillHud.restartTask();
        }
        if (sidebarHud != null) {
            sidebarHud.restartTask();
        }
        // 0.3.0: 주기 태스크 간격 설정(보호막 task-interval-ticks, 경보 poll-ticks)을 다시 읽습니다.
        if (armorEnchantTask != null) {
            armorEnchantTask.start();
        }
        if (alertService != null) {
            alertService.start();
        }
        // 0.7.0: 정예 오라·현상수배 나침반 타이머 간격 설정 재적용
        if (specialMobFactory != null) {
            specialMobFactory.restartTask();
        }
        if (bountyService != null) {
            bountyService.restartTask();
        }
        if (waveService != null) {
            waveService.reload();
        }
        if (towerService != null) {
            towerService.reload();
        }
        if (egoAuraService != null) {
            egoAuraService.restart();
        }
        if (legendaryArmorService != null) {
            legendaryArmorService.restart();
        }
        if (campfireRest != null) {
            campfireRest.restart();
        }
        if (frontierTraderService != null) {
            frontierTraderService.restart();
        }
    }

    /**
     * 0.3.0 이하 구버전 config.yml을 백업하고 0.4.0 기본 config로 교체합니다.
     * (0.1.0 → config-v0.1.0.bak.yml, 0.2.0 → config-v0.2.0.bak.yml, 0.2.1 → config-v0.2.1.bak.yml,
     *  0.3.0 → config-v0.3.0.bak.yml)
     * (새 키 jobs.farmer.*, jobs.xp.crop, sidebar.*, xp-bossbar.*, levelup.* 적용)
     * DB 데이터는 건드리지 않습니다.
     */
    private void migrateConfigIfNeeded() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration existing = YamlConfiguration.loadConfiguration(file);
        int version = existing.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }
        String backupName = version <= 1 ? "config-v0.1.0.bak.yml"
                : version == 2 ? "config-v0.2.0.bak.yml"
                : version == 3 ? "config-v0.2.1.bak.yml"
                : version == 4 ? "config-v0.3.0.bak.yml"
                : version == 5 ? "config-v0.4.0.bak.yml"
                : version == 6 ? "config-v0.5.1.bak.yml"
                : version == 7 ? "config-v0.6.0.bak.yml"
                : version == 8 ? "config-v0.7.1.bak.yml"
                : version == 9 ? "config-v0.8.0.bak.yml"
                : version == 10 ? "config-v0.9.0.bak.yml"
                : version == 11 ? "config-v0.10.0.bak.yml"
                : version == 12 ? "config-v0.10.2.bak.yml"
                : version == 13 ? "config-v0.10.3.bak.yml"
                : version == 14 ? "config-v0.11.0.bak.yml"
                : version == 15 ? "config-v0.12.0.bak.yml"
                : version == 16 ? "config-v0.12.1.bak.yml"
                : version == 17 ? "config-v0.12.2.bak.yml"
                : version == 18 ? "config-v0.13.0.bak.yml"
                : version == 19 ? "config-v0.14.0.bak.yml"
                : version == 20 ? "config-v0.14.1.bak.yml"
                : version == 21 ? "config-v0.14.2.bak.yml"
                : version == 22 ? "config-v0.14.3.bak.yml"
                : version == 23 ? "config-v0.14.4.bak.yml"
                : version == 24 ? "config-v0.15.0.bak.yml"
                : version == 25 ? "config-v0.15.1.bak.yml"
                : version == 26 ? "config-v0.15.2.bak.yml"
                : version == 27 ? "config-v0.15.3.bak.yml"
                : "config-v" + version + ".bak.yml";
        File backup = new File(getDataFolder(), backupName);
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            saveResource("config.yml", true);
            getLogger().info("구버전(config-version=" + version + ") config.yml을 " + backup.getName()
                    + "(으)로 백업하고 RoyRPG " + getPluginMeta().getVersion() + " 기본 config.yml을 새로 만들었습니다. "
                    + "이전에 직접 바꾼 설정이 있다면 백업 파일에서 옮겨 주세요. (DB 데이터는 그대로 유지됩니다)");
        } catch (RuntimeException | IOException ex) {
            getLogger().log(Level.WARNING, "구버전 config.yml 백업/교체에 실패했습니다. 기존 설정 파일을 그대로 사용합니다.", ex);
        }
    }

    private final class ConnectionListener implements Listener {
        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            weaponProficiency.load(player);
            jobService.load(player);
            toggles.load(player);
            // 0.7.0: 스킬 모드(F 체인)는 최초 접속 OFF, 이후에는 마지막 저장값(skill_mode)을 따릅니다.
            skillChain.loadFromSaved(player);
            // 0.5.0: 05:00 KST 경계가 지난 첫 접근 때 오늘의 일일 퀘스트를 생성·로드합니다.
            questService.load(player);
            // 0.7.0: 활성 현상수배(royrpg_bounties)가 있으면 나침반을 다시 챙겨 줍니다.
            if (bountyService != null) {
                bountyService.onJoin(player);
            }
            // 0.10.0: 사망 보관 에고 무기 복구(폴백) · ego_uid 중복 검사
            if (egoService != null) {
                egoService.onJoin(player);
            }
            sidebarHud.refreshNow(player);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID id = player.getUniqueId();
            jobService.unload(player);
            weaponProficiency.unload(player);
            toggles.unload(id);
            if (questService != null) {
                questService.unload(player);
            }
            if (bountyService != null) {
                bountyService.onQuit(player);
            }
            if (egoService != null) {
                egoService.onQuit(player);
            }
            if (egoSkills != null) {
                egoSkills.cancelPlayer(id);
            }
            xpBossBar.clearPlayer(player);
            sidebarHud.clearPlayer(id);
            combatState.clearPlayer(id);
            skillCooldowns.clearPlayer(id);
            skillChain.clearPlayer(id);
            inputDispatcher.clearPlayer(id);
            skillSelection.clearPlayer(id);
            skillHud.clearPlayer(id);
            armorEnchantTask.cleanup(player);
            armorEnchantListener.clearPlayer(id);
            alertService.clearPlayer(id);
            marks.clear(id);
            rootService.release(player);
            if (campfireRest != null) {
                campfireRest.clearPlayer(id);
            }
        }
    }

    public NamespacedKey key(String name) {
        return keyCache.computeIfAbsent(name, n -> new NamespacedKey(this, n));
    }

    // --- service accessors ---
    public RpgConfig rpgConfig() {
        return rpgConfig;
    }

    public RoyRpgDatabase database() {
        return database;
    }

    public PlacedBlockCache placedBlockCache() {
        return placedBlockCache;
    }

    public WeaponProficiencyService weaponProficiency() {
        return weaponProficiency;
    }

    public JobService jobService() {
        return jobService;
    }

    public CombatState combatState() {
        return combatState;
    }

    public RootService rootService() {
        return rootService;
    }

    public MarkService marks() {
        return marks;
    }

    public ProjectileTagger projectileTagger() {
        return projectileTagger;
    }

    public EnchantBookService enchantBooks() {
        return enchantBooks;
    }

    public SkillCooldownService skillCooldowns() {
        return skillCooldowns;
    }

    public SkillService skills() {
        return skills;
    }

    /** 0.2.1 F 커맨드 체인 상태 서비스. */
    public SkillChainService skillChain() {
        return skillChain;
    }

    public SkillSelectionService skillSelection() {
        return skillSelection;
    }

    public SkillHudService skillHud() {
        return skillHud;
    }

    /** 0.3.0 경보(투구) 서비스. */
    public AlertService alertService() {
        return alertService;
    }

    /** 0.4.0 농부(5번째 보조직업) 서비스. */
    public FarmerAbility farmerAbility() {
        return farmerAbility;
    }

    /** 0.4.0 XP 획득 상단 보스바 서비스. */
    public XpBossBarService xpBossBar() {
        return xpBossBar;
    }

    /** 0.4.0 우측 3줄 미니 사이드바 서비스. */
    public SidebarHudService sidebarHud() {
        return sidebarHud;
    }

    /** 0.4.0 개인별 ON/OFF 토글 저장소(사이드바·XP 보스바). */
    public PlayerToggleService toggles() {
        return toggles;
    }

    /** 0.4.0 /roy 통합 GUI 허브. */
    public RoyMenu royMenu() {
        return royMenu;
    }

    /** 0.5.0 개인 일일 퀘스트 서비스. */
    public QuestService questService() {
        return questService;
    }

    /** 0.5.0 마을 게시판(등록된 독서대) 일일 퀘스트 GUI. */
    public QuestBoardGui questBoardGui() {
        return questBoardGui;
    }

    /** 0.6.0 파티 서비스. */
    public PartyService partyService() {
        return partyService;
    }

    /** 0.6.0 /roy → 🤝 파티 27칸 GUI. */
    public PartyMenu partyMenu() {
        return partyMenu;
    }

    /** 0.6.0 Frontier 전용 동적 몬스터 난이도 서비스. */
    public MobScalingService mobScalingService() {
        return mobScalingService;
    }

    /** 0.7.0 정예 몬스터 생성기(ELITE/BOSS · 역할 5종 · 속성 4종). */
    public SpecialMobFactory specialMobFactory() {
        return specialMobFactory;
    }

    /** 0.14.3 정예 몬스터 리스너(처치 보상·귀환 주문서 드랍·발광 정리). */
    public SpecialMobListener specialMobListener() {
        return specialMobListener;
    }

    /** 0.7.0 현상수배(ELITE_HUNT) · 🧭 토벌 나침반 서비스. */
    public BountyService bountyService() {
        return bountyService;
    }

    /** 0.8.0 Frontier Wave 이벤트 서비스. */
    public WaveService waveService() {
        return waveService;
    }

    /** 0.9.0 무한의 탑 서비스 (C-2 v1.0). */
    public TowerService towerService() {
        return towerService;
    }

    /** 0.9.0 로비 탑 게시판 입장 GUI. */
    public TowerBoardGui towerBoardGui() {
        return towerBoardGui;
    }

    /** 0.9.0 쉼터 독서대 GUI. */
    public TowerRestGui towerRestGui() {
        return towerRestGui;
    }

    /** 0.10.0 화염 에고 무기 핵심 서비스. */
    public EgoService egoService() {
        return egoService;
    }

    /** 0.10.0 에고 스킬(화염의 길 · 화염 휠윈드) 서비스. */
    public EgoSkillService egoSkills() {
        return egoSkills;
    }

    /** 0.10.0 Haven 대장장이 NPC + 강화 모루 서비스. */
    public EgoNpcService egoNpcService() {
        return egoNpcService;
    }

    /** 0.10.0 대장장이 NPC GUI. */
    public EgoNpcGui egoNpcGui() {
        return egoNpcGui;
    }

    /** 0.13.0: 에고 무기 도감 GUI (/royrpg ego codex · 대장장이 GUI 📖 버튼). */
    public EgoCodexGui egoCodexGui() {
        return egoCodexGui;
    }

    /** 0.13.0: OP 전용 원클릭 테스트 패널 GUI (/royrpg test). */
    public EgoTestPanelGui egoTestPanelGui() {
        return egoTestPanelGui;
    }

    public EgoSelectGui egoSelectGui() {
        return egoSelectGui;
    }

    /** 0.10.0 강화 모루 GUI. */
    public EgoAnvilGui egoAnvilGui() {
        return egoAnvilGui;
    }

    /** 0.10.3: 강화 단계별 에고 검 오라 서비스. */
    public com.roy.royrpg.ego.EgoFrostBowService egoFrostBowService() {
        return egoFrostBowService;
    }

    public com.roy.royrpg.ego.EgoJincheonService egoJincheonService() {
        return egoJincheonService;
    }

    public com.roy.royrpg.ego.EgoAuraService egoAuraService() {
        return egoAuraService;
    }

    /** 0.15.0: 전설 방어구 4세트 서비스. */
    public LegendaryArmorService legendaryArmorService() {
        return legendaryArmorService;
    }

    /** 0.15.0: 🛡️ 전설 방어구 공방 GUI. */
    public LegendaryArmorGui legendaryArmorGui() {
        return legendaryArmorGui;
    }

    /** 0.15.2: 비전투 모닥불 휴식 회복 서비스. */
    public CampfireRestService campfireRest() {
        return campfireRest;
    }

    /** 0.15.3: Frontier 유랑 상인 서비스. */
    public FrontierTraderService frontierTraderService() {
        return frontierTraderService;
    }

    /** 0.15.3: ✦ 유랑 상인 커스텀 상점 GUI. */
    public TraderGui traderGui() {
        return traderGui;
    }

    /**
     * 0.4.0 관리자 초기화: RoyRPG 쪽(무기 숙련도·보조직업·활성 직업·쿨타임·일일 코인 캡)을 처음 상태로 되돌립니다.
     * RoyCore의 출석·코인까지 함께 초기화하려면 {@link RoyCorePlugin#getAttendanceService()#resetAll(UUID)} 또는
     * {@code /royrpg reset <플레이어> full}을 사용하세요. 인벤토리 아이템은 건드리지 않습니다.
     */
    public boolean resetAll(UUID playerId) {
        if (playerId == null) {
            return false;
        }
        try {
            jobService.resetAll(playerId);
            // 0.5.0: 일일 퀘스트 기록도 삭제 — 다음 접근 때 새 2개가 바로 재생성됩니다.
            if (questService != null) {
                questService.resetPlayer(playerId);
            }
            // 0.7.0: 현상수배 행·토벌 나침반·대상 정리
            if (bountyService != null) {
                bountyService.resetPlayer(playerId);
            }
            // 0.9.0: 무한의 탑 기록(일일 도전·체크포인트·최고 층수·코인 캡·최초 돌파) 정리
            if (towerService != null) {
                towerService.resetPlayer(playerId);
            }
            Player online = getServer().getPlayer(playerId);
            if (online != null && online.isOnline()) {
                skillHud.refreshNow(online);
                sidebarHud.refreshNow(online);
            }
            return true;
        } catch (RuntimeException ex) {
            getLogger().log(Level.SEVERE, "RoyRPG 초기화 실패: " + playerId, ex);
            return false;
        }
    }

    public RoyCorePlugin core() {
        return RoyCorePlugin.getInstance();
    }

    /** Convenience for PDC writes that need a typed container. */
    public static void setString(ItemMeta meta, NamespacedKey key, String value) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(key, PersistentDataType.STRING, value);
    }
}
