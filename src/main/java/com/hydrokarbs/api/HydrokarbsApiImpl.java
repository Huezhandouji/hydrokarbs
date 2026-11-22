package com.hydrokarbs.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.component.SessionComponentContributionRegistry;
import com.hydrokarbs.engine.event.SessionEvent;
import com.hydrokarbs.engine.event.SessionEventBus;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.session.LeaveReason;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionService;
import com.hydrokarbs.engine.session.SessionSpec;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.map.MapRegistry;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

/**
 * {@link HydrokarbsApi} 实现体:薄委托(07 §7.2)——「查表 → 转换 → 委托」,零业务
 * 分支。查询/建会话只做解析与产句柄({@link SessionHandleImpl},★v1.15/33 号:
 * 控制与成员操作随句柄走,不在本类重复);会话组件显式注册走收录表响亮闸。
 * ★v1.18/36 号(ADR-0024):模式注册表/归属簿记({@code phaseClaims})/摘除回退
 * 编排随模式注册机制整体退场——模式工厂由建会话方经 {@code SessionRecipe} 直传,
 * 建会话前置校验 = 工厂产出坏模板响亮抛(拒载信号,§13.4 口径自「未注册 id」迁移)。
 *
 * <p><b>依赖面</b>(§16.2 允许集内):engine 契约 + 地图读面 + 事件总线 + 贡献
 * 收录表;主线程执行器构造注入(生产行 = {@code Threads::runOnMain},
 * 本类不 import {@code util.Threads})。
 *
 * <p><b>L0 装配面</b>(不在冻结面):{@code unregisterMapsOf}/
 * {@code unregisterSessionComponentsOf} 仅供 {@code PluginDisableEvent} 兜底监听(14.38)。
 *
 * <p><b>线程契约</b>:本类各法均假定主线程(句柄面的异步纪律见
 * {@code SessionHandleImpl#switchPhase});订阅回调在事件发布线程。
 */
public final class HydrokarbsApiImpl implements HydrokarbsApi {

    private static final Logger LOG = Logger.getLogger(HydrokarbsApiImpl.class.getName());

    private final SessionService sessionService;
    private final MapRegistry mapRegistry;
    private final SessionEventBus globalEvents;
    private final SessionComponentContributionRegistry contributions;
    private final Executor mainExecutor;

    /**
     * 依赖全量构造注入:engine 契约({@code sessionService})、地图目录
     * ({@code mapRegistry})、汇聚总线({@code globalEvents})、贡献收录表
     * ({@code contributions})、主线程执行器({@code mainExecutor},生产行 =
     * {@code Threads::runOnMain})。null 即抛。
     */
    public HydrokarbsApiImpl(SessionService sessionService, MapRegistry mapRegistry,
                             SessionEventBus globalEvents,
                             SessionComponentContributionRegistry contributions,
                             Executor mainExecutor) {
        this.sessionService = Objects.requireNonNull(sessionService, "sessionService");
        this.mapRegistry = Objects.requireNonNull(mapRegistry, "mapRegistry");
        this.globalEvents = Objects.requireNonNull(globalEvents, "globalEvents");
        this.contributions = Objects.requireNonNull(contributions, "contributions");
        this.mainExecutor = Objects.requireNonNull(mainExecutor, "mainExecutor");
    }

    // ── HydrokarbsApi:查询(★v1.15/33 号:解析口产句柄,不产快照) ─────────

    @Override
    public Optional<SessionHandle> sessionOf(@NotNull UUID player) {
        return sessionService.sessionOf(player).map(this::handleOf);
    }

    @Override
    public Optional<SessionHandle> session(@NotNull String sessionId) {
        return sessionService.session(new SessionId(sessionId)).map(this::handleOf);
    }

    @Override
    public List<SessionHandle> sessions() {
        List<SessionHandle> handles = new ArrayList<>();
        for (Session session : sessionService.all()) {
            handles.add(handleOf(session));
        }
        return List.copyOf(handles);
    }

    // ── HydrokarbsApi:控制 ────────────────────────────────────────────

