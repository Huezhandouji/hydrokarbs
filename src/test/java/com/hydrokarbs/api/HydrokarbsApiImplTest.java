package com.hydrokarbs.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.component.ComponentDependencyException;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.event.SessionEventBus;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.port.ResetStrategy;
import com.hydrokarbs.engine.port.SessionServices;
import com.hydrokarbs.engine.session.DissolveReason;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.JoinResult;
import com.hydrokarbs.engine.session.LeaveReason;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionMember;
import com.hydrokarbs.engine.session.SessionPolicy;
import com.hydrokarbs.engine.session.SessionSpec;
import com.hydrokarbs.engine.session.SessionService;
import com.hydrokarbs.engine.session.SessionState;
import com.hydrokarbs.engine.session.SwitchResult;
import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.api.view.SessionInfo;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.map.MapRegistry;
import com.hydrokarbs.testkit.FakeWorldPort;
import com.hydrokarbs.testkit.MapTestKit;
import com.hydrokarbs.testkit.OfflineApi;
import com.hydrokarbs.testkit.SessionProbeComponent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * {@link HydrokarbsApiImpl} 离线行为断言(7.1 施工文档「测试与验收」;★v1.3 适配:
 * fake 会话服务以测试源集假模式代目录,战绩透传断言随悬置不落地)。
 *
 * <p>覆盖六组:①快照不变性(取快照后改 fake 名册,旧 SessionInfo.members 不变;
 * ★v1.15/33 号:快照经句柄 {@code info()} 现取);②句柄失效(会话消亡)switchPhase
 * 完成 Rejected(REJECTED_BY_TARGET_PHASE)且存活会话无扰动(33 号语义迁移:「id 不存在」
 * 前移为解析点 empty;★v1.18/36号:原「目标不在册」拒绝码随注册面退场,句柄失效
 * 路径拒绝码改统一码,ADR-0024);③线程断言(fake 记录的调用线程 = 注入的主线程执行器线程,
 * §14.1);④目录顺序 = 注册序(不排序不过滤,14.21;★v1.18/36号:模式目录
 * phases()/phase() 随注册面退场,仅余地图目录);⑤createSession(recipe) 工厂产出
 * 坏模板响亮抛(★v1.18/36号:原「未注册响亮抛」场景消亡,A1 失败 = 工厂 build 抛
 * 异常)、组件查重/缺依赖装配闸响亮拒(★v1.19/37号:两用例随通道一退场
 * 迁移至此,断言语义不变)、成功路径返句柄、快照与 fake 会话一致;
 * ⑥视图 record 分量无引擎活类型(反射)。
 *
 * <p>离线:零 Bukkit import/静态调用(paper-api 仅 testRuntimeOnly 进运行期,
 * 同 OfflineAssembly.FakePlatform 先例);假会话用引擎真 Session(离线可构造)。
 */
class HydrokarbsApiImplTest {

    @TempDir
    Path tempDir;

    private MapRegistry mapRegistry;
    private FakeSessionService fakeService;
    private ExecutorService mainExecutor;
    private HydrokarbsApi api;

