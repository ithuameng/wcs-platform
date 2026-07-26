package com.warehouse.wcs.service.orchestration;

import com.warehouse.wcs.model.DockStrategy;
import com.warehouse.wcs.model.SceneConfig;
import com.warehouse.wcs.service.config.spi.SceneConfigProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * SceneRouter 测试（场景路由核心逻辑，此前 0 测试覆盖）：
 *   - 任务类型允许校验（入库/出库/移库/补空架）
 *   - 直运配置解析（正则 "(A04)" / "(A03,1)"）
 *   - 热力巷道判断、AGV 类型、接驳位策略
 */
class SceneRouterTest {

    private SceneConfigProvider sceneConfigService;
    private SceneRouter sceneRouter;

    @BeforeEach
    void setUp() {
        sceneConfigService = mock(SceneConfigProvider.class);
        sceneRouter = new SceneRouter(sceneConfigService, null);
    }

    // ==================== 任务类型允许校验 ====================

    @Test
    @DisplayName("入库允许=true 时不抛异常")
    void checkInboundAllowed_ok() {
        activeScene(b -> b.inboundEnabled(true));
        sceneRouter.checkInboundAllowed();
    }

    @Test
    @DisplayName("入库允许=false 时抛 IllegalStateException")
    void checkInboundAllowed_disabled() {
        activeScene(b -> b.inboundEnabled(false));
        assertThatThrownBy(() -> sceneRouter.checkInboundAllowed())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("不允许入库");
    }

    @Test
    @DisplayName("出库/移库/补空架 关闭时各自抛异常")
    void checkOthers_disabled() {
        activeScene(b -> b.outboundEnabled(false).moveEnabled(false).replenishEnabled(false));
        assertThatThrownBy(() -> sceneRouter.checkOutboundAllowed())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("不允许出库");
        assertThatThrownBy(() -> sceneRouter.checkMoveAllowed())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("不允许移库");
        assertThatThrownBy(() -> sceneRouter.checkReplenishAllowed())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("不允许补空架");
    }

    // ==================== 直运判断（正则解析） ====================

    @Test
    @DisplayName("全域直运=true → 任何巷道都直运")
    void isDirectAisle_global() {
        activeScene(b -> b.globalDirect(true).directAisles(""));
        assertThat(sceneRouter.isDirectAisle("A01", 5)).isTrue();
        assertThat(sceneRouter.isDirectAisle(null, null)).isTrue();
    }

    @Test
    @DisplayName("直运配置为空 → 非直运")
    void isDirectAisle_emptyConfig() {
        activeScene(b -> b.globalDirect(false).directAisles(""));
        assertThat(sceneRouter.isDirectAisle("A01", 1)).isFalse();
    }

    @Test
    @DisplayName("直运配置 '(A01),(A02,2)' 解析正确")
    void isDirectAisle_parsed() {
        activeScene(b -> b.globalDirect(false).directAisles("(A01),(A02,2)"));
        // A01 空集合 = 全巷道直运
        assertThat(sceneRouter.isDirectAisle("A01", null)).isTrue();
        assertThat(sceneRouter.isDirectAisle("A01", 9)).isTrue();
        // A02 仅排号 2 直运
        assertThat(sceneRouter.isDirectAisle("A02", 2)).isTrue();
        assertThat(sceneRouter.isDirectAisle("A02", 3)).isFalse();
        // 未配置巷道
        assertThat(sceneRouter.isDirectAisle("A03", 2)).isFalse();
    }

    @Test
    @DisplayName("aisleCode 为 null 且非全域直运 → 非直运")
    void isDirectAisle_nullAisle() {
        activeScene(b -> b.globalDirect(false).directAisles("(A01)"));
        assertThat(sceneRouter.isDirectAisle(null, 1)).isFalse();
    }

    // ==================== AGV 类型 / 接驳位 ====================

    @Test
    @DisplayName("AGV 启用开关透传")
    void agvEnabled_flags() {
        activeScene(b -> b.latentEnabled(true).carryEnabled(false));
        assertThat(sceneRouter.isLatentEnabled()).isTrue();
        assertThat(sceneRouter.isCarryEnabled()).isFalse();
    }

    @Test
    @DisplayName("接驳位策略 SKIP / NO_DOCK 透传")
    void dockStrategy_flags() {
        activeScene(b -> b.dockStrategy(DockStrategy.SKIP));
        assertThat(sceneRouter.isSkipDock()).isTrue();
        assertThat(sceneRouter.isNoDock()).isFalse();

        activeScene(b -> b.dockStrategy(DockStrategy.NO_DOCK));
        assertThat(sceneRouter.isNoDock()).isTrue();
        assertThat(sceneRouter.isSkipDock()).isFalse();
    }

    // ==================== 热力巷道 ====================

    @Test
    @DisplayName("热力巷道未启用 → 任何巷道都不是热力巷道")
    void hotAisle_disabled() {
        activeScene(b -> b.hotAisleEnabled(false).highPriorityAisles("A01,A02"));
        assertThat(sceneRouter.isHotAisle("A01")).isFalse();
        assertThat(sceneRouter.isHotAisle(null)).isFalse();
    }

    @Test
    @DisplayName("热力巷道白名单匹配（忽略大小写、去空格）")
    void hotAisle_whitelist() {
        activeScene(b -> b.hotAisleEnabled(true)
                .highPriorityAisles("A01, A02").hotAisleBoostFactor(3));
        assertThat(sceneRouter.isHotAisle("A01")).isTrue();
        assertThat(sceneRouter.isHotAisle("a02")).isTrue(); // 大小写不敏感
        assertThat(sceneRouter.isHotAisle("B99")).isFalse();
        assertThat(sceneRouter.isHotAisle(null)).isFalse();
        assertThat(sceneRouter.getHotAisleBoostFactor()).isEqualTo(3);
        assertThat(sceneRouter.isHotAisleEnabled()).isTrue();
    }

    // ==================== 工具 ====================

    /** 构造一个 SceneConfig 并注册为当前激活场景 */
    private void activeScene(java.util.function.Consumer<SceneConfig.SceneConfigBuilder> custom) {
        SceneConfig.SceneConfigBuilder builder = SceneConfig.builder()
                .sceneCode("TEST").sceneName("测试场景")
                .inboundEnabled(true).outboundEnabled(true)
                .moveEnabled(true).replenishEnabled(true)
                .latentEnabled(true).carryEnabled(true)
                .globalDirect(false).directAisles("")
                .dockStrategy(DockStrategy.NORMAL)
                .hotAisleEnabled(false).highPriorityAisles("")
                .hotAisleBoostFactor(2);
        custom.accept(builder);
        when(sceneConfigService.getActiveScene()).thenReturn(builder.build());
    }
}