    @Override
    public SessionHandle createSession(@NotNull SessionRecipe recipe) {
        Objects.requireNonNull(recipe, "recipe");
        // 首切换目标 = 配方直传工厂(★v1.18/36 号,ADR-0024):工厂产出坏模板
        // (build 抛 / verifyDependencies 缺必需依赖)在此响亮抛——坏模板 = 拒载
        // 信号,会话不创建、不留半装配态(fail-fast 契约不变;原注册表 require 闸
        // 同位承接,§12.1 口径自「未注册 id」迁移)。
        MatchPhase initial = recipe.initialPhase().build();
        initial.verifyDependencies();
        // 合并序(D14):①已收录 provider 贡献(注册序)→ ②recipe 单次贡献。
        List<SessionComponent.Specification<?>> components = new ArrayList<>(contributions.merged());
        components.addAll(recipe.extraComponents());
        // 钉图置池首(非空白钉图并入会话地图池池首,首切换自动挑图按池序 §3.2-A3)
        List<String> pool = new ArrayList<>(recipe.mapPool());
        String pinned = recipe.initialMapId().orElse("").strip();
        if (!pinned.isEmpty() && !pool.contains(pinned)) {
            pool.add(0, pinned);
        }
        // 查重/缺依赖由引擎装配闸响亮拒(原样上抛)——不写第二套校验;抛时句柄不存在。
        Session created = sessionService.create(
                new SessionSpec(generatedId(), recipe.initialPhase(), pool, components));
        return handleOf(created);
    }

    @Override
    public boolean leaveSession(@NonNull UUID player) {
        Objects.requireNonNull(player, "player");
        // 玩家域单口(★v1.16/34 号):解析现属 → KICK 立即移除(true 时已不在任何
        // 名册——宽限语义 QUIT 属断线管线,boolean 收口不容「true 但仍在册」);
        // 不在任何会话 → false(同步早失败,幂等)。
        if (sessionService.sessionOf(player).isEmpty()) {
            return false;
        }
        sessionService.leave(player, LeaveReason.KICK);
        return true;
    }

    // ── HydrokarbsApi:会话事件订阅(D3;全局汇聚总线订阅 + 快照转换) ──────

    @Override
    public EventSubscription subscribeSessionEvents(@NotNull Consumer<SessionEventView> handler) {
        Objects.requireNonNull(handler, "handler");
        // 汇聚总线订阅,快照转换后回调;异常隔离、close 幂等注销均系总线既有语义(★43)。
        SessionEventBus.Subscription handle = globalEvents.subscribe(SessionEvent.class,
                event -> handler.accept(toEventView(event)));
        return handle::close;
    }

    // ── HydrokarbsApi:地图注册(★v1.2;目录委托 + 正用守卫) ────────────────

    @Override
    public MapInfo registerMap(org.bukkit.plugin.@NonNull Plugin provider, @NonNull MapDefinition map) {
        Objects.requireNonNull(provider, "provider");
        // 注册期校验(世界目录存在性带绝对路径/id 查重点名先到者)在目录内响亮抛(20-D3)
        return toMapInfo(mapRegistry.register(provider, map));
    }

    @Override
    public void unregisterMap(@NonNull Plugin provider, @NotNull String mapId) {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(mapId, "mapId");
        // 正用守卫在本类、目录类不查会话(7.5 决策 14):任一存活会话当前实例正用
        // 该图 → 摘除被拒,detail 点名会话(随会话打完自然退出后再摘)。
        String usedBy = findSessionUsing(mapId);
        if (usedBy != null) {
            throw new IllegalStateException("地图 " + mapId + " 正被会话 " + usedBy
                    + " 使用,摘除被拒(20-D4;未释放世界句柄无公开查询口,按当前实例落最小守卫"
                    + "——7.5 施工决策 14)");
        }
        mapRegistry.unregister(provider, mapId);    // 幂等 no-op 在目录侧(20-D4)
    }

    // ── HydrokarbsApi:会话组件显式注册(★v1.6;D14 通道一的显式面) ──────────

    @Override
    public void registerSessionComponents(@NotNull Plugin provider,
                                          @NotNull List<SessionComponent.Specification<?>> specs) {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(specs, "specs");
        // 干跑合并校验在收录表内响亮抛(显式注册可捕获;注册失败 = 拒载信号)。
        contributions.register(provider, specs);
        LOG.log(Level.INFO, "Session component contributions registered: provider={0}, {1} spec(s)",
                new Object[] { provider.getName(), specs.size() });
    }

    @Override
    public void unregisterSessionComponents(@NotNull Plugin provider) {
        Objects.requireNonNull(provider, "provider");
        if (contributions.unregister(provider)) {      // 幂等:未收录静默(D14)
            LOG.log(Level.INFO, "Session component contributions removed: {0}",
                    provider.getName());
        }
    }

    // ── L0 装配面:PluginDisableEvent 兜底摘除(不在 HydrokarbsApi 冻结面;14.38) ──

    /**
     * 摘除某提供方注册的全部地图(兜底监听专用):逐张走 {@link HydrokarbsApi#unregisterMap}
     * 同一守卫——正用拒绝 = 保留并 WARN(20-D4)。幂等(无注册 → no-op)。
     */
    public void unregisterMapsOf(org.bukkit.plugin.Plugin provider) {
        for (String mapId : mapRegistry.registeredIdsOf(provider)) {
            try {
                unregisterMap(provider, mapId);
            } catch (RuntimeException refused) {
                LOG.log(Level.WARNING, "Map removal refused, map kept: {0} — {1}",
                        new Object[] { mapId, refused.getMessage() });
            }
        }
    }

