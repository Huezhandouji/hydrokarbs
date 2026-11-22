package com.hydrokarbs.api;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.EngineTicker;
import com.hydrokarbs.engine.component.ComponentDependencyException;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.event.SessionEvent;
import com.hydrokarbs.engine.event.SessionEventBus;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.port.EngineServices;
import com.hydrokarbs.engine.port.PlatformPort;
import com.hydrokarbs.engine.port.SessionServices;
import com.hydrokarbs.engine.port.WorldHandle;
import com.hydrokarbs.engine.port.WorldPort;
import com.hydrokarbs.engine.session.DissolveReason;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionPolicy;
import com.hydrokarbs.engine.session.SessionServiceImpl;
import com.hydrokarbs.engine.session.SessionState;
import com.hydrokarbs.engine.session.SwitchResult;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.map.MapRegistry;
import com.hydrokarbs.testkit.FakeWorldPort;
import com.hydrokarbs.testkit.MapTestKit;
import com.hydrokarbs.testkit.OfflineAssembly;
import com.hydrokarbs.testkit.SessionProbeComponent;

/**
 * ★74 行为侧:句柄运行期附着端到端(★v1.19/37 号 §5;ADR-0025;D8~D12;离线)——
 * {@code SessionHandle#addSessionComponent}(单件/主线程同步/响亮抛/只进不出)对真
 * 会话服务的八用例检验面:
 * <ol>
 *   <li>happy path:附着同步落地(awake/start 跑完才返回)→ 查找口即刻可见、事件
 *       派发达、tick 派发自下一拍起参与(R2:「下一拍」双断言——本轮快照不受扰动、
 *       下一拍起 update 到达);</li>
 *   <li>撞 id 拒:同供给面类型再附 → 第二次 {@code IllegalStateException}、零落地,
 *       第一件仍存活照常派发;</li>
 *   <li>缺必需依赖拒(预检②,{@code ComponentDependencyException});有序链:
 *       先附 A 再附 requires(A) 的 B → 成功,反序 → B 拒(依赖解析时点 = 各自
 *       进入时点,D12-①/④);</li>
 *   <li>后附着件供给既有件的可选依赖 → 既有件运行期自查可见(现取不缓存,14.27;
 *       D12-③);</li>
 *   <li>窗口守卫真值表(D10):ENDING/SWITCHING/DISSOLVING/切换排队中/会话已消亡
 *       → 拒且点名(已裁决:ENDING 不放行);</li>
 *   <li>行为性失败:start 抛 → 该件隔离({@code SessionComponentQuarantined} 照发)、
 *       会话不解散(D9 运行期侧,与预检响亮不可混淆);</li>
 *   <li>dissolve:附着件(绑定表尾)先于创建期件逆序 stop(D11),其登记资源随
 *       dissolve 统一回收;</li>
 *   <li>造件失败(结构性,落地序列内;D9):工厂 create 抛/返 null/id 不符三态 →
 *       原样响亮上抛、零落地——无占位残留、id 不烧毁(同 id 换好工厂重试即成),
 *       会话不解散;与 ⑥ 行为性隔离不可混淆(件从未存在:不隔离、不发事件)。</li>
 * </ol>
 *
 * <p><b>装配基座</b>:真 {@link SessionServiceImpl} + 真 {@link HydrokarbsApiImpl}
 * (v1.19 四参构造,无贡献收录表)自足装配(镜像 {@code OfflineApi} 惯例——本类不
 * 依赖该基座,v1.19 窗口并行迁移期间冻结面暂红不波及本类);世界口/平台口按用例注入
 * ({@code FakeWorldPort} 复用,窗口守卫用 {@link GatedWorldPort}、回收断言用
 * {@link RecordingPlatform} 自建 stub)。{@code Plugin} 位传 null;零 Bukkit 静态调用。
 */
class SessionHandleAttachTest {

    /** 初始模式假工厂(★v1.18/36号 ADR-0024:工厂直传;build 恒返同一预造模式)。 */
    private static final MatchPhaseProvider PROBE_PROVIDER = () -> phase("probe_mode");
    /** 窗口守卫用例的第二模式(切换排队的挂起源;同一张注册图上切换)。 */
    private static final MatchPhaseProvider SECOND_PROVIDER = () -> phase("second_mode");

