package com.roy.roycore.config;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

/** Owns config.yml loading, defaults, migrations and prefixed MiniMessage messages. */
public final class ConfigManager {
    /**
     * 1.8.2에서 17로 올림 (자체 묘비 시스템 graves.* · roycore_graves / roycore_grave_audit 테이블 ·
     * grave-* 메시지 · 출석 상점 grave_return_scroll(20코인 · 슬롯 17) · config-version 16 → 17 ·
     * 구버전 1.8.1 config는 config-v1.8.1.bak.yml로 백업).
     * 1.8.1에서 16으로 올림 (낚시 대어(cm) 기록 & 깜짝 낚임 fishing.* · 업적 칭호 titles.* ·
     * roycore_fish_records / roycore_fish_server_records / roycore_player_titles / roycore_active_title 테이블 ·
     * fish-* · title-* 메시지, config-version 15 → 16 · 구버전 1.8.0 config는 config-v1.8.0.bak.yml로 백업).
     * 1.8.0에서 15로 올림 (아늑함(Cozy) 등급 cozy.* · roycore_cozy_status 테이블 · 외출 보너스 4종 · 모닥불 회복 배율 ·
     * cozy-* 메시지, config-version 14 → 15 · 구버전 1.7.6 config는 config-v1.7.6.bak.yml로 백업).
     * 1.7.6에서 14로 올림 (출석 상점 9×5 = 45칸 레이아웃 개편 · 무료 귀환주문서 17→29번 이동 ·
     * '오늘의 식량 (일일 무료)' attendance.shop.items.free_random_food(slot 33 · action free_random_food) ·
     * shop.free-random-food.* · attendance-shop-free-food-bought 메시지, config-version 13 → 14).
     * 1.7.5에서 13으로 올림 (출석 상점 '귀환주문서 (일일 무료)' shop.free-return-scroll.* · attendance.shop.items.free_scroll ·
     * roycore_daily_free_claims 테이블 · attendance-shop-free-* 메시지, config-version 12 → 13).
     * 1.7.3도 12 유지 (새 메시지 키 zone-boundary-shown · zone-boundary-cooldown 은 코드 DEFAULT_MESSAGES 기본값으로 동작 —
     * zones.boundary.* 새 설정도 코드 기본값으로 동작).
     * 1.7.2는 12 유지 (새 메시지 키 shop-block-* · quest-* · vault-move-* 는 코드 DEFAULT_MESSAGES 기본값으로 동작 —
     * 기존 config-version 12 파일을 새로 쓰지 않아도 기능이 그대로 동작합니다).
     * 1.7.0에서 12로 올림 (개인 구역 보호 zones.* · roycore_zones/roycore_zone_* 테이블 · zone-* 메시지, config-version 11 → 12).
     * 1.6.0·1.5.2는 11 유지 (새 키를 코드 기본값으로만 동작).
     * 1.5.1에서 11로 올림 (출석 상점 고정 NPC /roycore shop setnpc|removenpc|info · shop.npc.* · 상점 OP 무료 구매 메시지, config-version 10 → 11).
     */
    public static final int CURRENT_CONFIG_VERSION = 17;

