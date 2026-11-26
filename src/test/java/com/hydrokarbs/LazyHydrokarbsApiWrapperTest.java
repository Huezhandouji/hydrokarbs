package com.hydrokarbs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.hydrokarbs.api.SessionHandle;
import com.hydrokarbs.api.SessionRecipe;
import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.testkit.FakeWorldPort;
import com.hydrokarbs.testkit.MapTestKit;
import com.hydrokarbs.testkit.OfflineApi;

/**
 * 懒装配网关离线状态机断言(★v1.21 懒加载,2026-11-23;test 源集):
 * 两态一次语义(未装配 → 首触装配;已装配 → 直委托)、launch 首启口径
 * (本次调用是否发起装配)、隐式装配(任意方法首触)、失败上抛与重试、
 * 禁用闸(onDisable 后未装配态拒绝重建)、requireSessions 命令口、横幅随装配迁移。
 *
 * <p>离线装配假件:真 {@link OfflineApi} 基座(委托目标 = 真 HydrokarbsApiImpl,
 * 注册式地图一张——首切实例就位,镜像 HydrokarbsApiMembersTest 基座口径),
 * 装配函数注入计数假件——生产装配(HydrokarbsAssembly.assemble,含 Bukkit 触点)
 * 不入离线测试面(零 Bukkit 静态调用纪律);假 Context 仅填网关实际消费的
 * api/sessions 两分量,其余分量 null(网关不触碰;关停路径归 L0 装配,不在本面)。
 */
class LazyHydrokarbsApiWrapperTest {

    /** 计数装配假件:产出固定 Context;首次可注入失败(failFirst),此后转成功。 */
    private static final class CountingAssembler implements Supplier<HydrokarbsAssembly.Context> {

        final AtomicInteger invocations = new AtomicInteger();
        private HydrokarbsAssembly.Context context;
        /** 非 null → 首次装配抛该异常,后续调用转成功。 */
        RuntimeException failFirst;

        @Override
        public HydrokarbsAssembly.Context get() {
            invocations.incrementAndGet();
            if (failFirst != null) {
                RuntimeException boom = failFirst;
                failFirst = null;                    // 只炸一次:下次触碰重试即成功
                throw boom;
            }
            return context;
        }

        CountingAssembler over(HydrokarbsAssembly.Context context) {
            this.context = context;
            return this;
        }
    }

    /** 网关 + 捕获日志 + OfflineApi 基座三件套(每用例独立,无跨用例状态)。 */
    private static final class Harness {

        final OfflineApi offline;
        final CountingAssembler assembler;
        final LazyHydrokarbsApiWrapper gateway;
        final List<LogRecord> logs = new ArrayList<>();

        Harness(Path mapsDir) {
            offline = new OfflineApi(FakeWorldPort.immediate());
            MapTestKit.registered(offline.maps, mapsDir, "probe_map");   // 首切实例就位(镜像 MembersTest)
            assembler = new CountingAssembler().over(
                    // 假 Context:仅填网关消费的 api/sessions 两分量
                    new HydrokarbsAssembly.Context(null, null, offline.service, null, offline.api));
            Logger logger = Logger.getLogger("lazy-api-test-" + System.nanoTime());
            logger.setUseParentHandlers(false);
            logger.addHandler(new Handler() {
                @Override
                public void publish(LogRecord record) {
                    logs.add(record);
                }

                @Override
                public void flush() {
                }

                @Override
                public void close() {
                }
            });
            gateway = new LazyHydrokarbsApiWrapper(assembler, logger);
        }

        boolean logged(Level level, String fragment) {
            return logs.stream().anyMatch(record -> record.getLevel() == level
                    && String.valueOf(record.getMessage()).contains(fragment));
        }

        /** 目录 id 断言辅助(基座注册式地图恰一张:probe_map)。 */
        List<String> mapIds() {
            return gateway.maps().stream().map(MapInfo::id).toList();
        }
    }

    @TempDir
    Path tempDir;

    // ── launch 显式首启口:一次装配 + 首启口径 ─────────────────────────────

    @Test
    void launchAssemblesExactlyOnceAndReportsFirstLaunch() {
        Harness harness = new Harness(tempDir);

        assertTrue(harness.gateway.launch(), "未装配首启 → true(本次调用发起装配)");
        assertEquals(1, harness.assembler.invocations.get(), "装配恰一次");
        assertSame(harness.offline.api, harness.gateway.assembledContext().api(),
                "装配产物入位(委托目标 = 装配产出公共面)");

        assertFalse(harness.gateway.launch(), "已装配再启 → false(幂等,不重复装配)");
        assertEquals(1, harness.assembler.invocations.get(), "第二次 launch 不再装配");
    }

    @Test
    void freshGatewayIsNotAssembled() {
        Harness harness = new Harness(tempDir);

        assertNull(harness.gateway.assembledContext(), "onEnable 后、首触前 = 未装配(懒加载:启动零装配)");
        assertEquals(0, harness.assembler.invocations.get(), "构造网关不触发装配");
    }