    /** 最小模式(人数窗 0~100,空名册可切;镜像 OfflineApi.phase 惯例;★v1.20:模式侧地图标签装配口随词料退场删除)。 */
    private static MatchPhase phase(String id) {
        return new MatchPhase.Builder(id)
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 0, 100).build())
                .build();
    }

    // ── 用例 1:happy path——同步落地、查找口可见、派发自下一拍起 ──────────

    @Test
    void attachLandsSynchronouslyAndJoinsLookupAndDispatch() {
        List<String> log = new ArrayList<>();
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        handle.addSessionComponent(new SessionProbeComponent.Spec(log));   // 主线程同步

        assertTrue(log.contains("SessionProbeComponent:awake")
                        && log.contains("SessionProbeComponent:start"),
                "附着同步落地(awake/start 当场跑完才返回,D8-②): " + log);
        SessionProbeComponent attached = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(attached, "svc.components 查找口即刻可见(get 按供给面类型)");
        assertTrue(session.sessionComponents().byId("SessionProbeComponent").isPresent(),
                "byId 查找口即刻可见(组件 id = 供给面类型简单名,单一落点 deriveComponentId)");

        // 事件派发:附着件在场,总线发布即达(声明序桥接既有,无需新订阅面)
        session.events().publish(SessionEvent.MemberJoined.of(session.id(), UUID.randomUUID()));
        assertTrue(log.contains("SessionProbeComponent:onEvent:MemberJoined"),
                "附着件收事件派发: " + log);

        // tick 派发:落地后、下一拍前无 update 到达(R2)
        assertEquals(0, attached.updates(), "附着落地后、下一拍前无 update 到达(★74-R2)");
        rig.ticker.tickAll();
        assertEquals(1, attached.updates(), "下一拍起参与 update 派发");
    }

    /**
     * 用例 1 的「下一拍」精确语义(★74-R2):本轮进行中的派发遍历不受扰动——
     * 派发钩内附着,附着件 awake/start 当场跑完,但 update 自下一拍起才参与
     * ({@code liveInstances} 快照语义,主线程单点无中间态泄漏)。
     */
    @Test
    void attachDuringDispatchRoundJoinsOnlyFromNextRound() {
        List<String> log = new ArrayList<>();
        AtomicReference<SessionHandle> handleRef = new AtomicReference<>();
        AtomicBoolean arm = new AtomicBoolean(false);
        SessionProbeComponent.Spec probeSpec = new SessionProbeComponent.Spec(log)
                .onUpdate(probe -> {
                    if (arm.compareAndSet(true, false)) {
                        handleRef.get().addSessionComponent(new MarkerComponent.Spec(log));
                    }
                });
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession(probeSpec);   // 建会话两拍内 arm=false:不附着
        handleRef.set(handle);

        arm.set(true);
        rig.ticker.tickAll();          // 本轮:probe.update 内附着 Marker → 快照不含新件

        assertTrue(log.contains("MarkerComponent:awake") && log.contains("MarkerComponent:start"),
                "附着同步生效(awake/start 当场跑完): " + log);
        assertEquals(0, log.stream().filter(line -> line.equals("MarkerComponent:update")).count(),
                "本轮派发快照不含附着件(遍历期间再注册不破坏本轮,D11-③)");
        assertNotNull(rig.session(handle).sessionComponents().get(MarkerComponent.class),
                "查找口已可见(落地即入表)——派发面下一拍起才参与");

        rig.ticker.tickAll();          // 下一拍
        assertEquals(1, log.stream().filter(line -> line.equals("MarkerComponent:update")).count(),
                "自下一拍起参与 update 派发");
    }

    // ── 用例 2:撞 id 拒(预检①,零落地;第一件存活) ─────────────────────

    @Test
    void duplicateAttachedIdIsRejectedAndFirstInstanceSurvives() {
        List<String> firstLog = new ArrayList<>();
        List<String> secondLog = new ArrayList<>();
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        handle.addSessionComponent(new SessionProbeComponent.Spec(firstLog));
        SessionProbeComponent first = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(first, "前置:第一件已附着");

        // 同供给面类型(= 同推导组件 id)第二件 → 撞 id 响亮拒(与 bind 同口径)
        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(new SessionProbeComponent.Spec(secondLog)),
                "撞 id 拒(同 spec 附两次 → 同推导 id)");
        assertTrue(rejected.getMessage().contains("重复绑定同 id"), "点名冲突: " + rejected.getMessage());
        assertTrue(rejected.getMessage().contains("SessionProbeComponent"), "点名组件 id");
        assertTrue(secondLog.isEmpty(), "失败零落地(第二件未 awake/start)");

        assertSame(first, session.sessionComponents().get(SessionProbeComponent.class), "第一件仍在表");
        int updatesBefore = first.updates();
        rig.ticker.tickAll();
        assertEquals(updatesBefore + 1, first.updates(), "第一件存活:照常参与派发");
        assertFalse(firstLog.contains("SessionProbeComponent:stop"), "第一件未被停用");
    }

    // ── 用例 3:缺必需依赖拒;有序链正反序(依赖解析时点 = 各自进入时点) ──

    @Test
    void requiredDependenciesResolveAtEachEntryTime() {
        List<String> log = new ArrayList<>();
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        // 反序:先附 requires(Anchor) 的 Chained → 预检②拒(必需依赖只对照当前既有绑定,
        // isProvidedByOther「自己不算自己」;D12-④:先附着件不可能必需依赖后附着件)
        ComponentDependencyException missing = assertThrows(ComponentDependencyException.class,
                () -> handle.addSessionComponent(ChainedComponent.requiringAnchor(log)),
                "缺必需依赖拒(反序:供给者不在表)");
        assertTrue(missing.getMessage().contains("缺必需依赖"), "点名: " + missing.getMessage());
        assertTrue(missing.getMessage().contains("AnchorComponent"), "点名缺失类型");
        assertTrue(session.sessionComponents().byId("ChainedComponent").isEmpty(), "拒附零落地");

        // 正序:先附 A 再附 requires(A) 的 B → 双双成功(D12-①:各自进入时点解析)
        assertDoesNotThrow(() -> handle.addSessionComponent(AnchorComponent.spec(log)));
        assertDoesNotThrow(() -> handle.addSessionComponent(ChainedComponent.requiringAnchor(log)),
                "Anchor 在表后,requires(Anchor) 过闸");

        rig.ticker.tickAll();
        assertTrue(log.contains("AnchorComponent:update") && log.contains("ChainedComponent:update"),
                "两件均存活派发: " + log);
    }

    // ── 用例 4:后附着件供给既有件的可选依赖(D12-③;14.27 现取不缓存) ────

    @Test
    void lateAttachmentSuppliesExistingComponentsOptionalDependency() {
        List<String> log = new ArrayList<>();
        List<Boolean> optionalSeen = new ArrayList<>();
        Rig rig = new Rig();
        // 既有件:创建期配方装配,声明可选依赖(缺席不报错、运行期自查)
        SessionComponent.Specification<?> consumer = new SessionProbeComponent.Spec(log)
                .onUpdate(probe -> optionalSeen.add(probe.sibling(ProviderComponent.class) != null))
                .requiresOptional(ProviderComponent.class);
        SessionHandle handle = rig.createSession(consumer);
        Session session = rig.session(handle);
        assertEquals(List.of(Boolean.FALSE, Boolean.FALSE), optionalSeen,
                "基线:建会话两拍内可选依赖缺席(缺席不报错,会话照常装配)");

        // 后附着件供给既有件的可选依赖:从「缺席」变「在场」,零新增机制
        assertDoesNotThrow(() -> handle.addSessionComponent(new ProviderComponent.Spec(log)));
        rig.ticker.tickAll();
        assertEquals(List.of(Boolean.FALSE, Boolean.FALSE, Boolean.TRUE), optionalSeen,
                "既有件运行期自查可见(现取不缓存):后附着即从缺席变在场");
        assertTrue(session.sessionComponents().byId("ProviderComponent").isPresent(), "后附着件在表");
    }

    // ── 用例 5:窗口守卫真值表(D10:仅 RUNNING 且无挂起切换放行) ──────────

    @Test
    void attachRejectedWhileEnding() {
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        // 引擎公开结束收口(§12.2 requestEnd 落点):RUNNING → ENDING
        session.instanceEnded(session.currentInstance().orElseThrow(), EndResult.nowhere());
        assertEquals(SessionState.ENDING, session.state(), "前置:已入 ENDING");

        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(new SessionProbeComponent.Spec(new ArrayList<>())),
                "ENDING 拒附(已裁决:ENDING 不放行——附着件会错过新实例诞生)");
        assertTrue(rejected.getMessage().contains("ENDING"), "点名当前状态: " + rejected.getMessage());
        assertTrue(rejected.getMessage().contains("拒绝运行期附着"), "拒附口径");
        assertTrue(session.sessionComponents().byId("SessionProbeComponent").isEmpty(), "拒附零落地");
    }

    @Test
    void attachRejectedWhileSwitchQueuedAndWhileSwitching() {
        GatedWorldPort worlds = new GatedWorldPort();
        Rig rig = new Rig(worlds, new OfflineAssembly.FakePlatform());
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        // 切换排队:同步段过闸、世界准备在途(挂起计划已挂;状态面仍 RUNNING)
        CompletableFuture<SwitchResult> pending = handle.switchPhase(
                new MatchPhaseSelection(SECOND_PROVIDER, Optional.empty(), true), Handoff.empty());
        assertFalse(pending.isDone(), "世界准备在途:切换未完结(排队中)");
        assertEquals(SessionState.RUNNING, session.state(), "排队中状态面仍 RUNNING(占位计划不迁状态)");

        IllegalStateException queued = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(new SessionProbeComponent.Spec(new ArrayList<>())),
                "切换排队中拒附(pendingSwitch 非空)");
        assertTrue(queued.getMessage().contains("有切换排队"), "点名排队: " + queued.getMessage());
        assertTrue(session.sessionComponents().byId("SessionProbeComponent").isEmpty(), "拒附零落地");

        worlds.openGate();     // 世界就绪(主线程执行器直通 → 内联)→ SWITCHING
        assertEquals(SessionState.SWITCHING, session.state(), "前置:已入 SWITCHING(实例交接中)");

        IllegalStateException switching = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(new SessionProbeComponent.Spec(new ArrayList<>())),
                "SWITCHING 拒附(实例正在交接)");
        assertTrue(switching.getMessage().contains("SWITCHING"), "点名当前状态: " + switching.getMessage());
        assertTrue(session.sessionComponents().byId("SessionProbeComponent").isEmpty(), "拒附零落地");
        assertFalse(pending.isDone(), "切换在途不受拒附扰动");
    }

    @Test
    void attachRejectedWhileDissolving() {
        List<IllegalStateException> rejections = new ArrayList<>();
        AtomicReference<SessionHandle> handleRef = new AtomicReference<>();
        Runnable attachAttempt = () -> {
            try {
                handleRef.get().addSessionComponent(new SessionProbeComponent.Spec(new ArrayList<>()));
            } catch (IllegalStateException rejected) {
                rejections.add(rejected);
            }
        };
        Rig rig = new Rig();
        // 解散窗观察件:dissolve 的 stopAll 逆序 stop 钩内尝试附着(消亡摘除之前的观测点)
        SessionHandle handle = rig.createSession(new DissolveWindowComponent.Spec(attachAttempt));
        handleRef.set(handle);

        rig.service.dissolve(new SessionId(handle.sessionId()), DissolveReason.ADMIN);

        assertEquals(1, rejections.size(), "解散窗内附着被拒恰一次");
        assertTrue(rejections.get(0).getMessage().contains("DISSOLVING"),
                "点名当前状态(D10;DISSOLVING 是终态无出边): " + rejections.get(0).getMessage());
        assertTrue(rejections.get(0).getMessage().contains("拒绝运行期附着"), "拒附口径");
    }

    @Test
    void attachOnDissolvedSessionFailsAtResolutionPoint() {
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        rig.service.dissolve(new SessionId(handle.sessionId()), DissolveReason.ADMIN);   // 句柄在手后会话消亡

        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(new SessionProbeComponent.Spec(new ArrayList<>())),
                "会话已消亡 → 解析点同步早失败(33 号句柄失效语义同族)");
        assertTrue(rejected.getMessage().contains("会话不存在"), "点名消亡: " + rejected.getMessage());
        assertTrue(rejected.getMessage().contains(handle.sessionId()), "点名会话 id");
        assertTrue(rejected.getMessage().contains("已消亡"), "已消亡口径: " + rejected.getMessage());
    }

    // ── 用例 6:行为性失败(D9 运行期侧——隔离单件、会话不解散) ────────────

    @Test
    void startThrowingAttachmentIsQuarantinedAndSessionSurvives() {
        List<String> log = new ArrayList<>();
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);
        List<SessionEvent> events = new ArrayList<>();
        session.events().subscribe(SessionEvent.class, events::add);

        // 行为性失败:调用方零异常(与预检响亮不可混淆;隔离在框架内承接)
        assertDoesNotThrow(() -> handle.addSessionComponent(
                new SessionProbeComponent.Spec(log).failOnStart("attach-start-boom")));

        SessionProbeComponent attached = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(attached, "件已落地(行为性失败发生在落地之后)");
        assertTrue(session.sessionComponents().isQuarantined(attached), "该件隔离(D9)");
        assertEquals(SessionState.RUNNING, session.state(), "会话不解散(D9)");

        // 隔离事件照发(★74 检验面),组件 id 与原因透传
        SessionEvent.SessionComponentQuarantined quarantined = events.stream()
                .filter(SessionEvent.SessionComponentQuarantined.class::isInstance)
                .map(SessionEvent.SessionComponentQuarantined.class::cast)
                .findFirst().orElseThrow();
        assertEquals("SessionProbeComponent", quarantined.componentId());
        assertTrue(quarantined.reason().contains("attach-start-boom"), "原因透传: " + quarantined.reason());

        // 隔离即终态:stop 已随隔离调用(与 start 对称),此后不再派发、不复活
        assertTrue(log.contains("SessionProbeComponent:stop"), "隔离 safeStop 与 start 严格对称: " + log);
        int updates = attached.updates();
        rig.ticker.tickAll();
        assertEquals(updates, attached.updates(), "已隔离件不再参与派发(隔离不复活,D11-②)");

        // 会话照常:后续附着仍被受理
        assertDoesNotThrow(() -> handle.addSessionComponent(AnchorComponent.spec(new ArrayList<>())),
                "会话存活,后续附着照常受理");
        assertTrue(session.sessionComponents().byId("AnchorComponent").isPresent());
    }

    // ── 用例 7:dissolve 逆序对称 + 附着件登记资源统一回收(D11) ────────────

    @Test
    void dissolveStopsAttachedFirstAndReclaimsItsRegisteredResources() {
        List<String> log = new ArrayList<>();
        RecordingPlatform platform = new RecordingPlatform();
        Rig rig = new Rig(FakeWorldPort.immediate(), platform);
        SessionHandle handle = rig.createSession(
                new SessionProbeComponent.Spec(log),      // 创建期件(声明序一)
                new MarkerComponent.Spec(log));           // 创建期件(声明序二)
        Session session = rig.session(handle);

        handle.addSessionComponent(AnchorComponent.withLater(log));   // 附着件(表尾;start 期登记 later 句柄)
        assertEquals(List.of("SessionProbeComponent", "MarkerComponent", "AnchorComponent"),
                session.sessionComponents().boundIds(),
                "调用序 = 声明序 = 装配序:附着件追加绑定表尾部(14.30 的运行期延伸,D8-④)");
        assertTrue(log.contains("AnchorComponent:start"), "附着同步生效");
        assertTrue(platform.laterClosed.isEmpty(), "回收前:later 句柄在册未回收");

        rig.service.dissolve(new SessionId(handle.sessionId()), DissolveReason.ADMIN);

        assertEquals(List.of("AnchorComponent:stop", "MarkerComponent:stop", "SessionProbeComponent:stop"),
                log.stream().filter(line -> line.endsWith(":stop")).toList(),
                "dissolve 逆序 stop:附着件(绑定表尾)最先停,创建期件按声明序镜像随后(D11)");
        assertEquals(List.of(Boolean.TRUE), platform.laterClosed,
                "附着件登记的 later 句柄随 dissolve 统一回收(D11-①:与创建期件同链无差)");
        assertFalse(log.stream().anyMatch(line -> line.endsWith(":later-fired")), "已回收任务不再执行");
    }

    // ── 用例 8:造件失败零落地(D9 结构性失败——响亮上抛、id 不烧毁) ────────

    /**
     * 造件失败三态(结构性,落地序列内):工厂 {@code create} 抛 / 返 null / id 不符 →
     * 各自原样响亮上抛、零落地(无占位残留、id 不烧毁)——同推导 id 换好工厂重试
     * 即成,会话不解散。★37号 §1-D9「一次走完、不存在『半落地』可见态」的结构性侧:
     * 与 ⑥ 行为性失败(落地后隔离)语义不可混淆——造件失败时组件从未存在,
     * 既不隔离、也无事件;回归位 = 修复前三态均残留占位绑定 → 同 id 重试被
     * 误报「重复绑定同 id」。
     */
    @Test
    void factoryCreateFailuresAllLeaveZeroLandingAndIdReusable() {
        List<String> log = new ArrayList<>();
        Rig rig = new Rig();
        SessionHandle handle = rig.createSession();
        Session session = rig.session(handle);

        // 造件抛:原样响亮上抛(不隔离、不发事件——件从未存在)
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(BoomComponent.failing(log)),
                "造件抛:原样响亮上抛(结构性失败,调用方可捕获)");
        assertTrue(thrown.getMessage().contains("attach-factory-boom"),
                "工厂异常原样透传(不包装): " + thrown.getMessage());

        // 造件返 null:响亮上抛(null 查同 createAll 口径)
        assertThrows(NullPointerException.class,
                () -> handle.addSessionComponent(BoomComponent.returningNull(log)),
                "造件返 null:响亮上抛(null 查同 createAll 口径)");

        // 造件 id 不符:响亮上抛点名(id 一致性查同 createAll 口径)
        IllegalStateException mismatched = assertThrows(IllegalStateException.class,
                () -> handle.addSessionComponent(BoomComponent.withWrongId(log)),
                "造件 id 不符:响亮上抛(id 一致性查同 createAll 口径)");
        assertTrue(mismatched.getMessage().contains("id 与绑定不符"), "点名不符: " + mismatched.getMessage());

        assertTrue(log.isEmpty(), "三态失败零落地(未 awake/start,半装配态不可见)");
        assertTrue(session.sessionComponents().byId("BoomComponent").isEmpty(),
                "byId 查无(id 未烧毁:无占位残留)");
        assertFalse(session.sessionComponents().boundIds().contains("BoomComponent"),
                "绑定表无占位残留(无半落地可见态,D9)");

        // 同推导 id 换好工厂重试即成(回归位:修复前被残留占位误报「重复绑定同 id」)
        assertDoesNotThrow(() -> handle.addSessionComponent(BoomComponent.working(log)),
                "id 不烧毁:同推导 id 重试过闸");
        assertTrue(log.contains("BoomComponent:awake") && log.contains("BoomComponent:start"),
                "重试件同步落地(awake/start 当场跑完): " + log);
        assertTrue(session.sessionComponents().byId("BoomComponent").isPresent(),
                "重试件查找口即刻可见");

        // 会话照常存活派发(下一拍起参与,同用例 1 的 R2 口径)
        assertEquals(SessionState.RUNNING, session.state(), "会话不解散(D9 结构性侧)");
        rig.ticker.tickAll();
        assertTrue(log.contains("BoomComponent:update"), "重试件自下一拍参与派发");
    }

    // ── 装配基座(自足 rig;镜像 OfflineApi 的 v1.19 形态) ─────────────────

    /**
     * 离线装配基座:真会话服务 + 真 {@link HydrokarbsApiImpl}(四参 v1.19 形态,无贡献
     * 收录表)——镜像 {@code OfflineApi} 装配惯例(假世界口/直通主线程/镜像挂接/两拍
     * 驱动/回退 null = 结束即散);v1.19 窗口并行迁移期间该 testkit 基座暂红,本类
     * 自足不依赖(★74 检验面在窗口内可独立运行)。
     */
    private static final class Rig {

        final MapRegistry maps = new MapRegistry();
        final SessionEventBus globalEvents = new SessionEventBus();
        /** 服务日志捕获(WARN/SEVERE 断言面;镜像 OfflineApi 装配惯例)。 */
        final List<LogRecord> logs = new ArrayList<>();
        final SessionServiceImpl service;
        final EngineTicker ticker;
        final HydrokarbsApiImpl api;

        Rig() {
            this(FakeWorldPort.immediate(), new OfflineAssembly.FakePlatform());
        }

        Rig(WorldPort worlds, PlatformPort platform) {
            Logger logger = Logger.getLogger("attach-rig-" + System.nanoTime());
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
            // 注册式地图一张(让首切实例就位;★v1.8 无模板根,造数走 MapTestKit;★v1.20 无标签参)
            MapTestKit.registered(maps, MapTestKit.newMapsDir(), "probe_map");
            service = new SessionServiceImpl.Builder()
                    .worlds(worlds)
                    .maps(maps)
                    .policy(SessionPolicy.defaults(SessionPolicy.Topology.ARENA))
                    .fallbackPhase(null)                            // 无回退(结束即散,31 号空串语义的等价物)
                    .engineServices(new EngineServices(platform))
                    .mainExecutor(Runnable::run)                    // 直通:切换完成点内联
                    .sessionEventMirror(globalEvents::publish)      // 全局汇聚镜像(7.5 决策 12)
                    .logger(logger)
                    .build();
            ticker = new EngineTicker(null, service);              // Plugin 位传 null:不 start,直调驱动
            api = new HydrokarbsApiImpl(service, maps, globalEvents, Runnable::run);
        }

        /** 建会话并推进到首切实例就位(两拍驱动,镜像 OfflineApi.createSession 惯例)。 */
        SessionHandle createSession(SessionComponent.Specification<?>... extraComponents) {
            SessionHandle handle = api.createSession(new SessionRecipe(
                    PROBE_PROVIDER, Optional.empty(), List.of(), List.of(extraComponents)));
            ticker.tickAll();
            ticker.tickAll();
            assertTrue(session(handle).state() == SessionState.RUNNING
                            || session(handle).state() == SessionState.ENDING,
                    "会话建后应回常态(初始模式可装配时),实际 " + session(handle).state());
            return handle;
        }

        /** 句柄 → 会话(现取;断言面直接观测注册表与状态机查询口)。 */
        Session session(SessionHandle handle) {
            return service.session(new SessionId(handle.sessionId())).orElseThrow();
        }
    }

    /**
     * 可控世界口 stub(窗口守卫用例自建):首切实例即时就位(基座两拍驱动依赖它),
     * 其后 acquire 挂起等手动放行——制造「切换排队中(RUNNING 且挂起计划在途)」与
     * 「SWITCHING(世界就绪、B 段未执行)」两个可观测窗口。
     */
    private static final class GatedWorldPort implements WorldPort {

        private int acquires;
        private CompletableFuture<WorldHandle> gate;
        private MapDefinition pendingMap;

        @Override
        public CompletableFuture<WorldHandle> acquire(MapDefinition map, SessionId forSession) {
            acquires++;
            if (acquires == 1) {     // 首切:即时成功
                return CompletableFuture.completedFuture(new WorldHandle(
                        FakeWorldPort.proxyWorld(), map.id() + "-copy", map, map.resetStrategy()));
            }
            pendingMap = map;        // 第二次起:挂起等放行
            gate = new CompletableFuture<>();
            return gate;
        }

        /** 放行挂起的世界准备(完成回调经主线程执行器内联 → 会话入 SWITCHING)。 */
        void openGate() {
            gate.complete(new WorldHandle(FakeWorldPort.proxyWorld(),
                    pendingMap.id() + "-gated", pendingMap, pendingMap.resetStrategy()));
        }

        @Override
        public CompletableFuture<Void> release(WorldHandle handle) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> discardSession(SessionId session) {
            return CompletableFuture.completedFuture(null);
        }
    }

    /**
     * later 句柄回收记录台(用例 7 自建;镜像 SessionComponentLifecycleTest 本地
     * PlatformPort 惯例):不执行任务、close 记数——回收断言的可观测面。
     */
    private static final class RecordingPlatform implements PlatformPort {

        final List<Boolean> laterClosed = new ArrayList<>();

        @Override
        public Logger logger() {
            return Logger.getLogger("attach-test-platform");
        }

        @Override
        public org.bukkit.plugin.Plugin plugin() {   // Bukkit 位置:纯签名,返回 null
            return null;
        }

        @Override
        public AutoCloseable scheduleOnce(long delayTicks, Runnable task) {
            return () -> laterClosed.add(Boolean.TRUE);   // 取消语义:close 即记数
        }
    }

    // ── 本地组件件(声明序记录;distinct 供给面类型 → distinct 推导 id) ─────

    /** 声明序标记件(钩子记录;派发面断言的度量衡)。 */
    static final class MarkerComponent extends SessionComponent {

        private final List<String> log;

        private MarkerComponent(String id, SessionServices svc, List<String> log) {
            super(id, svc);
            this.log = log;
        }

        @Override
        public void awake() {
            log.add(id() + ":awake");
        }

        @Override
        public void start() {
            log.add(id() + ":start");
        }

        @Override
        public void update() {
            log.add(id() + ":update");
        }

        @Override
        public void stop() {
            log.add(id() + ":stop");
        }

        static final class Spec extends SessionComponent.Specification<MarkerComponent> {

            private final List<String> log;

            Spec(List<String> log) {
                super("attach-marker");
                this.log = log;
            }

            @Override
            public MarkerComponent create(String id, SessionServices svc) {
                return new MarkerComponent(id, svc, log);
            }
        }
    }

    /** 供给件(依赖链的 A;可选 start 期登记 later 句柄——回收断言的观测面)。 */
    static final class AnchorComponent extends SessionComponent {

        private final List<String> log;
        private final int laterDelayTicks;    // 0 = 不登记

        private AnchorComponent(String id, SessionServices svc, List<String> log, int laterDelayTicks) {
            super(id, svc);
            this.log = log;
            this.laterDelayTicks = laterDelayTicks;
        }

        static Spec spec(List<String> log) {
            return new Spec(log, 0);
        }

        /** start 期登记 later 句柄(随 dissolve 统一回收的登记资源)。 */
        static Spec withLater(List<String> log) {
            return new Spec(log, 3);
        }

        @Override
        public void awake() {
            log.add(id() + ":awake");
        }

        @Override
        public void start() {
            log.add(id() + ":start");
            if (laterDelayTicks > 0) {
                svc().self().later(laterDelayTicks, () -> log.add(id() + ":later-fired"));
            }
        }

        @Override
        public void update() {
            log.add(id() + ":update");
        }

        @Override
        public void stop() {
            log.add(id() + ":stop");
        }

        static final class Spec extends SessionComponent.Specification<AnchorComponent> {

            private final List<String> log;
            private final int laterDelayTicks;

            Spec(List<String> log, int laterDelayTicks) {
                super("attach-anchor");
                this.log = log;
                this.laterDelayTicks = laterDelayTicks;
            }

            @Override
            public AnchorComponent create(String id, SessionServices svc) {
                return new AnchorComponent(id, svc, log, laterDelayTicks);
            }
        }
    }

    /** 有序链的 B:声明必需依赖 {@link AnchorComponent}(反序拒/正序成的时点断言件)。 */
    static final class ChainedComponent extends SessionComponent {

        private final List<String> log;

        private ChainedComponent(String id, SessionServices svc, List<String> log) {
            super(id, svc);
            this.log = log;
        }

        /** requires(AnchorComponent) 的描述符(必需依赖声明)。 */
        static SessionComponent.Specification<ChainedComponent> requiringAnchor(List<String> log) {
            return new Spec(log).requires(AnchorComponent.class);
        }

        @Override
        public void awake() {
            log.add(id() + ":awake");
        }

        @Override
        public void start() {
            log.add(id() + ":start");
        }

        @Override
        public void update() {
            log.add(id() + ":update");
        }

        @Override
        public void stop() {
            log.add(id() + ":stop");
        }

        static final class Spec extends SessionComponent.Specification<ChainedComponent> {

            private final List<String> log;

            Spec(List<String> log) {
                super("attach-chained");
                this.log = log;
            }

            @Override
            public ChainedComponent create(String id, SessionServices svc) {
                return new ChainedComponent(id, svc, log);
            }
        }
    }

    /** 供给件(用例 4:后附着,供给既有件声明的可选依赖类型)。 */
    static final class ProviderComponent extends SessionComponent {

        private final List<String> log;

        private ProviderComponent(String id, SessionServices svc, List<String> log) {
            super(id, svc);
            this.log = log;
        }

        @Override
        public void awake() {
            log.add(id() + ":awake");
        }

        @Override
        public void start() {
            log.add(id() + ":start");
        }

        @Override
        public void update() {
            log.add(id() + ":update");
        }

        @Override
        public void stop() {
            log.add(id() + ":stop");
        }

        static final class Spec extends SessionComponent.Specification<ProviderComponent> {

            private final List<String> log;

            Spec(List<String> log) {
                super("attach-provider");
                this.log = log;
            }

            @Override
            public ProviderComponent create(String id, SessionServices svc) {
                return new ProviderComponent(id, svc, log);
            }
        }
    }

    /**
     * 造件失败检验件(用例 8):同一供给面类型的四工厂——failing 造件即抛、
     * returningNull 造件返 null、withWrongId 造件 id 不符、working 造件即成
     * (同推导 id 的重试修复工厂;★74 检验面:造件失败三态零落地)。
     */
    static final class BoomComponent extends SessionComponent {

        private final List<String> log;

        private BoomComponent(String id, SessionServices svc, List<String> log) {
            super(id, svc);
            this.log = log;
        }

        @Override
        public void awake() {
            log.add(id() + ":awake");
        }

        @Override
        public void start() {
            log.add(id() + ":start");
        }

        @Override
        public void update() {
            log.add(id() + ":update");
        }

        @Override
        public void stop() {
            log.add(id() + ":stop");
        }

        /** 造件即抛的描述符(结构性失败源)。 */
        static SessionComponent.Specification<BoomComponent> failing(List<String> log) {
            return new Spec(log, Spec.MODE_THROW);
        }

        /** 造件返 null 的描述符(null 查口径的失败源)。 */
        static SessionComponent.Specification<BoomComponent> returningNull(List<String> log) {
            return new Spec(log, Spec.MODE_NULL);
        }

        /** 造件 id 不符的描述符(id 一致性查口径的失败源)。 */
        static SessionComponent.Specification<BoomComponent> withWrongId(List<String> log) {
            return new Spec(log, Spec.MODE_WRONG_ID);
        }

        /** 造件即成的描述符(同推导 id 的重试修复工厂)。 */
        static SessionComponent.Specification<BoomComponent> working(List<String> log) {
            return new Spec(log, Spec.MODE_OK);
        }

        static final class Spec extends SessionComponent.Specification<BoomComponent> {

            private static final int MODE_OK = 0;
            private static final int MODE_THROW = 1;
            private static final int MODE_NULL = 2;
            private static final int MODE_WRONG_ID = 3;

            private final List<String> log;
            private final int createMode;

            Spec(List<String> log, int createMode) {
                super("attach-boom");
                this.log = log;
                this.createMode = createMode;
            }

            @Override
            public BoomComponent create(String id, SessionServices svc) {
                if (createMode == MODE_THROW) {
                    throw new IllegalStateException("attach-factory-boom");
                }
                if (createMode == MODE_NULL) {
                    return null;
                }
                if (createMode == MODE_WRONG_ID) {
                    return new BoomComponent("boom-wrong-id", svc, log);
                }
                return new BoomComponent(id, svc, log);
            }
        }
    }

    /**
     * 解散窗观察件(用例 5):dissolve 的 stopAll 逆序 stop 钩内尝试附着——
     * 「置 DISSOLVING 之后、名册摘除之前」的拒附观测点(消亡摘除在 dissolveNow
     * 的 finally,stop 钩执行时会话仍在表、解析可达,守卫在状态面拒)。
     */
    static final class DissolveWindowComponent extends SessionComponent {

        private final Runnable attachAttempt;

        private DissolveWindowComponent(String id, SessionServices svc, Runnable attachAttempt) {
            super(id, svc);
            this.attachAttempt = attachAttempt;
        }

        @Override
        public void stop() {
            attachAttempt.run();     // 解散窗内附着尝试:由调用方闭包记录拒附结果
        }

        static final class Spec extends SessionComponent.Specification<DissolveWindowComponent> {

            private final Runnable attachAttempt;

            Spec(Runnable attachAttempt) {
                super("attach-dissolve-window");
                this.attachAttempt = attachAttempt;
            }

            @Override
            public DissolveWindowComponent create(String id, SessionServices svc) {
                return new DissolveWindowComponent(id, svc, attachAttempt);
            }
        }
    }
}