    private static final Map<String, String> DEFAULT_MESSAGES = Map.ofEntries(
            Map.entry("prefix", "<gradient:#7f5af0:#2cb67d><bold>RoyCore</bold></gradient> <dark_gray>»</dark_gray> "),
            Map.entry("no-permission", "<red>권한이 없습니다.</red>"),
            Map.entry("no-player", "<red>플레이어만 사용할 수 있습니다.</red>"),
            Map.entry("player-not-found", "<red>{player} 플레이어를 찾을 수 없습니다.</red>"),
            Map.entry("portal-no-destination", "<red>포탈 목적지가 아직 설정되지 않았습니다. 관리자가 <yellow>/roycore portal setdest</yellow>를 실행해야 합니다.</red>"),
            Map.entry("portal-destination-missing-world", "<red>목적지 월드({world})를 불러올 수 없습니다.</red>"),
            Map.entry("portal-combat-blocked", "<red>전투 중에는 텔레포트할 수 없습니다. <yellow>{seconds}초</yellow> 후 다시 시도하세요.</red>"),
            Map.entry("portal-no-return", "<red>돌아갈 출발 위치가 없습니다. 먼저 귀환 주문서로 마을에 다녀오세요.</red>"),
            Map.entry("portal-channel-start", "<aqua>귀환 주문서를 펼칩니다. <yellow>{seconds}초</yellow> 동안 움직이지 마세요.</aqua>"),
            Map.entry("portal-channel-progress", "<aqua>귀환 중... <yellow>{seconds}초</yellow></aqua>"),
            Map.entry("portal-channel-move", "<red>움직여서 귀환이 취소되었습니다.</red>"),
            Map.entry("portal-channel-damage", "<red>공격을 받아 귀환이 취소되었습니다.</red>"),
            Map.entry("portal-channel-item", "<red>손에서 주문서가 사라져 귀환이 취소되었습니다.</red>"),
            Map.entry("portal-channel-reload", "<red>플러그인 설정이 갱신되어 귀환이 취소되었습니다.</red>"),
            Map.entry("portal-teleport-failed", "<red>텔레포트에 실패했습니다. 잠시 후 다시 시도하세요.</red>"),
            Map.entry("portal-teleported", "<light_purple>마을로 귀환했습니다.</light_purple>"),
            Map.entry("portal-returned", "<light_purple>{world} 월드의 원래 위치로 복귀했습니다.</light_purple>"),
            Map.entry("portal-back-teleported", "<light_purple>{world} 월드의 마지막 출발 위치로 복귀했습니다.</light_purple>"),
            Map.entry("setdest-success", "<green>포탈 목적지를 설정했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("setdest-failed", "<red>포탈 목적지 저장에 실패했습니다.</red>"),
            Map.entry("setspawn-deprecated", "<gray>참고: <yellow>/roycore setspawn</yellow>은 다음 버전에서 정리될 예정입니다. 앞으로는 <yellow>/roycore portal setdest</yellow>를 사용하세요.</gray>"),
            Map.entry("townspot-success", "<green>마을 포탈 슬롯 중심을 설정했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("townspot-failed", "<red>마을 포탈 슬롯 중심 저장에 실패했습니다.</red>"),
            Map.entry("return-region-usage", "<yellow>/roycore portal setreturn <pos1|pos2|clear|status></yellow>"),
            Map.entry("return-region-pos1-saved", "<green>복귀 영역 모서리 1을 저장했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("return-region-pos2-saved", "<green>복귀 영역 모서리 2를 저장했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("return-region-other-corner-cleared", "<yellow>다른 월드에 있던 기존 모서리 2를 지웠습니다.</yellow>"),
            Map.entry("return-region-need-pos1", "<red>먼저 <yellow>/roycore portal setreturn pos1</yellow>로 모서리 1을 지정하세요.</red>"),
            Map.entry("return-region-world-mismatch", "<red>모서리 1과 다른 월드입니다. 같은 월드에서 지정하세요. (모서리 1 월드: {world})</red>"),
            Map.entry("return-region-cleared", "<green>복귀 영역을 삭제했습니다.</green>"),
            Map.entry("return-region-empty", "<gray>설정된 복귀 영역이 없습니다.</gray>"),
            Map.entry("return-region-status-pos1", "<gray>모서리 1: <white>{pos1}</white></gray>"),
            Map.entry("return-region-status-pos2", "<gray>모서리 2: <white>{pos2}</white></gray>"),
            Map.entry("return-region-status-incomplete", "<yellow>두 모서리가 모두 지정되어야 복귀가 동작합니다.</yellow>"),
            Map.entry("return-region-status-complete", "<green>복귀 영역 활성화됨</green> <gray>({world} {corners} · {size}블록)</gray>"),
            Map.entry("return-region-no-origin", "<gray>돌아갈 출발 위치가 없습니다. 먼저 귀환 주문서로 마을에 다녀오세요.</gray>"),
            Map.entry("return-region-teleported", "<light_purple>복귀 포탈을 통해 {world} 월드의 마지막 출발 위치로 돌아왔습니다.</light_purple>"),
            Map.entry("return-region-failed", "<red>복귀 텔레포트에 실패했습니다.</red>"),
            Map.entry("return-region-save-failed", "<red>복귀 영역 좌표 저장에 실패했습니다.</red>"),
            Map.entry("townportal-no-center", "<red>마을 포탈 중심이 설정되지 않았습니다. 관리자가 <yellow>/roycore portal settownspot</yellow> 또는 <yellow>/roycore portal setdest</yellow>를 실행해야 합니다.</red>"),
            Map.entry("townportal-too-close", "<red>마을 포탈 중심과 너무 가깝습니다. 조금 떨어진 곳에서 사용하세요.</red>"),
            Map.entry("townportal-no-slots", "<red>마을에 빈 포탈 자리가 없습니다. 잠시 후 다시 시도하세요.</red>"),
            Map.entry("townportal-open-failed", "<red>마을 포탈을 열지 못했습니다.</red>"),
            Map.entry("townportal-opened", "<light_purple>마을 포탈을 열었습니다.</light_purple> <gray>({duration}초 유지 · 마을 {x}, {y}, {z})</gray>"),
            Map.entry("townportal-expired", "<gray>{owner}의 마을 포탈이 닫혔습니다.</gray>"),
            Map.entry("townportal-replaced", "<gray>새 마을 포탈을 열어 기존 포탈을 닫았습니다.</gray>"),
            Map.entry("townportal-teleported-town", "<light_purple>{owner}의 포탈을 통해 마을로 이동했습니다.</light_purple>"),
            Map.entry("townportal-teleported-field", "<light_purple>{owner}의 포탈을 통해 현장으로 이동했습니다.</light_purple>"),
            Map.entry("townportal-reentry", "<gray>포탈은 <yellow>{seconds}초</yellow> 후 다시 이용할 수 있습니다.</gray>"),
            Map.entry("townportal-limit", "<red>마을 포탈은 개인당 1개만 소지할 수 있습니다.</red>"),
            Map.entry("townportal-limit-target", "<red>{player}님이 이미 마을 포탈을 소지하고 있습니다.</red> <gray>(--force로 강제 지급)</gray>"),
            Map.entry("townportal-give-success", "<green>{player}에게 마을 포탈을 지급했습니다.</green>"),
            Map.entry("townportal-give-received", "<light_purple>RoyCore 마을 포탈을 받았습니다.</light_purple>"),
            Map.entry("townportal-give-forced", "<yellow>소지 한도를 무시하고 마을 포탈을 강제 지급했습니다.</yellow>"),
            Map.entry("townportal-list-header", "<gradient:#7f5af0:#2cb67d><bold>활성 마을 포탈</bold></gradient> <gray>({count}개)</gray>"),
            Map.entry("townportal-list-entry", "<gray>- <white>{owner}</white> · 현장 {field} · 마을 {town} · 남은 {seconds}초</gray>"),
            Map.entry("townportal-list-empty", "<gray>활성화된 마을 포탈이 없습니다.</gray>"),
            Map.entry("townportal-closeall", "<green>마을 포탈 {count}개를 모두 닫았습니다.</green>"),
            Map.entry("portal-give-success", "<green>{player}에게 귀환 주문서 {amount}개를 지급했습니다.</green>"),
            Map.entry("portal-give-received", "<light_purple>RoyCore 귀환 주문서 {amount}개를 받았습니다.</light_purple>"),
            Map.entry("portal-give-invalid", "<red>수량은 1 이상 {max} 이하로 입력하세요.</red>"),
            Map.entry("give-usage", "<yellow>/roycore give <scroll|townportal> <플레이어> [수량|--force]</yellow>"),
            Map.entry("reload-success", "<green>설정을 다시 불러왔습니다.</green>"),
            Map.entry("reload-failed", "<red>설정을 다시 불러오지 못했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("info-header", "<gradient:#7f5af0:#2cb67d><bold>RoyCore</bold></gradient> <gray>v{version}</gray>"),
            Map.entry("info-destination", "<gray>포탈 목적지: <white>{destination}</white></gray>"),
            Map.entry("info-townspot", "<gray>마을 포탈 중심: <white>{townspot}</white></gray>"),
            Map.entry("info-portals", "<gray>활성 마을 포탈: <white>{portals}개</white></gray>"),
            Map.entry("info-return-region", "<gray>복귀 영역: <white>{region}</white></gray>"),
            Map.entry("info-database", "<gray>데이터베이스: <white>{database}</white></gray>"),
            Map.entry("roycore-help-1", "<yellow>/roycore portal setdest</yellow> <dark_gray>-</dark_gray> <gray>현재 위치를 포탈 목적지로 지정</gray>"),
            Map.entry("roycore-help-2", "<yellow>/roycore portal settownspot</yellow> <dark_gray>-</dark_gray> <gray>마을 포탈 슬롯 중심 지정</gray>"),
            Map.entry("roycore-help-3", "<yellow>/roycore portal setreturn <pos1|pos2|clear|status></yellow> <dark_gray>-</dark_gray> <gray>로비 복귀 영역 관리</gray>"),
            Map.entry("roycore-help-4", "<yellow>/roycore give <scroll|townportal> <플레이어> [수량]</yellow> <dark_gray>-</dark_gray> <gray>귀환 주문서·마을 포탈 지급</gray>"),
            Map.entry("roycore-help-5", "<yellow>/roycore portal list | closeall</yellow> <dark_gray>-</dark_gray> <gray>활성 마을 포탈 확인 / 모두 닫기</gray>"),
            Map.entry("roycore-help-6", "<yellow>/roycore reload | info</yellow> <dark_gray>-</dark_gray> <gray>설정 다시 불러오기 / 상태 확인</gray>"),
            Map.entry("roycore-help-7", "<yellow>/roycore reset <플레이어> [attendance|coins|all]</yellow> <dark_gray>-</dark_gray> <gray>출석·코인 초기화 (기본 all · 인벤토리는 유지)</gray>"),
            // ---- 1.4.0 ----
            Map.entry("roycore-help-8", "<yellow>/roycore town <register [반경]|unregister|info></yellow> <dark_gray>-</dark_gray> <gray>보고 있는 독서대를 마을 게시판으로 등록/해제</gray>"),
            Map.entry("town-usage", "<yellow>/roycore town <register [반경]|unregister|info></yellow>"),
            Map.entry("town-register-success", "<green>마을 게시판 독서대를 등록했습니다.</green> <gray>({world} {x}, {y}, {z} · 반경 {radius}블록)</gray>"),
            Map.entry("town-register-replaced", "<yellow>기존 마을 등록을 새 독서대 위치로 덮어썼습니다.</yellow>"),
            Map.entry("town-register-failed", "<red>마을 등록 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("town-not-lectern", "<red>등록할 수 없습니다. 독서대(LECTERN) 블록을 바라보고 실행하세요.</red>"),
            Map.entry("town-invalid-radius", "<red>반경은 1~{max} 사이로 입력하세요.</red>"),
            Map.entry("town-unregister-success", "<green>마을 등록을 해제했습니다.</green> <gray>(이제 어떤 독서대도 마을 게시판으로 동작하지 않습니다)</gray>"),
            Map.entry("town-unregister-empty", "<gray>등록된 마을이 없습니다.</gray>"),
            Map.entry("town-board-protected", "<red>등록된 마을 게시판 독서대는 관리자만 부술 수 있습니다.</red>"),
            Map.entry("town-info-none", "<gray>등록된 마을이 없습니다.</gray> <yellow>/roycore town register [반경]</yellow>"),
            Map.entry("town-info-registered", "<gray>마을 게시판: <white>{board}</white> · 반경 <white>{radius}</white>블록 · 등록자 <white>{by}</white></gray>"),
            Map.entry("info-town", "<gray>마을: <white>{town}</white></gray>"),
            // ---- 1.5.0 탑 게시판 독서대 (/roycore tower) ----
            Map.entry("roycore-help-9", "<yellow>/roycore tower <register|unregister|info></yellow> <dark_gray>-</dark_gray> <gray>보고 있는 독서대를 무한의 탑 게시판으로 등록/해제 (OP)</gray>"),
            Map.entry("tower-usage", "<yellow>/roycore tower <register|unregister|info></yellow>"),
            Map.entry("tower-register-success", "<green>무한의 탑 게시판 독서대를 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("tower-register-replaced", "<yellow>기존 탑 게시판 등록을 새 독서대 위치로 덮어썼습니다.</yellow>"),
            Map.entry("tower-register-failed", "<red>탑 게시판 등록 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("tower-not-lectern", "<red>등록할 수 없습니다. 독서대(LECTERN) 블록을 바라보고 실행하세요.</red>"),
            Map.entry("tower-unregister-success", "<green>무한의 탑 게시판 등록을 해제했습니다.</green> <gray>(이제 어떤 독서대도 탑 게시판으로 동작하지 않습니다)</gray>"),
            Map.entry("tower-unregister-empty", "<gray>등록된 탑 게시판이 없습니다.</gray>"),
            Map.entry("tower-board-protected", "<red>등록된 무한의 탑 게시판 독서대는 관리자만 부술 수 있습니다.</red>"),
            Map.entry("tower-info-none", "<gray>등록된 탑 게시판이 없습니다.</gray> <yellow>/roycore tower register</yellow> <gray>(OP)</gray>"),
            Map.entry("tower-info-registered", "<gray>무한의 탑 게시판: <white>{board}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("info-tower-board", "<gray>탑 게시판: <white>{tower}</white></gray>"),
            // ---- 1.5.1 출석 상점 고정 NPC (/roycore shop) ----
            Map.entry("roycore-help-10", "<yellow>/roycore shop <setnpc|setnpcname|removenpc|setblock|removeblock|blockinfo|info></yellow> <dark_gray>-</dark_gray> <gray>출석 상점 장식 NPC·오픈 블록 (OP)</gray>"),
            Map.entry("shop-usage", "<yellow>/roycore shop <setnpc|setnpcname <이름>|removenpc|setblock|removeblock|blockinfo|info></yellow>"),
            Map.entry("shop-npc-set", "<green>출석 상점 NPC를 이 위치에 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("shop-npc-removed", "<gray>등록된 출석 상점 NPC를 제거했습니다.</gray>"),
            Map.entry("shop-npc-not-set", "<gray>등록된 출석 상점 NPC가 없습니다.</gray>"),
            Map.entry("shop-npc-save-failed", "<red>출석 상점 NPC 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("shop-npc-info-none", "<gray>등록된 출석 상점 NPC가 없습니다.</gray> <yellow>/roycore shop setnpc</yellow> <gray>(OP)</gray>"),
            Map.entry("shop-npc-info-registered", "<gray>출석 상점 NPC: <white>{npc}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("info-shop-npc", "<gray>상점 NPC: <white>{shopnpc}</white></gray>"),
            Map.entry("shop-npc-sneak-hint", "<yellow>Shift + 우클릭</yellow> <gray>으로 상점을 엽니다</gray>"),
            // ---- 1.7.2 출석 상점 장식 NPC(상호작용 OFF · 이름 설정) + 오픈 블록 + 퀘스트 장식 NPC + 금고 이동 ----
            Map.entry("shop-setnpcname-usage", "<yellow>/roycore shop setnpcname <이름></yellow> <dark_gray>-</dark_gray> <gray>출석 상점 NPC 이름 설정 (MiniMessage/색상 · 공백 가능)</gray>"),
            Map.entry("shop-npc-name-set", "<green>출석 상점 NPC 이름을 바꿨습니다.</green> <gray>→ {name}</gray>"),
            Map.entry("shop-npc-name-not-set", "<gray>먼저 <yellow>/roycore shop setnpc</yellow>로 출석 상점 NPC를 등록하세요.</gray>"),
            Map.entry("shop-npc-name-invalid", "<red>이름이 비어 있거나 너무 깁니다.</red> <gray>(최대 {max}자)</gray>"),
            Map.entry("shop-npc-name-save-failed", "<red>출석 상점 NPC 이름 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("shop-npc-name-current", "<gray>상점 NPC 이름: {name}</gray>"),
            Map.entry("shop-block-set", "<green>이 블록을 출석 상점 오픈 블록으로 등록했습니다.</green> <gray>({world} {x}, {y}, {z} · {material} · 이제 그냥 우클릭하면 상점이 열립니다)</gray>"),
            Map.entry("shop-block-already", "<yellow>이 블록은 이미 출석 상점 블록으로 등록되어 있습니다.</yellow> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("shop-block-no-block", "<red>바라보는 블록이 없습니다. 상점 블록으로 등록할 블록을 6블록 이내로 바라보고 실행하세요.</red>"),
            Map.entry("shop-block-save-failed", "<red>출석 상점 블록 등록 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("shop-block-removed", "<green>출석 상점 블록 등록을 해제했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("shop-block-not-registered", "<gray>바라보는 블록은 등록된 출석 상점 블록이 아닙니다.</gray>"),
            Map.entry("shop-block-remove-failed", "<red>출석 상점 블록 등록 해제 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("shop-block-info-none", "<gray>등록된 출석 상점 블록이 없습니다.</gray> <yellow>/roycore shop setblock</yellow> <gray>(OP)</gray>"),
            Map.entry("shop-block-info-header", "<gradient:#7f5af0:#2cb67d><bold>출석 상점 블록</bold></gradient> <gray>({count}곳)</gray>"),
            Map.entry("shop-block-info-entry", "<gray>- <white>{world} {x}, {y}, {z}</white> <gray>({material})</gray> · 등록자 <white>{by}</white></gray>"),
            Map.entry("shop-block-info-target-registered", "<gray>바라보는 블록: <white>{block}</white> · <green>상점 블록 등록됨</green></gray>"),
            Map.entry("shop-block-info-target-unregistered", "<gray>바라보는 블록: <white>{block}</white> · <yellow>상점 블록 미등록</yellow></gray>"),
            Map.entry("shop-block-count", "<gray>상점 블록: <white>{count}곳</white></gray>"),
            Map.entry("shop-block-protected", "<red>등록된 출석 상점 블록은 부술 수 없습니다.</red> <gray>(관리자: <white>/roycore shop removeblock</white> 후 해제)</gray>"),
            Map.entry("roycore-help-13", "<yellow>/roycore quest <setnpc|setnpcname|removenpc|info></yellow> <dark_gray>-</dark_gray> <gray>마을 퀘스트 장식 NPC (상호작용 OFF · OP)</gray>"),
            Map.entry("quest-usage", "<yellow>/roycore quest <setnpc|setnpcname <이름>|removenpc|info></yellow>"),
            Map.entry("quest-npc-set", "<green>마을 퀘스트 장식 NPC를 이 위치에 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("quest-npc-removed", "<gray>등록된 퀘스트 장식 NPC를 제거했습니다.</gray>"),
            Map.entry("quest-npc-not-set", "<gray>등록된 퀘스트 장식 NPC가 없습니다.</gray>"),
            Map.entry("quest-npc-save-failed", "<red>퀘스트 장식 NPC 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("quest-npc-info-none", "<gray>등록된 퀘스트 장식 NPC가 없습니다.</gray> <yellow>/roycore quest setnpc</yellow> <gray>(OP)</gray>"),
            Map.entry("quest-npc-info-registered", "<gray>퀘스트 장식 NPC: <white>{npc}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("quest-setnpcname-usage", "<yellow>/roycore quest setnpcname <이름></yellow> <dark_gray>-</dark_gray> <gray>퀘스트 장식 NPC 이름 설정 (MiniMessage/색상 · 공백 가능)</gray>"),
            Map.entry("quest-npc-name-set", "<green>퀘스트 장식 NPC 이름을 바꿨습니다.</green> <gray>→ {name}</gray>"),
            Map.entry("quest-npc-name-not-set", "<gray>먼저 <yellow>/roycore quest setnpc</yellow>로 퀘스트 장식 NPC를 등록하세요.</gray>"),
            Map.entry("quest-npc-name-invalid", "<red>이름이 비어 있거나 너무 깁니다.</red> <gray>(최대 {max}자)</gray>"),
            Map.entry("quest-npc-name-save-failed", "<red>퀘스트 장식 NPC 이름 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("quest-npc-name-current", "<gray>퀘스트 NPC 이름: {name}</gray>"),
            // ---- 1.6.0 공용 개인 금고 (/roycore vault) ----
            Map.entry("roycore-help-11", "<yellow>/roycore vault <register|unregister|move [번호]|info|cleardisplays></yellow> <dark_gray>-</dark_gray> <gray>공용 개인 금고 등록/해제/이동/목록/유령 표시 정리 (OP)</gray>"),
            Map.entry("vault-usage", "<yellow>/roycore vault <register|unregister|move [번호]|info|cleardisplays></yellow>"),
            Map.entry("vault-register-success", "<green>개인 금고로 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("vault-register-already", "<yellow>이 블록은 이미 개인 금고로 등록되어 있습니다.</yellow> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("vault-register-no-block", "<red>바라보는 블록이 없습니다. 금고로 등록할 블록을 6블록 이내로 바라보고 실행하세요.</red>"),
            Map.entry("vault-register-failed", "<red>개인 금고 등록 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("vault-unregister-success", "<green>개인 금고 등록을 해제했습니다.</green> <gray>({world} {x}, {y}, {z} · 보관 데이터는 유지)</gray>"),
            Map.entry("vault-unregister-not-registered", "<gray>바라보는 블록은 등록된 개인 금고가 아닙니다.</gray>"),
            Map.entry("vault-unregister-failed", "<red>개인 금고 등록 해제 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("vault-info-none", "<gray>등록된 개인 금고가 없습니다.</gray> <yellow>/roycore vault register</yellow> <gray>(OP)</gray>"),
            Map.entry("vault-info-header", "<gradient:#7f5af0:#2cb67d><bold>개인 금고</bold></gradient> <gray>({count}곳)</gray>"),
            Map.entry("vault-info-entry", "<gray><white>{index}.</white> <white>{world} {x}, {y}, {z}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("vault-cleardisplays-result", "<green>개인 금고 표시 엔티티를 정리했습니다.</green> <gray>(유령 {ghost}개 · 중복 {duplicate}개 제거 · 유지 {kept}개)</gray>"),
            Map.entry("vault-cleardisplays-none", "<green>정리할 개인 금고 표시 엔티티가 없습니다.</green> <gray>(유지 {kept}개)</gray>"),
            Map.entry("vault-block-protected", "<red>등록된 개인 금고 블록은 부술 수 없습니다.</red> <gray>(관리자: <white>/roycore vault unregister</white> 후 해제)</gray>"),
            // ---- 1.7.2 개인 금고 이동 (/roycore vault move) ----
            Map.entry("vault-move-success", "<green>개인 금고를 새 위치로 옮겼습니다.</green> <gray>(기존 {from} → 새 위치 {world} {x}, {y}, {z} · 보관 데이터 100% 유지 · 기존 블록은 일반 강화 심층암으로 남습니다)</gray>"),
            Map.entry("vault-move-none", "<gray>옮길 개인 금고가 없습니다.</gray> <yellow>/roycore vault register</yellow> <gray>(OP)</gray>"),
            Map.entry("vault-move-need-index", "<yellow>금고가 {count}곳 있습니다. 옮길 금고 번호를 함께 입력하세요.</yellow> <gray>/roycore vault move <번호> · 번호는 /roycore vault info 기준</gray>"),
            Map.entry("vault-move-invalid-index", "<red>금고 번호가 올바르지 않습니다.</red> <gray>(1~{count} · /roycore vault info 기준)</gray>"),
            Map.entry("vault-move-no-block", "<red>바라보는 블록이 없습니다. 새 금고 자리(강화 심층암)를 6블록 이내로 바라보고 실행하세요.</red>"),
            Map.entry("vault-move-not-material", "<red>새 금고 자리는 강화 심층암(REINFORCED_DEEPSLATE) 블록이어야 합니다.</red>"),
            Map.entry("vault-move-already-vault", "<red>그 블록은 이미 개인 금고로 등록되어 있습니다.</red> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("vault-move-same-block", "<gray>지금 등록된 금고와 같은 블록입니다. 다른 위치의 강화 심층암을 바라보세요.</gray>"),
            Map.entry("vault-move-source-not-found", "<red>옮길 개인 금고를 찾을 수 없습니다.</red>"),
            Map.entry("vault-move-failed", "<red>개인 금고 이동 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("info-vault", "<gray>개인 금고: <white>{vault}</white></gray>"),
            // ---- 1.7.0 개인 구역 보호 (/roycore zone) ----
            Map.entry("roycore-help-12", "<yellow>/roycore zone [create|wand|pos1|pos2|move|expand|setentrance|ticket|delete|admin]</yellow> <dark_gray>-</dark_gray> <gray>개인 구역 보호 (내 구역 GUI는 /roycore zone)</gray>"),
            Map.entry("info-zones", "<gray>개인 구역: <white>{zones}</white></gray>"),
            Map.entry("zone-usage", "<yellow>/roycore zone [create|wand|pos1|pos2|preview|show|move|expand|setentrance|ticket [플레이어]|delete confirm|members|visitors|info|guestbook [페이지]|sign <메시지>|admin]</yellow>"),
            Map.entry("zone-help-1", "<yellow>/roycore zone</yellow> <dark_gray>-</dark_gray> <gray>내 구역 GUI 열기 (없으면 구역 만들기 화면)</gray>"),
            Map.entry("zone-help-2", "<yellow>/roycore zone wand</yellow> <dark_gray>-</dark_gray> <gray>지정 막대 받기 (좌클릭 1번 · 우클릭 2번 꼭짓점)</gray>"),
            Map.entry("zone-help-3", "<yellow>/roycore zone create</yellow> <dark_gray>-</dark_gray> <gray>선택한 2점(중앙 기준 기본 크기)으로 구역 생성</gray>"),
            Map.entry("zone-help-4", "<yellow>/roycore zone setentrance</yellow> <dark_gray>-</dark_gray> <gray>현재 위치를 입구로 지정 (구역 밖·안전지대)</gray>"),
            Map.entry("zone-help-5", "<yellow>/roycore zone expand</yellow> <dark_gray>-</dark_gray> <gray>출석 코인으로 크기 확장</gray>"),
            Map.entry("zone-help-6", "<yellow>/roycore zone ticket [플레이어]</yellow> <dark_gray>-</dark_gray> <gray>1회용 방문권 발행 (1일 한도)</gray>"),
            Map.entry("zone-help-7", "<yellow>/roycore zone move</yellow> <dark_gray>-</dark_gray> <gray>선택한 자리로 구역 이전 (확장 크기 유지)</gray>"),
            Map.entry("zone-help-8", "<yellow>/roycore zone delete confirm</yellow> <dark_gray>-</dark_gray> <gray>구역 삭제 (확인 단계)</gray>"),
            Map.entry("zone-help-9", "<yellow>/roycore zone admin</yellow> <dark_gray>-</dark_gray> <gray>OP 관리자 설정 GUI (기본값·한도·전체 구역 강제 삭제)</gray>"),
            Map.entry("zone-help-10", "<yellow>/roycore zone pos1 | pos2 | preview | show | info | members | visitors | help</yellow> <dark_gray>(show: 내/방문 중 구역 경계 5초 미리보기)</dark_gray>"),
            Map.entry("zone-help-11", "<yellow>/roycore zone guestbook [페이지]</yellow> <dark_gray>-</dark_gray> <gray>내 구역 방명록 보기</gray> · <yellow>/roycore zone sign <메시지></yellow> <dark_gray>-</dark_gray> <gray>방문 중인 구역에 한 줄 남기기</gray>"),
            Map.entry("zone-created", "<green>개인 구역을 만들었습니다!</green> <gray>({world} X {minX}~{maxX} · Z {minZ}~{maxZ} · {size}×{size})</gray>"),
            Map.entry("zone-world-not-allowed", "<red>이 월드({world})에서는 구역을 만들 수 없습니다.</red> <gray>가능한 월드: {worlds}</gray>"),
            Map.entry("zone-selection-missing", "<red>먼저 1번·2번 꼭짓점을 지정하세요.</red> <gray>/roycore zone wand 로 지정 막대를 받을 수 있습니다.</gray>"),
            Map.entry("zone-selection-world-mismatch", "<red>꼭짓점 선택이 현재 월드와 다릅니다. 같은 월드에서 다시 지정하세요.</red>"),
            Map.entry("zone-selection-too-large", "<red>선택 영역이 너무 큽니다.</red> <gray>(선택 X {xLen}칸 × Z {zLen}칸 · 최대 {size}칸) 꼭짓점을 더 가깝게 지정하세요.</gray>"),
            Map.entry("zone-limit-reached", "<red>이 월드에 이미 구역이 있습니다.</red> <gray>(월드당 최대 {limit}개 · 기존 구역을 이전하거나 삭제하세요)</gray>"),
            Map.entry("zone-overlap-zone", "<red>다른 플레이어의 구역과 겹칩니다.</red> <gray>({owner}님의 구역)</gray>"),
            Map.entry("zone-near-spawn", "<red>월드 스폰과 너무 가깝습니다.</red> <gray>(거리 {distance}블록 · 최소 {radius}블록 떨어져야 합니다)</gray>"),
            Map.entry("zone-worldguard-overlap", "<red>기존 보호 구역(WorldGuard)과 겹칩니다.</red> <gray>({region})</gray>"),
            Map.entry("zone-max-size-reached", "<red>이미 최대 크기({max}×{max})입니다.</red>"),
            Map.entry("zone-expand-insufficient", "<red>출석 코인이 부족합니다.</red> <gray>(필요 {cost} 코인 · 보유 {balance} 코인)</gray>"),
            Map.entry("zone-not-found", "<gray>이 월드에 소유한 구역이 없습니다.</gray> <yellow>/roycore zone</yellow>"),
            Map.entry("zone-not-owner", "<red>이 구역의 소유자만 할 수 있습니다.</red>"),
            Map.entry("zone-invalid-target", "<red>대상이 올바르지 않습니다.</red>"),
            Map.entry("zone-entrance-set", "<green>입구를 지정했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("zone-entrance-inside-own", "<red>구역 안은 입구로 지정할 수 없습니다.</red> <gray>구역 밖에 서서 지정하세요.</gray>"),
            Map.entry("zone-entrance-inside-other", "<red>다른 플레이어의 구역({owner}) 안은 입구로 지정할 수 없습니다.</red>"),
            Map.entry("zone-entrance-unsafe", "<red>안전하지 않은 위치입니다.</red> <gray>발밑이 고체 블록이고 머리 위 2칸이 비어 있는 곳에서 지정하세요.</gray>"),
            Map.entry("zone-entrance-wrong-world", "<red>입구는 구역과 같은 월드에서만 지정할 수 있습니다.</red>"),
            Map.entry("zone-moved", "<green>구역을 선택한 자리로 이전했습니다.</green> <gray>({world} X {minX}~{maxX} · Z {minZ}~{maxZ} · {size}×{size})</gray>"),
            Map.entry("zone-expanded", "<green>구역을 {size}×{size}로 확장했습니다.</green> <gray>({costText})</gray>"),
            Map.entry("zone-entrance-cleared", "<yellow>기존 입구가 새 구역과 겹치거나 안전하지 않아 초기화되었습니다. 입구를 다시 지정하세요.</yellow>"),
            Map.entry("zone-deleted", "<green>구역을 삭제했습니다.</green> <gray>({world} {size} · 설치한 블록은 그대로 남습니다)</gray>"),
            Map.entry("zone-delete-confirm-cli", "<yellow>구역을 삭제하려면 <white>/roycore zone delete confirm</white>을 입력하세요.</yellow>"),
            Map.entry("zone-pos-set", "<green>{pos}번 꼭짓점을 지정했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("zone-pos-both-ready", "<aqua>두 꼭짓점이 지정되었습니다. 미리보기 영역: X {minX}~{maxX} · Z {minZ}~{maxZ} ({size}×{size})</aqua> <gray>— /roycore zone create 로 생성</gray>"),
            Map.entry("zone-pos-too-large-hint", "<yellow>선택 영역이 기준 크기({size}칸)를 넘습니다.</yellow> <gray>선택: X {xLen}칸 × Z {zLen}칸</gray>"),
            Map.entry("zone-wand-given", "<green>구역 지정 막대를 받았습니다.</green> <gray>좌클릭=1번 꼭짓점 · 우클릭=2번 꼭짓점 · Y는 무시되고 X·Z만 사용됩니다.</gray>"),
            Map.entry("zone-preview-done", "<aqua>미리보기 파티클을 표시했습니다.</aqua> <gray>(X {minX}~{maxX} · Z {minZ}~{maxZ})</gray>"),
            Map.entry("zone-boundary-shown", "<aqua>구역 경계를 5초간 표시합니다.</aqua> <gray>({world} X {minX}~{maxX} · Z {minZ}~{maxZ} · {size}×{size} · Y 무제한)</gray>"),
            Map.entry("zone-boundary-cooldown", "<yellow>경계 미리보기는 잠시 후 다시 표시할 수 있습니다.</yellow> <gray>({seconds}초 남음)</gray>"),
            Map.entry("zone-selection-cleared", "<gray>꼭짓점 선택을 초기화했습니다.</gray>"),
            Map.entry("zone-entry-denied", "<red>{owner}님의 구역입니다.</red> <gray>입구로 이동했습니다.</gray>"),
            Map.entry("zone-visit-expired", "<red>{owner}님의 구역 방문 시간이 끝났습니다.</red> <gray>입구로 이동했습니다.</gray>"),
            Map.entry("zone-build-denied", "<red>{owner}님의 구역에서는 블록을 설치하거나 부술 수 없습니다.</red>"),
            Map.entry("zone-interact-denied", "<red>{owner}님의 구역입니다.</red> <gray>이 상호작용은 허용되지 않았습니다.</gray>"),
            Map.entry("zone-member-added", "<green>{player}님을 멤버로 추가했습니다.</green> <gray>문 열기 / 상자 열기 권한을 켜 보세요.</gray>"),
            Map.entry("zone-member-removed", "<gray>{player}님을 멤버에서 제거했습니다.</gray>"),
            Map.entry("zone-member-door-toggled", "<green>{player}님의 문 열기 권한: <white>{state}</white></green>"),
            Map.entry("zone-member-chest-toggled", "<green>{player}님의 상자 열기 권한: <white>{state}</white></green>"),
            Map.entry("zone-ticket-issued", "<green>방문권을 발행했습니다.</green> <gray>(대상: {target} · 오늘 {issued}/{limit}장 · 1회용 {minutes}분)</gray>"),
            Map.entry("zone-ticket-received", "<gold>구역 방문권을 받았습니다.</gold> <gray>({owner}님의 구역 · 우클릭으로 사용)</gray>"),
            Map.entry("zone-ticket-daily-limit", "<red>오늘 방문권 발행 한도({limit}장)를 모두 사용했습니다.</red>"),
            Map.entry("zone-ticket-used", "<green>{owner}님의 구역 문이 {minutes}분간 열립니다.</green> <gray>(방문권 1장 소모 · 입장 + 문 열기만)</gray>"),
            Map.entry("zone-ticket-notify-owner", "<aqua>{player}님이 방문권을 사용했습니다.</aqua> <gray>({minutes}분간 문 열기 허용)</gray>"),
            // ---- 1.7.4 구역 방문 알림 + 간단 방명록 ----
            Map.entry("zone-visit-entry-notify", "🏠 {player}님이 방문권으로 내 구역에 입장했습니다."),
            Map.entry("zone-visit-offline-summary", "🏠 부재 중 방문 기록 {count}건이 있습니다. /roycore zone guestbook"),
            Map.entry("zone-sign-usage", "<yellow>/roycore zone sign <한 줄 메시지></yellow> <dark_gray>-</dark_gray> <gray>방문 중인 구역 방명록에 남기기 (1~50자)</gray>"),
            Map.entry("zone-sign-not-in-zone", "<red>구역 안에서만 방명록을 남길 수 있습니다.</red>"),
            Map.entry("zone-sign-own", "<gray>본인 구역에는 방명록을 남길 수 없습니다.</gray> <yellow>/roycore zone guestbook</yellow> <gray>으로 확인하세요.</gray>"),
            Map.entry("zone-sign-no-permission", "<red>이 구역의 방문객만 방명록을 남길 수 있습니다.</red>"),
            Map.entry("zone-sign-length", "<red>방명록은 1~{max}자 한 줄로 입력하세요.</red> <gray>(현재 {length}자)</gray>"),
            Map.entry("zone-sign-banned", "<red>사용할 수 없는 표현이 포함되어 있습니다.</red> <gray>순화해서 다시 남겨 주세요.</gray>"),
            Map.entry("zone-sign-cooldown", "<yellow>방명록은 {seconds}초 후에 다시 남길 수 있습니다.</yellow>"),
            Map.entry("zone-sign-success", "<green>📖 방명록에 글을 남겼습니다.</green> <gray>({owner}님의 구역 · {length}자)</gray>"),
            Map.entry("zone-guestbook-notify-owner", "<aqua>📖 {player}님이 방명록에 글을 남겼습니다:</aqua> <white>{message}</white>"),
            Map.entry("zone-guestbook-empty", "<gray>아직 방명록 글이 없습니다.</gray> <dark_gray>({owner}님의 구역 · 방문객은 구역 안에서 <white>/roycore zone sign <메시지></white> 로 남길 수 있습니다)</dark_gray>"),
            Map.entry("zone-guestbook-header", "<gradient:#7f5af0:#2cb67d><bold>📖 {owner}님의 구역 방명록</bold></gradient> <gray>(총 {total}건 · {page}/{pages}페이지)</gray>"),
            Map.entry("zone-guestbook-entry", "<gray>{index}. <white>{writer}</white> <dark_gray>{date}</dark_gray></gray> <white>{message}</white>"),
            Map.entry("zone-guestbook-page-hint", "<dark_gray>/roycore zone guestbook <페이지> 로 더 볼 수 있습니다. (현재 {page}/{pages} · 다음 {next})</dark_gray>"),
            Map.entry("zone-ticket-invalid", "<red>유효하지 않은 방문권입니다.</red>"),
            Map.entry("zone-ticket-already-used", "<red>이미 사용한 방문권입니다.</red>"),
            Map.entry("zone-ticket-zone-gone", "<red>대상 구역이 사라져 방문권을 사용할 수 없습니다.</red>"),
            Map.entry("zone-ticket-own-zone", "<gray>이미 본인 구역입니다.</gray>"),
            Map.entry("zone-kick-success", "<green>{player}님을 구역 밖으로 내보냈습니다.</green> <gray>(방문 권한 회수)</gray>"),
            Map.entry("zone-kicked-target", "<yellow>{owner}님에 의해 구역 밖으로 이동되었습니다.</yellow>"),
            Map.entry("zone-admin-setting-changed", "<green>{setting} 설정을 {value}(으)로 변경했습니다.</green>"),
            Map.entry("zone-admin-settings-reset", "<green>구역 설정을 config 기본값으로 초기화했습니다.</green>"),
            Map.entry("zone-admin-force-deleted", "<green>{owner}님의 구역({world})을 강제 삭제했습니다.</green>"),
            Map.entry("zone-info", "<gray>내 구역: <white>{world} X {minX}~{maxX} · Z {minZ}~{maxZ} ({size}×{size})</white> · 입구 <white>{entrance}</white> · 멤버 <white>{members}명</white></gray>"),
            Map.entry("zone-db-error", "<red>구역 데이터 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("command-return-blocked", "<red>이 월드에서는 명령어로 마을에 이동할 수 없습니다.</red> <gray>귀환 주문서 또는 마을 포탈을 사용해 주세요.</gray>"),
            Map.entry("haven-block-protected", "<red>Haven 월드에서는 블록을 설치하거나 부술 수 없습니다.</red>"),
            Map.entry("reset-usage", "<yellow>/roycore reset <플레이어> [attendance|coins|all]</yellow>"),
            Map.entry("reset-success", "<green>{player}의 {type} 초기화를 완료했습니다.</green> <gray>(인벤토리 아이템은 유지)</gray>"),
            Map.entry("reset-failed", "<red>{player}의 {type} 초기화에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("portal-command-usage", "<yellow>/portal back</yellow> <dark_gray>-</dark_gray> <gray>마지막 출발 위치로 복귀</gray>"),
            Map.entry("attendance-login-reward", "<green>오늘의 출석 보상 <yellow>{coins} 코인</yellow>을 적립했습니다.</green> <gray>(연속 {streak}일)</gray>"),
            Map.entry("attendance-already", "<gray>오늘 출석은 이미 완료했습니다.</gray>"),
            Map.entry("attendance-info", "<gray>{cycle}시즌 <yellow>{day}일차</yellow> ({todayClaimed}) · 연속 출석 <yellow>{streak}일</yellow> · 최고 <yellow>{best}일</yellow> · 누적 <yellow>{total}일</yellow> · 잔액 <gold>{balance} 코인</gold></gray>"),
            Map.entry("attendance-claimed", "<green>제 {day}일차 출석 보상 <yellow>+{coins} 코인</yellow>을 받았습니다.</green> <gray>(연속 {streak}일 · 잔액 {balance} 코인)</gray>"),
            Map.entry("attendance-auto-converted", "<gold>보유 코인이 {threshold}개 이상이라 선물 {gifts}개로 자동 교환했습니다.</gold>"),
            Map.entry("attendance-pending-claimed", "<green>대기 보관함에서 아이템 {count}건을 수령했습니다.</green>"),
            Map.entry("attendance-pending-none", "<gray>수령할 대기 보관함 아이템이 없습니다.</gray>"),
            Map.entry("attendance-withdraw-success", "<green>출석 코인 {amount}개를 꺼냈습니다.</green>"),
            Map.entry("attendance-withdraw-queued", "<yellow>인벤토리가 부족해 일부를 대기 보관함에 보관했습니다. </yellow><gray>나중에 <white>/attendance claim</white>으로 수령하세요.</gray>"),
            Map.entry("attendance-withdraw-invalid", "<red>수량은 1 이상 {max} 이하로 입력하세요.</red>"),
            Map.entry("attendance-withdraw-insufficient", "<red>잔액이 부족합니다. (보유 {balance} 코인)</red>"),
            Map.entry("attendance-deposited", "<green>출석 코인 {amount}개를 잔액에 넣었습니다.</green>"),
            Map.entry("attendance-deposit-failed", "<red>코인 입금에 실패했습니다. 잠시 후 다시 시도하세요.</red>"),
            Map.entry("attendance-shop-opened", "<aqua>출석 상점을 열었습니다.</aqua>"),
            Map.entry("attendance-shop-empty", "<gray>상점에 등록된 상품이 없습니다.</gray>"),
            Map.entry("attendance-shop-no-coins", "<red>출석 코인이 부족합니다. </red><gray>(필요 {cost}, 보유 {balance})</gray>"),
            Map.entry("attendance-shop-bought", "<green>{item} 구매 완료! </green><gold>-{cost} 코인</gold>"),
            Map.entry("attendance-shop-bought-op", "<green>{item} 구매 완료! </green><gold>OP 무료 테스트 (코인 차감 없음)</gold>"),
            Map.entry("attendance-shop-failed", "<red>구매 처리에 실패했습니다. 잔액은 환불되었습니다.</red>"),
            Map.entry("attendance-shop-failed-op", "<red>구매 처리에 실패했습니다.</red> <gray>(OP 무료 테스트 · 코인 차감 없음)</gray>"),
            Map.entry("attendance-shop-queued", "<yellow>인벤토리가 부족해 상품을 대기 보관함에 보관했습니다.</yellow> <gray><white>/attendance claim</white>으로 수령하세요.</gray>"),
            Map.entry("attendance-shop-unavailable", "<red>이 상품은 아직 사용할 수 없습니다.</red>"),
            // ---- 1.7.5 일일 무료 귀환주문서 (출석 상점) ----
            Map.entry("attendance-shop-free-bought", "<green>{item} 무료 수령 완료!</green> <gray>(오늘 남은 횟수 {remaining}/{limit})</gray>"),
            Map.entry("attendance-shop-free-limit", "<red>오늘의 무료 수령 횟수({limit}회)를 모두 사용했습니다.</red> <dark_gray>내일 05:00 KST에 다시 채워집니다.</dark_gray>"),
            // ---- 1.7.6 오늘의 식량 (일일 무료 · 출석 상점 9×5 개편) ----
            Map.entry("attendance-shop-free-food-bought", "<green>🍗 {item} {amount}개 무료 수령 완료!</green> <gray>(오늘 남은 횟수 {remaining}/{limit})</gray>"),
            Map.entry("attendance-give-success", "<green>{player}에게 출석 코인 {amount}개를 지급했습니다.</green>"),
            Map.entry("attendance-give-received", "<gold>출석 코인 {amount}개를 받았습니다.</gold>"),
            Map.entry("attendance-give-usage", "<yellow>/attendance give [플레이어] [수량]</yellow>"),
            Map.entry("attendance-command-usage", "<yellow>/attendance [calendar|status|shop|withdraw <수량>|claim|give <플레이어> <수량>]</yellow>"),
            Map.entry("attendance-error", "<red>처리 중 오류가 발생했습니다. 콘솔 로그를 확인하세요.</red>"),
            // ---- 1.8.0 아늑함(Cozy) 등급 · 침대 앵커 · 외출 보너스 4종 ----
            Map.entry("roycore-help-14", "<yellow>/roycore cozy [anchor|scan|info <플레이어>|set-tier <플레이어> <0-5>]</yellow> <dark_gray>-</dark_gray> <gray>아늑함 등급·침대 앵커·외출 보너스 (1.8.0)</gray>"),
            Map.entry("cozy-usage", "<yellow>/roycore cozy [anchor|scan|info <플레이어>|set-tier <플레이어> <0-5>]</yellow>"),
            Map.entry("cozy-disabled", "<red>아늑함 기능이 비활성화되어 있습니다.</red> <gray>(cozy.enabled: false)</gray>"),
            Map.entry("cozy-db-error", "<red>아늑함 데이터 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("cozy-anchor-no-zone", "<red>{world} 월드에 본인 개인 구역이 없습니다.</red> <gray>코지 월드(기본 Homestead)에 구역을 먼저 만드세요.</gray>"),
            Map.entry("cozy-anchor-not-bed", "<red>본인 구역 안 침대 위에 서 있거나 침대를 바라보고 실행하세요.</red>"),
            Map.entry("cozy-anchor-registered", "<green>현재 침대를 아늑함 앵커로 등록했습니다.</green> <gray>({world} {x}, {y}, {z} · 재측정으로 점수를 갱신하세요)</gray>"),
            Map.entry("cozy-anchor-cleared", "<yellow>침대 앵커가 사라져 아늑함 등급이 초기화되었습니다.</yellow> <gray>({world} · 다시 침대를 등록하세요)</gray>"),
            Map.entry("cozy-scan-no-anchor", "<red>먼저 침대 앵커를 등록하세요.</red> <gray>(/roycore cozy anchor 또는 GUI의 「현재 침대 앵커 등록」)</gray>"),
            Map.entry("cozy-scan-started", "<gray>아늑함 측정을 시작했습니다...</gray>"),
            Map.entry("cozy-scan-cooldown", "<gray>다시 측정하려면 <yellow>{seconds}초</yellow> 후에 시도하세요.</gray>"),
            Map.entry("cozy-scan-done", "<green>아늑함 측정 완료:</green> <white>{tier_label}</white> <gray>({score}/100 · 지붕·채광 {roof} · 덮개 {coverage}% · 블록광 {light})</gray>"),
            Map.entry("cozy-scan-partial", "<gray>일부 청크가 로드되지 않아 건너뛰었습니다.</gray> <gray>(강제 로드하지 않음)</gray>"),
            Map.entry("cozy-boon-ready", "<green>아늑한 침대에서 푹 잤습니다. 외출 보너스를 선택할 수 있습니다!</green> <gray>(Lv.{tier} · 오늘 남은 횟수 {remaining}/{limit} · /roycore cozy)</gray>"),
            Map.entry("cozy-boon-activated", "<green>{boon} 효과를 받았습니다.</green> <gray>({minutes}분 · 오늘 남은 횟수 {remaining}/{limit})</gray>"),
            Map.entry("cozy-boon-locked", "<red>외출 보너스는 Lv.{min_tier} 이상 본인 구역 침대에서 취침해야 사용할 수 있습니다.</red>"),
            Map.entry("cozy-boon-tier-locked", "<red>{boon}은(는) Lv.{min_tier} 이상부터 사용할 수 있습니다.</red>"),
            Map.entry("cozy-boon-not-charged", "<red>취침으로 보너스를 충전해야 합니다.</red> <gray>(Lv.{required_tier}+ 본인 구역 침대에서 취침)</gray>"),
            Map.entry("cozy-boon-limit", "<red>오늘의 외출 보너스 횟수({limit}회)를 모두 사용했습니다.</red> <gray>05:00 KST에 초기화됩니다.</gray>"),
            Map.entry("cozy-boon-expired", "<gray>{boon} 효과가 만료되었습니다.</gray>"),
            Map.entry("cozy-boon-cleared", "<gray>{boon} 효과가 해제되었습니다.</gray>"),
            Map.entry("cozy-info", "<gray>{player}: <white>{tier_label}</white> ({score}/100) · 지붕 {roof} · 앵커 {anchor} · 보너스 {boon} (오늘 {used}/{limit} · 충전 {ready})</gray>"),
            Map.entry("cozy-set-tier-success", "<green>{player}의 아늑함 등급을 {tier_label}(으)로 설정했습니다.</green>"),
            Map.entry("cozy-set-tier-usage", "<yellow>/roycore cozy set-tier <플레이어> <0-5></yellow>"),
            // ---- 1.8.0 ZoneGui 방명록 버튼 — 서명 안내 ----
            Map.entry("zone-guestbook-sign-hint", "<gray>방문객은 구역 안에서 <white>/roycore zone sign <메시지></white> 로 방명록을 남길 수 있습니다.</gray>"),
            // ---- 1.8.1 낚시 대어(cm) 기록 & 깜짝 낚임 (fish) ----
            Map.entry("roycore-help-15", "<yellow>/roycore fish [top [어종]]</yellow> <dark_gray>-</dark_gray> <gray>낚시 도감 GUI · 어종별 서버 TOP 5 (1.8.1)</gray>"),
            Map.entry("fish-usage", "<yellow>/roycore fish [top [COD|SALMON|TROPICAL_FISH|PUFFERFISH]]</yellow>"),
            Map.entry("fish-disabled", "<red>낚시 도감 기능이 비활성화되어 있습니다.</red> <gray>(fishing.enabled: false)</gray>"),
            Map.entry("fish-db-error", "<red>낚시 기록 처리에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("fish-lore-length", "<gray>📏 크기: <white>{cm} cm</white></gray>"),
            Map.entry("fish-lore-rarity", "<gray>등급: {rarity}</gray>"),
            Map.entry("fish-rarity-normal", "<white>일반</white>"),
            Map.entry("fish-rarity-big", "<gold><bold>대어</bold></gold>"),
            Map.entry("fish-rarity-legendary", "<light_purple><bold>전설어</bold></light_purple>"),
            Map.entry("fish-personal-best", "<green>🎣 새 개인 최고 기록!</green> <white>{species} {cm} cm</white> <gray>({rarity} · 이전 {previous} cm)</gray>"),
            Map.entry("fish-server-record-broadcast", "<gradient:#7f5af0:#2cb67d><bold>🏆 서버 신기록!</bold></gradient> <white>{player}</white>님이 <yellow>{species}</yellow> <gold><bold>{cm} cm</bold></gold> 대어를 낚았습니다! <gray>({rarity})</gray>"),
            Map.entry("fish-bonus-drop", "<green>✨ 깜짝 낚임!</green> <white>{item}</white><gray>을(를) 건졌습니다.</gray>"),
            Map.entry("fish-top-header", "<gradient:#7f5af0:#2cb67d><bold>🎣 {species} 서버 TOP 5</bold></gradient>"),
            Map.entry("fish-top-empty", "<gray>{species}: 아직 기록이 없습니다.</gray>"),
            Map.entry("fish-top-entry", "<gray>{rank}. <white>{player}</white> <yellow>{cm} cm</yellow> <gray>({rarity})</gray></gray>"),
            Map.entry("fish-top-usage", "<yellow>/roycore fish top [COD|SALMON|TROPICAL_FISH|PUFFERFISH]</yellow>"),
            // ---- 1.8.1 업적 칭호 GUI (title) ----
            Map.entry("roycore-help-16", "<yellow>/roycore title [grant|revoke <플레이어> <칭호ID>]</yellow> <dark_gray>-</dark_gray> <gray>업적 칭호 GUI · 장착/해제 (grant/revoke는 OP · 1.8.1)</gray>"),
            Map.entry("title-usage", "<yellow>/roycore title [grant|revoke <플레이어> <칭호ID>]</yellow>"),
            Map.entry("title-disabled", "<red>칭호 기능이 비활성화되어 있습니다.</red> <gray>(titles.enabled: false)</gray>"),
            Map.entry("title-db-error", "<red>칭호 데이터 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("title-unlocked", "<green>🎉 새 칭호 해금!</green> <white>{title}</white> <gray>— /roycore title 에서 장착하세요.</gray>"),
            Map.entry("title-equipped", "<green>칭호를 장착했습니다:</green> {title}"),
            Map.entry("title-unequipped", "<gray>칭호를 해제했습니다.</gray>"),
            Map.entry("title-not-unlocked", "<red>아직 해금하지 않은 칭호입니다.</red> <gray>({title} · 조건: {condition})</gray>"),
            Map.entry("title-already-unlocked", "<gray>{player}님은 이미 '{title}' 칭호를 해금했습니다.</gray>"),
            Map.entry("title-unknown", "<red>알 수 없는 칭호입니다.</red> <gray>(사용 가능: {ids})</gray>"),
            Map.entry("title-grant-success", "<green>{player}님에게 '{title}' 칭호를 지급했습니다.</green>"),
            Map.entry("title-revoke-success", "<green>{player}님의 '{title}' 칭호를 회수했습니다.</green>"),
            Map.entry("title-revoke-not-owned", "<gray>{player}님은 '{title}' 칭호를 보유하고 있지 않습니다.</gray>"),
            Map.entry("title-grant-usage", "<yellow>/roycore title grant|revoke <플레이어> <칭호ID></yellow>"),
            // ---- 1.8.2 자체 묘비 시스템 (grave) ----
            Map.entry("roycore-help-17", "<yellow>/roycore grave [list|claim [id]|track [latest|id|off]|info]</yellow> <dark_gray>-</dark_gray> <gray>내 묘비 목록·회수·추적 (1.8.2 · 관리자: status/admin/reload)</gray>"),
            Map.entry("grave-usage", "<yellow>/roycore grave [list|claim [id]|track [latest|id|off]|info]</yellow>"),
            Map.entry("grave-admin-usage", "<yellow>/roycore grave admin <recover <id> pending|discard confirm|purge <id> confirm|scan|expire-now <id>></yellow>"),
            Map.entry("grave-disabled", "<red>묘비 기능이 비활성화되어 있습니다.</red> <gray>(graves.enabled: false 또는 GravesX 감지)</gray>"),
            Map.entry("grave-db-error", "<red>묘비 데이터 처리에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("grave-info", "<gray>정책: 최대 {max}기 · 만료 {hours}시간 · 보호 {protect}시간 → {after} · 내 묘비 {open}기 · 가장 오래된 것 <yellow>{remaining}</yellow></gray>"),
            Map.entry("grave-status-header", "<gradient:#7f5af0:#2cb67d><bold>묘비 상태</bold></gradient> <gray>(self: {self} · gravesx: {gravesx})</gray>"),
            Map.entry("grave-status-line", "<gray>{label}: <white>{value}</white></gray>"),
            Map.entry("grave-status-quarantine-warn", "<red>격리된 묘비 {count}건 — /roycore grave status</red> <gray>(LOCKED 격리는 일부 지급 후일 수 있어 pending 복구는 당사자 인벤 확인 뒤에만!)</gray>"),
            Map.entry("grave-created", "<red>✝</red> 묘비가 <white>{world} {x}, {y}, {z}</white>에 생겼어요. <gray>/roycore grave</gray> 로 확인"),
            Map.entry("grave-created-xp-only", "<gold>✝</gold> 경험치 {xp}만 담은 묘비가 <white>{world} {x}, {y}, {z}</white>에 생겼어요."),
            Map.entry("grave-created-fallback", "<yellow>✝</yellow> 안전한 자리를 찾지 못해 <white>{world} {x}, {y}, {z}</white>(폴백)에 묘비가 생겼어요."),
            Map.entry("grave-created-moved", "<red>✝</red> 다른 구역을 피해 묘비가 <white>{world} {x}, {y}, {z}</white>에 생겼어요."),
            Map.entry("grave-migrated-oldest", "<gray>묘비가 {max}기라 가장 오래된 묘비 #{old_id}의 내용을 대기 보관함으로 옮겼어요.</gray>"),
            Map.entry("grave-overflow-pending-full", "<red>대기 보관함이 가득 차 새 묘비를 만들지 못했어요. 아이템은 그 자리에 그대로 드랍되었습니다.</red>"),
            Map.entry("grave-protected", "<red>{owner}님의 묘비입니다.</red> <gray>보호 시간이 지나면 회수할 수 있어요. (남은 보호 {hours}시간)</gray>"),
            Map.entry("grave-claim-success", "<green>✝ 묘비를 회수했습니다.</green> <gray>(아이템 {stacks}스택 · 경험치 {xp})</gray>"),
            Map.entry("grave-claim-pending", "<yellow>인벤토리가 부족해 {stacks}스택을 {owner}님의 대기 보관함으로 보냈어요.</yellow> <gray>/attendance claim 으로 수령하세요.</gray>"),
            Map.entry("grave-claim-protected", "<red>아직 보호 중인 묘비입니다.</red> <gray>남은 보호 {hours}시간</gray>"),
            Map.entry("grave-claim-none", "<gray>이미 회수되었거나 만료된 묘비입니다.</gray>"),
            Map.entry("grave-claim-near-none", "<red>반경 {radius}블록 안에 회수할 묘비가 없습니다.</red>"),
            Map.entry("grave-claim-busy", "<red>묘비를 회수하는 중입니다. 잠시 후 다시 시도하세요.</red>"),
            Map.entry("grave-claim-cooldown", "<yellow>너무 빠릅니다. 잠시 후 다시 시도하세요.</yellow>"),
            Map.entry("grave-preview-header", "<aqua>✝ 묘비 #{id} 미리보기</aqua> <gray>· {stacks}스택 · 경험치 {xp} · 남은 {remaining}</gray>"),
            Map.entry("grave-preview-line", "<gray>- <white>{item}</white> <gray>× {amount}</gray>"),
            Map.entry("grave-preview-more", "<gray>… 외 {more}스택</gray>"),
            Map.entry("grave-preview-none", "<gray>표시할 아이템이 없습니다.</gray>"),
            Map.entry("grave-list-title-info", "<dark_aqua><bold>내 묘비</bold></dark_aqua> <gray>· 목록</gray>"),
            Map.entry("grave-list-title-teleport", "<dark_aqua><bold>내 묘비</bold></dark_aqua> <gray>· 이동</gray>"),
            Map.entry("grave-list-empty", "<gray>묘비가 없습니다. 주문서는 소모되지 않았습니다.</gray>"),
            Map.entry("grave-list-item-name", "<red><bold>✝ 묘비 #{id}</bold></red> <white>{owner}</white>"),
            Map.entry("grave-list-lore-location", "<gray>{world} <white>{x}, {y}, {z}</white></gray>"),
            Map.entry("grave-list-lore-created", "<gray>사망 시각: <white>{time}</white></gray>"),
            Map.entry("grave-list-lore-remaining", "<gray>남은 시간: <aqua>{remaining}</aqua></gray>"),
            Map.entry("grave-list-lore-contents", "<yellow>{stacks}스택({items}개) · 경험치 {xp}</yellow>"),
            Map.entry("grave-list-lore-xp-only", "<gold>경험치 {xp} 전용 묘비</gold>"),
            Map.entry("grave-list-lore-protection-owner", "<light_purple>소유자 전용 · 남은 보호 {hours}시간</light_purple>"),
            Map.entry("grave-list-lore-protection-open", "<green>공개</green>"),
            Map.entry("grave-list-lore-usage-info", "<gray>좌클릭: 상세 보기</gray>"),
            Map.entry("grave-list-lore-usage-teleport", "<gray>좌클릭: 이 묘비로 이동 (성공 시 주문서 1장)</gray>"),
            Map.entry("grave-list-button-track", "<aqua>추적</aqua>"),
            Map.entry("grave-list-button-close", "<red>닫기</red>"),
            Map.entry("grave-list-button-refresh", "<yellow>새로고침</yellow>"),
            Map.entry("grave-list-button-back", "<gray>← 뒤로</gray>"),
            Map.entry("grave-detail-title", "<dark_aqua><bold>✝ 묘비 #{id}</bold></dark_aqua> <gray>· 상세</gray>"),
            Map.entry("grave-detail-button-track", "<aqua>추적</aqua>"),
            Map.entry("grave-detail-button-claim", "<green>회수</green>"),
            Map.entry("grave-detail-button-claim-off", "<gray>회수 (반경 {radius}블록 안에서만)</gray>"),
            Map.entry("grave-detail-button-copy", "<white>좌표 복사</white>"),
            Map.entry("grave-detail-button-close", "<red>닫기</red>"),
            Map.entry("grave-detail-lore-back", "<gray>목록으로 돌아갑니다.</gray>"),
            Map.entry("grave-detail-coords", "<gray>묘비 위치: <white>{world} {x}, {y}, {z}</white></gray>"),
            Map.entry("grave-return-success", "<light_purple>묘비로 이동했습니다.</light_purple> <gray>주문서 1장이 소모되었습니다.</gray>"),
            Map.entry("grave-return-fail", "<red>묘비로 이동하지 못했습니다.</red> <gray>주문서는 소모되지 않았습니다.</gray>"),
            Map.entry("grave-return-combat", "<red>전투 중에는 이동할 수 없습니다.</red> <gray>{seconds}초 후 다시 시도하세요.</gray>"),
            Map.entry("grave-return-blocked", "<red>지금은 이동할 수 없습니다.</red> <gray>(탑 참가 중 등)</gray>"),
            Map.entry("grave-return-world-missing", "<red>묘비가 있는 월드를 불러올 수 없습니다.</red>"),
            Map.entry("grave-return-cooldown", "<yellow>잠시 후 다시 시도하세요.</yellow> <gray>({seconds}초)</gray>"),
            Map.entry("grave-return-busy", "<yellow>이동 중입니다…</yellow>"),
            Map.entry("grave-scroll-not-held", "<red>손에 든 묘비 귀환 주문서를 확인하세요.</red> <gray>주문서는 소모되지 않았습니다.</gray>"),
            Map.entry("grave-scroll-name", "<gradient:#64748b:#22d3ee><bold>묘비 귀환 주문서</bold></gradient>"),
            Map.entry("grave-scroll-lore-1", "<gray>우클릭하면 내 묘비 목록을 엽니다.</gray>"),
            Map.entry("grave-scroll-lore-2", "<gray>묘비를 골라 이동에 성공했을 때만 1장이 소모됩니다.</gray>"),
            Map.entry("grave-scroll-lore-3", "<dark_gray>묘비가 없거나 이동에 실패하면 소모되지 않습니다.</dark_gray>"),
            Map.entry("grave-compass-given", "<aqua>묘비를 가리키는 나침반을 받았습니다.</aqua>"),
            Map.entry("grave-compass-inventory-full", "<yellow>인벤토리가 가득 차 묘비 나침반을 지급하지 못했습니다.</yellow>"),
            Map.entry("grave-compass-removed", "<gray>묘비 나침반을 정리했습니다.</gray>"),
            Map.entry("grave-compass-other-world", "<gray>묘비는 {world} {x}, {y}, {z}에 있습니다. (다른 월드)</gray>"),
            Map.entry("grave-track-set", "<aqua>묘비 #{id} 추적을 시작합니다.</aqua> <gray>(남은 {remaining})</gray>"),
            Map.entry("grave-track-off", "<gray>묘비 추적을 해제했습니다.</gray>"),
            Map.entry("grave-track-none", "<gray>추적 중인 묘비가 없습니다.</gray>"),
            Map.entry("grave-track-actionbar", "<red>✝</red> 묘비 #{id} · <yellow>{distance}m</yellow> <gray>(↑{up} ↓{down} · {direction})</gray> · 남은 {remaining}"),
            Map.entry("grave-track-actionbar-other-world", "<gray>묘비는 {world} {x}, {y}, {z} (다른 월드) · 남은 {remaining}</gray>"),
            Map.entry("grave-expired-pending", "<gray>[Grave] 묘비 #{id} 만료 — 대기 보관함으로 옮겼습니다.</gray>"),
            Map.entry("grave-expired-deferred", "<gray>[Grave] 묘비 #{id} 만료 연기 — 대기 보관함이 가득 차 {minutes}분 뒤 다시 시도합니다.</gray>"),
            Map.entry("grave-expired-deleted", "<gray>[Grave] 묘비 #{id} 만료 — 삭제되었습니다.</gray>"),
            Map.entry("grave-join-summary", "<gold>✝</gold> 묘비 {count}개가 기다리고 있어요. 가장 오래된 것 <yellow>{remaining}</yellow>"),
            Map.entry("grave-coexist-disabled", "<red>GravesX가 활성화되어 있어 자체 묘비 생성을 중단합니다.</red> <gray>(이중 생성 방지)</gray>"),
            Map.entry("grave-admin-recovered", "<green>묘비 #{id}를 소유자 대기 보관함으로 복구했습니다.</green> <gray>({stacks}스택)</gray>"),
            Map.entry("grave-admin-discarded", "<green>묘비 #{id}를 폐기 처리했습니다.</green> <gray>(blob은 감사용으로 유지)</gray>"),
            Map.entry("grave-admin-purged", "<green>묘비 #{id} 행을 삭제했습니다.</green>"),
            Map.entry("grave-admin-not-found", "<red>묘비 #{id}를 찾을 수 없거나 격리 상태가 아닙니다.</red>"),
            Map.entry("grave-admin-need-confirm", "<yellow>확인 단계가 필요합니다:</yellow> <white>{command}</white> <gray>— 격리 묘비는 일부 지급 후일 수 있으니 당사자 인벤을 먼저 확인하세요.</gray>"),
            Map.entry("grave-reload-done", "<green>묘비 설정을 다시 불러왔습니다.</green>"),
            Map.entry("attendance-pending-remaining", "<yellow>대기 보관함에 아직 {count}건이 남아 있습니다.</yellow> <gray>/attendance claim 으로 수령하세요.</gray>")
    );

    private final RoyCorePlugin plugin;
    private FileConfiguration config;

    public ConfigManager(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        migrateIfNeeded();
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.config = plugin.getConfig();
    }

    /**
     * 1.5.1 이하의 구버전 config.yml은 자동으로 백업한 뒤 1.5.1 기본 config로 교체합니다.
     * (config-version 1 = 1.0.0 → config-v1.0.0.bak.yml, 2 = 1.1.0 → config-v1.1.0.bak.yml,
     *  3 = 1.2.0 → config-v1.2.0.bak.yml, 4 = 1.2.1 → config-v1.2.1.bak.yml, 5 = 1.2.2 → config-v1.2.2.bak.yml,
     *  6 = 1.3.0 → config-v1.3.0.bak.yml, 7 = 1.4.0 → config-v1.4.0.bak.yml, 8 = 1.4.1 → config-v1.4.1.bak.yml,
     *  9 = 1.4.2 → config-v1.4.2.bak.yml, 10 = 1.5.0 → config-v1.5.0.bak.yml, 11 = 1.6.0 → config-v1.6.0.bak.yml,
     *  12 = 1.7.4 → config-v1.7.4.bak.yml, 13 = 1.7.5 → config-v1.7.5.bak.yml)
     * DB 데이터는 건드리지 않습니다.
     */
    private void migrateIfNeeded() {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration existing = YamlConfiguration.loadConfiguration(file);
        int version = existing.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }
        String backupName = version <= 1 ? "config-v1.0.0.bak.yml"
                : version == 2 ? "config-v1.1.0.bak.yml"
                : version == 3 ? "config-v1.2.0.bak.yml"
                : version == 4 ? "config-v1.2.1.bak.yml"
                : version == 5 ? "config-v1.2.2.bak.yml"
                : version == 6 ? "config-v1.3.0.bak.yml"
                : version == 7 ? "config-v1.4.0.bak.yml"
                : version == 8 ? "config-v1.4.1.bak.yml"
                : version == 9 ? "config-v1.4.2.bak.yml"
                : version == 10 ? "config-v1.5.0.bak.yml"
                : version == 11 ? "config-v1.6.0.bak.yml"
                : version == 12 ? "config-v1.7.4.bak.yml"
                : version == 13 ? "config-v1.7.5.bak.yml"
                : version == 14 ? "config-v1.7.6.bak.yml"
                : version == 15 ? "config-v1.8.0.bak.yml"
                : version == 16 ? "config-v1.8.1.bak.yml"
                : "config-v" + version + ".bak.yml";
        File backup = new File(plugin.getDataFolder(), backupName);
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.saveResource("config.yml", true);
            plugin.getLogger().info("구버전(config-version=" + version + ") config.yml을 " + backup.getName()
                    + "(으)로 백업하고 RoyCore " + plugin.getPluginMeta().getVersion() + " 기본 config.yml을 새로 만들었습니다. "
                    + "이전에 직접 바꾼 설정이 있다면 백업 파일에서 옮겨 주세요. (DB 데이터는 그대로 유지됩니다)");
        } catch (RuntimeException | IOException ex) {
            plugin.getLogger().log(Level.WARNING,
                    "구버전 config.yml 백업/교체에 실패했습니다. 기존 설정 파일을 그대로 사용합니다.", ex);
        }
    }

    public FileConfiguration raw() {
        return config;
    }

    public String getString(String path, String fallback) {
        return config.getString(path, fallback);
    }

    public int getInt(String path, int fallback) {
        return config.getInt(path, fallback);
    }

    public long getLong(String path, long fallback) {
        return config.getLong(path, fallback);
    }

    public double getDouble(String path, double fallback) {
        return config.getDouble(path, fallback);
    }

    public boolean getBoolean(String path, boolean fallback) {
        return config.getBoolean(path, fallback);
    }

    public List<String> getStringList(String path) {
        return config.getStringList(path);
    }

    public Material getMaterial(String path, Material fallback) {
        String raw = config.getString(path);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        Material material = Material.matchMaterial(raw.trim());
        if (material == null) {
            plugin.getLogger().warning("config.yml의 '" + path + "'에 알 수 없는 Material '" + raw + "'이 있습니다. 기본값 " + fallback + " 사용.");
            return fallback;
        }
        return material;
    }

    public Component prefix() {
        return Text.parse(config.getString("messages.prefix", DEFAULT_MESSAGES.get("prefix")));
    }

    /** Returns a message without the prefix (for action bars). */
    public Component rawMsg(String key, Map<String, String> placeholders) {
        String raw = config.getString("messages." + key, DEFAULT_MESSAGES.getOrDefault(key, "<red>[누락된 메시지: " + key + "]</red>"));
        return Text.parse(raw, placeholders == null ? Map.of() : placeholders);
    }

    /** Returns a chat message with the RoyCore prefix. */
    public Component msg(String key, Map<String, String> placeholders) {
        return prefix().append(rawMsg(key, placeholders));
    }

    public void send(CommandSender sender, String key, Map<String, String> placeholders) {
        if (sender != null) {
            sender.sendMessage(msg(key, placeholders == null ? Map.of() : placeholders));
        }
    }
}
