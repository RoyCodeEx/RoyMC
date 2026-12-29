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
     * 1.5.1에서 11로 올림 (출석 상점 고정 NPC /roycore shop setnpc|removenpc|info · shop.npc.* · 상점 OP 무료 구매 메시지, config-version 10 → 11).
     * 1.5.0에서 10으로 올림 (출석 상점 7칸 슬롯 10~16 — tower_ticket 12/30 · tower_revive_ticket 14/20 추가, scroll 11 · golden_apple 15 재배치, 탑 게시판 config·메시지, config-version 9 → 10).
     * 1.4.2에서 9로 올림 (출석 상점 Wave 소환 아이템 도전장의 뿔피리 — 슬롯 13 · 50코인 · action royrpg:wave_horn, config-version 8 → 9).
     * 1.4.1에서 8로 올림 (상점 아이템 중앙 정렬 슬롯 10/12/14/16 + 귀환 주문서 채널링 1.5초, config-version 7 → 8).
     */
    public static final int CURRENT_CONFIG_VERSION = 11;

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
            Map.entry("roycore-help-10", "<yellow>/roycore shop <setnpc|removenpc|info></yellow> <dark_gray>-</dark_gray> <gray>출석 상점 NPC 등록/해제 (OP)</gray>"),
            Map.entry("shop-usage", "<yellow>/roycore shop <setnpc|removenpc|info></yellow>"),
            Map.entry("shop-npc-set", "<green>출석 상점 NPC를 이 위치에 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("shop-npc-removed", "<gray>등록된 출석 상점 NPC를 제거했습니다.</gray>"),
            Map.entry("shop-npc-not-set", "<gray>등록된 출석 상점 NPC가 없습니다.</gray>"),
            Map.entry("shop-npc-save-failed", "<red>출석 상점 NPC 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("shop-npc-info-none", "<gray>등록된 출석 상점 NPC가 없습니다.</gray> <yellow>/roycore shop setnpc</yellow> <gray>(OP)</gray>"),
            Map.entry("shop-npc-info-registered", "<gray>출석 상점 NPC: <white>{npc}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("info-shop-npc", "<gray>상점 NPC: <white>{shopnpc}</white></gray>"),
            Map.entry("shop-npc-sneak-hint", "<yellow>Shift + 우클릭</yellow> <gray>으로 상점을 엽니다</gray>"),
            // ---- 1.6.0 공용 개인 금고 (/roycore vault) ----
            Map.entry("roycore-help-11", "<yellow>/roycore vault <register|unregister|info|cleardisplays></yellow> <dark_gray>-</dark_gray> <gray>공용 개인 금고 등록/해제/목록/유령 표시 정리 (OP)</gray>"),
            Map.entry("vault-usage", "<yellow>/roycore vault <register|unregister|info|cleardisplays></yellow>"),
            Map.entry("vault-register-success", "<green>개인 금고로 등록했습니다.</green> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("vault-register-already", "<yellow>이 블록은 이미 개인 금고로 등록되어 있습니다.</yellow> <gray>({world} {x}, {y}, {z})</gray>"),
            Map.entry("vault-register-no-block", "<red>바라보는 블록이 없습니다. 금고로 등록할 블록을 6블록 이내로 바라보고 실행하세요.</red>"),
            Map.entry("vault-register-failed", "<red>개인 금고 등록 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("vault-unregister-success", "<green>개인 금고 등록을 해제했습니다.</green> <gray>({world} {x}, {y}, {z} · 보관 데이터는 유지)</gray>"),
            Map.entry("vault-unregister-not-registered", "<gray>바라보는 블록은 등록된 개인 금고가 아닙니다.</gray>"),
            Map.entry("vault-unregister-failed", "<red>개인 금고 등록 해제 저장에 실패했습니다. 콘솔 로그를 확인하세요.</red>"),
            Map.entry("vault-info-none", "<gray>등록된 개인 금고가 없습니다.</gray> <yellow>/roycore vault register</yellow> <gray>(OP)</gray>"),
            Map.entry("vault-info-header", "<gradient:#7f5af0:#2cb67d><bold>개인 금고</bold></gradient> <gray>({count}곳)</gray>"),
            Map.entry("vault-info-entry", "<gray>- <white>{world} {x}, {y}, {z}</white> · 등록자 <white>{by}</white></gray>"),
            Map.entry("vault-cleardisplays-result", "<green>개인 금고 표시 엔티티를 정리했습니다.</green> <gray>(유령 {ghost}개 · 중복 {duplicate}개 제거 · 유지 {kept}개)</gray>"),
            Map.entry("vault-cleardisplays-none", "<green>정리할 개인 금고 표시 엔티티가 없습니다.</green> <gray>(유지 {kept}개)</gray>"),
            Map.entry("vault-block-protected", "<red>등록된 개인 금고 블록은 부술 수 없습니다.</red> <gray>(관리자: <white>/roycore vault unregister</white> 후 해제)</gray>"),
            Map.entry("info-vault", "<gray>개인 금고: <white>{vault}</white></gray>"),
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
            Map.entry("attendance-give-success", "<green>{player}에게 출석 코인 {amount}개를 지급했습니다.</green>"),
            Map.entry("attendance-give-received", "<gold>출석 코인 {amount}개를 받았습니다.</gold>"),
            Map.entry("attendance-give-usage", "<yellow>/attendance give [플레이어] [수량]</yellow>"),
            Map.entry("attendance-command-usage", "<yellow>/attendance [calendar|status|shop|withdraw <수량>|claim|give <플레이어> <수량>]</yellow>"),
            Map.entry("attendance-error", "<red>처리 중 오류가 발생했습니다. 콘솔 로그를 확인하세요.</red>")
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
     *  9 = 1.4.2 → config-v1.4.2.bak.yml, 10 = 1.5.0 → config-v1.5.0.bak.yml)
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
                : "config-v" + version + ".bak.yml";
        File backup = new File(plugin.getDataFolder(), backupName);
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.saveResource("config.yml", true);
            plugin.getLogger().info("구버전(config-version=" + version + ") config.yml을 " + backup.getName()
                    + "(으)로 백업하고 RoyCore 1.5.2 기본 config.yml을 새로 만들었습니다. "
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