    // ── 隐式装配:任意方法首触同闸 ─────────────────────────────────────────

    @Test
    void firstCallOnAnyMethodAssemblesImplicitlyThenLaunchReportsFalse() {
        Harness harness = new Harness(tempDir);

        assertEquals(List.of("probe_map"), harness.mapIds(), "首触查询走隐式装配并委托(真目录透传)");
        assertEquals(1, harness.assembler.invocations.get(), "查询首触 = 装配点");
        assertEquals(List.of("probe_map"), harness.mapIds(), "再次查询直委托");
        assertEquals(1, harness.assembler.invocations.get(), "已装配不重复装配");

        assertFalse(harness.gateway.launch(), "隐式装配后 launch → false(装配态与显式路径同源)");
    }

    @Test
    void requireSessionsResolvesAssembledServiceAndTriggersAssembly() {
        Harness harness = new Harness(tempDir);

        assertSame(harness.offline.service, harness.gateway.requireSessions(),
                "命令线解析口:首触装配并返回装配产物会话服务");
        assertEquals(1, harness.assembler.invocations.get());
    }

    // ── 委托正确性:到达装配产物实现体 ──────────────────────────────────────

    @Test
    void delegationReachesAssembledImplementation() {
        Harness harness = new Harness(tempDir);
        harness.offline.createSession("s1", OfflineApi.provider(OfflineApi.phase("probe")));

        assertEquals(1, harness.gateway.sessions().size(), "sessions 委托实现体(真服务目录)");
        assertEquals("s1", harness.gateway.session("s1").orElseThrow().sessionId(),
                "session 解析句柄(实现体转换)");
        assertTrue(harness.gateway.session("missing").isEmpty(), "不存在 → empty(同步早失败口径透传)");

        // 控制面委托:createSession 经实现体(工厂直传校验 + api- 前缀 id 生成均住实现体)
        SessionHandle created = harness.gateway.createSession(
                SessionRecipe.of(OfflineApi.provider(OfflineApi.phase("probe2")), "probe_map"));
        assertTrue(created.sessionId().startsWith("api-"), "实现体 id 生成口径(api- 前缀)");
        assertEquals(2, harness.gateway.sessions().size(), "建会话入表(委托链完整)");
    }

    // ── 失败口径:上抛不吞,未装配态保持,下次重试 ───────────────────────────

    @Test
    void assemblyFailurePropagatesAndStateStaysUnassembledUntilRetry() {
        Harness harness = new Harness(tempDir);
        harness.assembler.failFirst = new IllegalStateException("assemble-boom");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> harness.gateway.maps(), "装配失败原样上抛给首触方(响亮,不吞)");
        assertEquals("assemble-boom", thrown.getMessage());
        assertEquals(1, harness.assembler.invocations.get(), "失败也计入装配尝试");

        assertTrue(harness.gateway.launch(), "失败后装配态保持未完成 → 再启仍算首启 true");
        assertEquals(2, harness.assembler.invocations.get(), "下次触碰重试装配");
        assertEquals(List.of("probe_map"), harness.mapIds(), "重试成功后直委托");
    }

    // ── 禁用闸:onDisable 后未装配态拒绝重建;已装配态照常委托 ───────────────

    @Test
    void disabledBeforeAssemblyRefusesAnyTouchLoudly() {
        Harness harness = new Harness(tempDir);
        harness.gateway.markDisabled();

        assertThrows(IllegalStateException.class, () -> harness.gateway.maps(),
                "已禁用且未装配 → 查询拒绝(不在已禁用插件上重建装配)");
        assertThrows(IllegalStateException.class, () -> harness.gateway.launch(),
                "已禁用且未装配 → launch 拒绝(无法装配,false 反而是谎报)");
        assertThrows(IllegalStateException.class, () -> harness.gateway.requireSessions(),
                "命令线同闸拒绝");
        assertEquals(0, harness.assembler.invocations.get(), "拒绝 ≠ 装配(零尝试)");
    }

    @Test
    void disabledAfterAssemblyStillDelegates() {
        Harness harness = new Harness(tempDir);
        assertTrue(harness.gateway.launch());
        harness.gateway.markDisabled();

        assertEquals(List.of("probe_map"), harness.mapIds(),
                "已装配态的迟到调用照常委托(与急装世界同款悬挂口径,不劣化)");
    }

    // ── 横幅契约:「看到横幅 = 装配完成」随懒装配迁移至网关 ────────────────────

    @Test
    void bannerPrintsOnAssemblyNotOnConstruction() {
        Harness harness = new Harness(tempDir);
        assertTrue(harness.logs.isEmpty(), "构造/onEnable 位不输出横幅(未装配)");

        harness.gateway.launch();

        assertTrue(harness.logged(Level.INFO, "M I N I G A M E"),
                "装配成功输出启动横幅(契约随懒装配迁移:横幅 = 装配完成)");
        assertTrue(harness.logged(Level.INFO, "will start assembly now"), "装配日志行在场(首触检测行)");
    }
}