    @BeforeEach
    void setUp() {
        // 配置源已退场(装载链已由 ConfigRepositoryTest 覆盖);
        // ★v1.18/36号(ADR-0024):模式注册表随注册面退场;
        // ★v1.19/37号(ADR-0025):贡献收录表随通道一退场删除——构造 5 参 → 4 参
        //   (会话服务/地图目录/汇聚总线/主线程执行器)。
        // 地图目录(★v1.8 去模板根:无参构造;造数走 MapTestKit,世界目录由用例先落盘)
        mapRegistry = new MapRegistry();
        fakeService = new FakeSessionService();
        // 注入单线程假主线程(生产行 = Threads::runOnMain;离线以可指认线程替代)
        mainExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "api-test-main");
            thread.setDaemon(true);
            return thread;
        });
        // 7.5 构造增量:⑨ 汇聚总线;★v1.7 起构造不再收能力标签机制件(25 号修正案);
        //   ★v1.19/37号:贡献收录表随通道一退场,增量行为由句柄附着(★74)承载
        api = new HydrokarbsApiImpl(fakeService, mapRegistry,
                new SessionEventBus(), mainExecutor);
    }

    @AfterEach
    void tearDown() {
        mainExecutor.shutdownNow();
    }

    /** 声明目录落盘挂点(★v1.8:无模板根约定,目录即声明本体)。 */
    private Path mapsDir() {
        return tempDir.resolve("maps");
    }

    // ── ① 快照不变性(7.1 要点 1:转换点一次性取值,不持活引用) ──────────

    @Test
    void snapshotIsImmuneToLaterRosterMutation() {
        Session session = fakeService.create(new SessionSpec(new SessionId("s1"), provider("m1"), List.of()));
        UUID alice = UUID.randomUUID();
        session.roster().join(alice);

        SessionInfo before = api.sessions().get(0).info().orElseThrow();
        assertEquals(List.of(alice), before.members(), "快照取到加入序名册");

        UUID bob = UUID.randomUUID();
        session.roster().join(bob);                     // 取快照后改 fake 名册

        assertEquals(List.of(alice), before.members(), "旧快照不变(快照纪律)");
        assertEquals(Set.of(alice, bob),
                Set.copyOf(api.sessions().get(0).info().orElseThrow().members()),
                "新快照反映最新名册(句柄现取)");
        assertThrows(UnsupportedOperationException.class, () -> before.members().add(bob),
                "快照集合不可变(List.copyOf)");
    }

    // ── ② 句柄失效(会话消亡):Rejected(REJECTED_BY_TARGET_PHASE),存活会话无扰动 ───
    //    ★v1.15/33 号语义迁移:「id 不存在」前移为解析点 empty(同步早失败),
    //    future 内 Rejected 只剩「句柄在手后会话消亡」一态——本测即此态。
    //    ★v1.18/36号(ADR-0024):原「目标不在册」拒绝码随模式注册面退场,句柄失效
    //    路径改用统一拒绝码(detail 仍点名会话 id,断言语义不放宽)。

    @Test
    void switchPhaseOnDissolvedSessionCompletesRejectedWithoutDisturbance() throws Exception {
        Session live = fakeService.create(new SessionSpec(new SessionId("live"), provider("m1"), List.of()));
        UUID alice = UUID.randomUUID();
        live.roster().join(alice);
        fakeService.create(new SessionSpec(new SessionId("ghost"), provider("m1"), List.of()));
        SessionHandle ghost = api.session("ghost").orElseThrow();
        fakeService.sessions.remove(new SessionId("ghost"));   // 模拟解散摘除(句柄失效)

        // 33 号语义迁移:「id 不存在」前移为解析点 empty(同步早失败)——旧 ②组
        // 「从未存在的 id」形态在此承接:消亡后与从未存在同走 empty,不再产出句柄。
        assertTrue(api.session("ghost").isEmpty(), "消亡会话不再解析出句柄(解析点早失败)");
        assertTrue(api.session("never-there").isEmpty(), "从未存在的 id 同口径 → empty");

        CompletableFuture<SwitchResult> future =
                ghost.switchPhase(MatchPhaseSelection.of(provider("m2")), Handoff.empty());
        SwitchResult result = future.get(5, TimeUnit.SECONDS);

        SwitchResult.Rejected rejected = assertInstanceOf(SwitchResult.Rejected.class, result,
                "会话消亡 → Rejected(7.1 委托表失败语义;★v1.15 句柄失效语义)");
        assertEquals(SwitchResult.Reason.REJECTED_BY_TARGET_PHASE, rejected.code(),
                "统一拒绝码(★v1.18/36号:原目标不存在码出册,码表恰 2 个)");
        assertTrue(rejected.detail().contains("ghost"), "detail 点名消亡会话 id");
        assertTrue(fakeService.switchInvocations.isEmpty(),
                "会话消亡短路,未委托引擎 switchPhase");
        assertEquals(SessionState.RUNNING, live.state(), "旧会话状态无扰动");
        assertEquals(List.of(alice), live.roster().all().stream().map(SessionMember::uuid).toList(),
                "旧会话名册无扰动");
    }

    // ── ③ 线程契约:switchPhase 委托发生在注入的主线程执行器线程(§14.1) ──

    @Test
    void switchPhaseDelegatesOnInjectedMainExecutorThread() throws Exception {
        AtomicReference<Thread> executorThread = new AtomicReference<>();
        CountDownLatch probed = new CountDownLatch(1);
        mainExecutor.execute(() -> {
            executorThread.set(Thread.currentThread());
            probed.countDown();
        });
        assertTrue(probed.await(5, TimeUnit.SECONDS), "探测任务未执行(执行器哑火)");

        fakeService.create(new SessionSpec(new SessionId("s1"), provider("m1"), List.of()));
        CompletableFuture<SwitchResult> future = api.session("s1").orElseThrow()
                .switchPhase(MatchPhaseSelection.of(provider("m1")), Handoff.empty());
        SwitchResult result = future.get(5, TimeUnit.SECONDS);

        assertEquals(1, fakeService.switchInvocations.size());
        Thread invokedOn = fakeService.switchInvocations.get(0).thread();
        assertEquals(executorThread.get(), invokedOn,
                "switchPhase 委托发生在注入的主线程执行器线程(线程契约,javadoc 冻结)");
        assertNotEquals(Thread.currentThread(), invokedOn,
                "委托不得发生在调用方线程(任意线程发起,Impl 内部回主线程)");
        assertInstanceOf(SwitchResult.Succeeded.class, result, "拒绝路径之外的透传结果");
        assertEquals("s1", fakeService.switchInvocations.get(0).id().value());
        assertEquals("m1", fakeService.switchInvocations.get(0).targetPhaseId());
    }

    // ── ④ 目录顺序 = 注册序(14.21:不排序、不过滤) ───────────────
    //    ★v1.18/36号(ADR-0024):模式目录 phases()/phase(String) 随模式注册面退场,
    //    本组仅保留地图目录断言(模式快照视图整类出册,断言不迁移)。

    @Test
    void directoryOrderMatchesRegistrationOrder() throws Exception {
        registerLoudly(fullMap("map_a", mapsDir().resolve("map_a")));
        registerLoudly(minimalMap("map_b", mapsDir().resolve("map_b")));

        assertEquals(List.of("map_a", "map_b"),
                api.maps().stream().map(MapInfo::id).toList(),
                "maps() 顺序 = 注册序");
    }

    /** 目录快照字段逐项映射(7.1 步骤 3/4 转换表;MiniMessage 序列化 + 枚举存 name());
     *  ★v1.8 视图收缩后字段面收敛;★v1.20 词料退场:id = 显式声明(第一分量),
     *  tags 分量随地图词料整体删除;★v1.13/31 号:defaultTransition 分量随缺省去向
     *  管线退场删除(断言同步移除);★v1.18/36号:模式快照断言随模式快照视图整类
     *  出册删除(ADR-0024),地图快照断言原样保留。 */
    @Test
    void directorySnapshotsMapFieldsPerContract() throws Exception {
        registerLoudly(fullMap("map_a", mapsDir().resolve("map_a")));
        registerLoudly(minimalMap("map_b", mapsDir().resolve("map_b")));

        MapInfo full = api.maps().get(0);
        assertEquals("map_a", full.id(), "id = 显式声明(第一分量,★v1.20)");
        assertEquals("TEMPLATE_RESTORE", full.resetStrategy(), "枚举存 name()(声明 resetStrategy)");
        MapInfo minimal = api.maps().get(1);
        assertEquals("map_b", minimal.id(), "id = 显式声明(第一分量,★v1.20)");
        assertEquals("REUSE_DIRTY", minimal.resetStrategy(), "resetStrategy 缺省 = REUSE_DIRTY(两参便利构造口径)");
    }

    // ── ⑤ createSession(recipe):工厂产出坏模板响亮抛;组件查重/缺依赖装配闸响亮拒;
    //    成功路径返回快照与 fake 会话一致 ──
    //    ★v1.18/36号(ADR-0024):「未注册模式」场景随注册面消亡——A1 失败 = 工厂
    //    build 抛异常,createSession 前置校验(build → verifyDependencies)响亮原样上抛
    //    (拒载信号,fail-fast 契约不变)。
    //    ★v1.19/37号(ADR-0025):查重/缺依赖两用例随通道一退场迁移至此
    //    (断言语义不放宽)——组件装配闸在引擎会话服务,本类 fake 桩不 bind/verify,
    //    两用例走 OfflineApi 真服务基座(失败先于首切,无需注册地图)。

    @Test
    void createSessionRejectsThrowingFactoryLoudlyAndSnapshotsCreatedSession() {
        MatchPhaseProvider m1 = provider("m1");
        MatchPhaseProvider ghostMode = () -> {
            throw new IllegalStateException("ghost-mode-boom");
        };

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> api.createSession(SessionRecipe.of(ghostMode, "map_a")),
                "工厂 build 抛异常响亮上抛(§7.3 fail-fast;抛时句柄不存在)");
        assertTrue(thrown.getMessage().contains("ghost-mode-boom"),
                "异常原样透传工厂失败原因: " + thrown.getMessage());

        SessionHandle handle = api.createSession(SessionRecipe.of(m1, "map_a"));
        SessionInfo info = handle.info().orElseThrow();   // ★v1.15:句柄唯一信息口(组合式)
        Session created = fakeService.session(new SessionId(handle.sessionId())).orElseThrow();
        assertEquals(created.id().value(), info.sessionId(), "快照与 fake 会话一致: sessionId");
        assertEquals("", info.phaseId(), "首切换在途,无实例 → 空串(空串口径)");
        assertEquals("", info.mapId(), "首切换在途,无实例 → 空串(空串口径)");
        assertEquals(List.of(), info.members(), "新建会话名册为空");
        assertEquals(SessionState.RUNNING.name(), info.state(), "state = 状态机名字符串");
        assertTrue(handle.sessionId().startsWith("api-"), "api 建会话 id 带框架前缀(可辨认来源)");

        SessionSpec spec = fakeService.createdSpecs.get(0);
        assertSame(m1, spec.initialPhase(), "initialPhase 工厂直传(★v1.18/36号,ADR-0024)");
        assertEquals(List.of("map_a"), spec.mapPool(), "指定图 = 会话地图池单元素(钉图置池首)");

        api.createSession(SessionRecipe.of(m1, "   "));
        assertEquals(List.of(), fakeService.createdSpecs.get(1).mapPool(),
                "空白图 = 空池自动挑图");
    }

    /** 查重响亮拒:两 Spec 同供给面类型 → 组件 id(类型简单名)撞名 → 装配闸 bind 响亮拒。
     *  ★v1.19/37号(ADR-0025):原查重用例随贡献通道退场迁移至此,
     *  断言语义不变(装配闸唯一,D2)。 */
    @Test
    void createSessionRejectsDuplicateComponentIdLoudly() {
        OfflineApi harness = new OfflineApi(FakeWorldPort.immediate());
        SessionRecipe duplicate = new SessionRecipe(provider("m1"), Optional.empty(), List.of(),
                List.of(new SessionProbeComponent.Spec(new ArrayList<>()),
                        new SessionProbeComponent.Spec(new ArrayList<>())));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> harness.api.createSession(duplicate),
                "查重响亮拒(★52;§7.3 装配期失败口径)");
        assertTrue(thrown.getMessage().contains("重复绑定同 id"), "点名冲突: " + thrown.getMessage());
        assertTrue(harness.service.all().isEmpty(), "不留半装配态(会话创建失败不入表)");
    }

    /** 缺必需依赖响亮拒:声明的必需类型无人供给 → 装配闸 verifyDependencies 响亮拒。
     *  ★v1.19/37号(ADR-0025):原缺依赖用例随贡献通道退场迁移至此,断言语义不变。 */
    @Test
    void createSessionRejectsMissingRequiredDependencyLoudly() {
        OfflineApi harness = new OfflineApi(FakeWorldPort.immediate());
        SessionRecipe missing = new SessionRecipe(provider("m1"), Optional.empty(), List.of(),
                List.of(new SessionProbeComponent.Spec(new ArrayList<>())
                        .requires(UnresolvedSessionComponent.class)));

        ComponentDependencyException thrown = assertThrows(ComponentDependencyException.class,
                () -> harness.api.createSession(missing),
                "缺必需依赖响亮拒(★52)");
        assertTrue(thrown.getMessage().contains("缺必需依赖"), "点名缺失类型: " + thrown.getMessage());
        assertTrue(harness.service.all().isEmpty(), "不留半装配态");
    }

    // ── ★v1.21 懒加载:实现体生而装配完毕,launch 恒 false ──────────────────

    @Test
    void launchIsAlwaysFalseOnAssembledImpl() {
        assertFalse(api.launch(),
                "实现体即装配产物:构造完成 = 已装配 → 恒 false(★v1.21;首启 true 归 L0 网关 LazyHydrokarbsApi)");
        assertFalse(api.launch(), "幂等:再次调用仍 false");
    }

    // ── ⑥ 视图纯净:record 分量零引擎类型 + 泛型元素类型补断言 ────────────

    @Test
    void viewRecordComponentsCarryNoEngineTypes() {
        // ★v1.18/36号:模式快照视图随模式目录退场出册(ADR-0024),视图纯净断言仅余两视图。
        for (Class<?> view : List.of(SessionInfo.class, MapInfo.class)) {
            for (RecordComponent component : view.getRecordComponents()) {
                assertFalse(component.getType().getName().startsWith("com.hydrokarbs"),
                        view.getSimpleName() + "#" + component.getName() + " 携带框架类型 "
                                + component.getType().getName()
                                + "(快照不泄漏引擎活类型,§7.2 值对象行/要点 1)");
            }
        }
    }

    /** 泛型实参反射不可区分,由本测试补断言(SurfaceTest 归一化规则的缺口;
     *  ★v1.15/33 号:会话三查询泛型实参 SessionInfo → SessionHandle、createSession
     *  返句柄、switchPhase 泛型断言随方法迁 SessionHandle、新增 info() 实参加
     *  SessionInfo 接管;★v1.18/36号:phases()/phase(String) 泛型断言随模式目录
     *  退场删除,ADR-0024)。 */
    @Test
    void genericReturnTypesBindSnapshotTypes() throws Exception {
        assertEquals(SessionHandle.class,
                actualTypeArgument(HydrokarbsApi.class.getMethod("sessions")));
        assertEquals(SessionHandle.class,
                actualTypeArgument(HydrokarbsApi.class.getMethod("sessionOf", UUID.class)));
        assertEquals(MapInfo.class, actualTypeArgument(HydrokarbsApi.class.getMethod("maps")));
        assertEquals(SessionHandle.class, HydrokarbsApi.class
                .getMethod("createSession", SessionRecipe.class).getReturnType());
        assertEquals(SessionInfo.class,
                actualTypeArgument(SessionHandle.class.getMethod("info")));
        Method switchPhase = SessionHandle.class.getMethod("switchPhase",
                MatchPhaseSelection.class, Handoff.class);
        assertEquals(SwitchResult.class, actualTypeArgument(switchPhase));
    }

    private static Class<?> actualTypeArgument(Method method) {
        return (Class<?>) ((ParameterizedType) method.getGenericReturnType())
                .getActualTypeArguments()[0];
    }

    // ── 假件(离线;只依赖引擎公开面) ────────────────────────────────

    /** 会话服务假实现:真 Session 入表;记录 create 的 spec 与 switchPhase 的调用线程。 */
    private static final class FakeSessionService implements SessionService {

        final Map<SessionId, Session> sessions = new LinkedHashMap<>();
        final List<SessionSpec> createdSpecs = new ArrayList<>();
        final List<SwitchInvocation> switchInvocations = new ArrayList<>();

        record SwitchInvocation(Thread thread, SessionId id, String targetPhaseId) {
        }

        @Override
        public Session create(SessionSpec spec) {
            createdSpecs.add(spec);
            Session session = new Session(spec,
                    SessionPolicy.defaults(SessionPolicy.Topology.ARENA));
            sessions.put(spec.id(), session);
            return session;
        }

        @Override
        public Optional<Session> sessionOf(UUID player) {
            for (Session session : sessions.values()) {
                if (session.roster().contains(player)) {
                    return Optional.of(session);
                }
            }
            return Optional.empty();
        }

        @Override
        public Optional<Session> session(SessionId id) {
            return Optional.ofNullable(sessions.get(id));
        }

        @Override
        public Collection<Session> all() {
            return List.copyOf(sessions.values());
        }

        @Override
        public CompletableFuture<SwitchResult> switchPhase(SessionId id, MatchPhaseSelection target,
                                                          Handoff payload) {
            // ★v1.18/36号:目标模式经工厂直传——记录/回包的目标 id 取 build() 产物
            // (模式 id 唯一来源 = 聚合根自身,ADR-0024)。
            String targetPhaseId = target.provider().build().id();
            switchInvocations.add(new SwitchInvocation(Thread.currentThread(), id, targetPhaseId));
            return CompletableFuture.completedFuture(new SwitchResult.Succeeded(
                    id, "", targetPhaseId, EndResult.nowhere()));
        }

        @Override
        public JoinResult join(SessionId id, UUID player) {
            throw new UnsupportedOperationException("测试桩不消费");
        }

        @Override
        public void leave(UUID player, LeaveReason reason) {
            throw new UnsupportedOperationException("测试桩不消费");
        }

        @Override
        public void dissolve(SessionId id, DissolveReason reason) {
            throw new UnsupportedOperationException("测试桩不消费");
        }

        @Override
        public void addSessionComponent(Session session, SessionComponent.Specification<?> spec) {
            // ★v1.19/37号(ADR-0025):SessionService +1 内部法——附着行为由
            // SessionHandleAttachTest(★74)承载,本桩不消费。
            throw new UnsupportedOperationException("测试桩不消费");
        }
    }

    /** 零组件假工厂(★v1.18/36号:id() 覆写随接口收缩删除——工厂只留 build(),
     *  ADR-0024;displayName 带样式的历史用途随模式快照视图出册退役,声明原样保留)。 */
    private static MatchPhaseProvider provider(String id) {
        return () -> new MatchPhase.Builder(id)
                .displayName(Component.text("竞技", NamedTextColor.RED))
                .description(List.of(Component.text("第一行", NamedTextColor.RED),
                        Component.text("第二行", NamedTextColor.RED)))
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 2, 10).build())
                .build();
    }

    /** 全量声明的测试地图(TEMPLATE_RESTORE 路径;★v1.20 显式 id 新形状,世界目录须先落盘)。 */
    private static MapDefinition fullMap(String id, Path dir) {
        return new MapDefinition(id, dir, ResetStrategy.TEMPLATE_RESTORE);
    }

    /** 最小声明地图(REUSE_DIRTY 缺省路径;★v1.20 显式 id 两参便利构造)。 */
    private static MapDefinition minimalMap(String id, Path dir) {
        return new MapDefinition(id, dir);
    }

    /** 落盘声明目录并注册(MapTestKit 直录口的惯用包装;id 显式声明,目录落盘随惯例同名)。 */
    private void registerLoudly(MapDefinition map) throws Exception {
        java.nio.file.Files.createDirectories(map.worldDirectoryPath());
        MapTestKit.registered(mapRegistry, map);
    }

    /** 无人提供的会话组件类型(制造缺依赖;★v1.19/37号:原缺依赖用例注入手法随
     *  贡献通道退场迁移至此,断言语义不变)。 */
    private abstract static class UnresolvedSessionComponent extends SessionComponent {

        UnresolvedSessionComponent(String id, SessionServices svc) {
            super(id, svc);
        }
    }
}