    /**
     * 摘除某提供方的全部会话组件贡献(★v1.6;兜底监听专用):后续会话不再合并
     * (已装配会话不受影响——无运行期拆卸,随 dissolve 自然消亡,D14)。幂等。
     */
    public void unregisterSessionComponentsOf(org.bukkit.plugin.Plugin provider) {
        unregisterSessionComponents(provider);
    }

    // ── HydrokarbsApi:目录 ────────────────────────────────────────────

    @Override
    public List<MapInfo> maps() {
        List<MapInfo> snapshots = new ArrayList<>();
        for (MapDefinition map : mapRegistry.all()) {
            snapshots.add(toMapInfo(map));
        }
        return List.copyOf(snapshots);
    }

    // ── 转换(快照纪律:转换点一次性取值、集合拷贝、不持活引用——7.1 要点 1) ──

    /**
     * 会话 → 句柄(★v1.15/33 号):句柄自解析会话快照(单点在
     * {@code SessionHandleImpl#snapshot},一份不写两处),本类不再转快照。
     */
    private SessionHandle handleOf(Session session) {
        return new SessionHandleImpl(session.id(), sessionService, mainExecutor);
    }

    /** 地图 → 快照(★v1.8 视图收缩:id 路径派生,tags 取声明 {@link MapDefinition#tags()} 唯一读口,reset 取声明字段)。 */
    private MapInfo toMapInfo(MapDefinition map) {
        return new MapInfo(map.id(), map.tags(),
                map.resetStrategy().name());
    }

    /**
     * 引擎会话事件 → api 快照族(D3;八事件一一对应)。快照纪律:转换点一次性取值、
     * 枚举存 {@code name()}、不持活引用;{@code tick} 承载毫秒时间戳。
     * {@code PhaseSwitchCompleted#ok} 恒 true——引擎仅在切换成功后发布(口径见
     * {@link SessionEventView} 接口注)。
     */
    private static SessionEventView toEventView(SessionEvent event) {
        if (event instanceof SessionEvent.SessionCreated created) {
            return new SessionEventView.Created(created.session(), created.occurredAtMillis());
        }
        if (event instanceof SessionEvent.MemberJoined joined) {
            return new SessionEventView.MemberJoined(joined.session(), joined.member(),
                    joined.occurredAtMillis());
        }
        if (event instanceof SessionEvent.MemberLeft left) {
            return new SessionEventView.MemberLeft(left.session(), left.member(),
                    left.reason().name(), left.occurredAtMillis());
        }
        if (event instanceof SessionEvent.MemberReconnected reconnected) {
            return new SessionEventView.MemberReconnected(reconnected.session(), reconnected.member(),
                    reconnected.occurredAtMillis());
        }
        if (event instanceof SessionEvent.PhaseSwitchStarted started) {
            return new SessionEventView.PhaseSwitchStarted(started.session(), started.fromPhase(),
                    started.toPhase(), started.occurredAtMillis());
        }
        if (event instanceof SessionEvent.PhaseSwitchCompleted completed) {
            return new SessionEventView.PhaseSwitchCompleted(completed.session(), completed.fromPhase(),
                    completed.toPhase(), true, completed.occurredAtMillis());
        }
        if (event instanceof SessionEvent.SessionDissolved dissolved) {
            return new SessionEventView.Dissolved(dissolved.session(), dissolved.reason().name(),
                    dissolved.occurredAtMillis());
        }
        SessionEvent.SessionComponentQuarantined quarantined =
                (SessionEvent.SessionComponentQuarantined) event;   // 封闭子族末支
        return new SessionEventView.ComponentQuarantined(quarantined.session(),
                quarantined.componentId(), quarantined.reason(), quarantined.occurredAtMillis());
    }

    /** 正用守卫查询:返回正在使用该图的存活会话 id(无则 null;当前实例口径,7.5 决策 14)。 */
    private String findSessionUsing(String mapId) {
        for (Session session : sessionService.all()) {
            String used = session.currentInstance()
                    .map(instance -> instance.view().map().id())
                    .orElse("");
            if (used.equals(mapId)) {
                return session.id().value();
            }
        }
        return null;
    }

    /** api 建会话 id = 框架前缀 + UUID(天然满足 {@code SessionId#shortCode} 安全字符集;§3.6)。 */
    private static SessionId generatedId() {
        return new SessionId("api-" + UUID.randomUUID());
    }
}
