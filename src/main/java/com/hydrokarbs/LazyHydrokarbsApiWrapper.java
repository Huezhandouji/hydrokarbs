package com.hydrokarbs;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;

import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import com.hydrokarbs.api.EventSubscription;
import com.hydrokarbs.api.HydrokarbsApi;
import com.hydrokarbs.api.SessionEventView;
import com.hydrokarbs.api.SessionHandle;
import com.hydrokarbs.api.SessionRecipe;
import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.engine.session.SessionService;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.util.StartupBanner;

/**
 * 懒装配网关(L0 装配面;★v1.21 懒加载特性,2026-11-23):ServicesManager 登记的
 * 公共面对象 = 本网关——onEnable 只登记网关与 Brigadier 命令树,装配整体后延到
 * 首次触碰({@link #launch} 显式,或任意 api 方法/命令线隐式);装配点唯一 =
 * {@link #assembleNow()},成功后全方法薄委托装配产物 {@code ctx.api()}。
 *
 * <p><b>状态机</b>两态:未装配({@code context == null})→ 首次触碰装配;
 * 已装配 → 直委托。装配恰执行一次(synchronized + volatile 双检;名义契约主线程,
 * 锁为误用兜底)。装配失败原样上抛(响亮,不吞——原「装配异常 → 服务端禁用插件」
 * 纪律的懒加载承接口径 = 上抛给首次触碰方),{@code context} 保持 null、后续
 * 触碰重试;{@link #markDisabled()} 后不再受理装配(未装配态的迟到触碰响亮抛,
 * 不在已禁用插件上重建装配;已装配态照常委托,与急装世界同款悬挂口径)。
 *
 * <p><b>「看到横幅 = 装配完成」</b>契约随懒装配迁移:{@link StartupBanner}
 * 在装配成功后由本网关输出(原 onEnable 输出位随装配后移)。
 *
 * <p><b>线程契约</b>:与冻结面同——主线程调用(装配含 Bukkit 触点,须主线程)。
 */
public final class LazyHydrokarbsApiWrapper implements HydrokarbsApi {

    private final Supplier<HydrokarbsAssembly.Context> assembler;
    private final Logger logger;
    /** 装配产物(不可变;null = 未装配)。volatile:装配态跨线程可见。 */
    private volatile HydrokarbsAssembly.Context context;
    /** 禁用闸:onDisable 置位;未装配态再触碰 → 响亮抛(不重建装配)。 */
    private volatile boolean disabled;

    /**
     * 依赖全量构造注入:装配函数(生产行 = {@code () -> HydrokarbsAssembly.assemble(plugin)},
     * 离线测试注入假装配) + 横幅/装配日志口(生产行 = 插件 Logger)。null 即抛。
     */
    public LazyHydrokarbsApiWrapper(Supplier<HydrokarbsAssembly.Context> assembler, Logger logger) {
        this.assembler = Objects.requireNonNull(assembler, "assembler");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    // ── HydrokarbsApi:启动(显式首启口) ──────────────────────────────────

    @Override
    public boolean launch() {
        if (context != null) {
            return false;                       // 已装配:本次调用未发起装配
        }
        synchronized (this) {
            if (context != null) {
                return false;                   // 双检:锁窗口内他方已装配
            }
            refuseIfDisabled();
            assembleNow();
            return true;                        // 本次调用发起了装配
        }
    }

    // ── HydrokarbsApi:全方法隐式装配后薄委托(查表零分支,07 §7.2 同款纪律) ──

    @Override
    public Optional<SessionHandle> sessionOf(@NotNull UUID player) {
        return requireAssembled().api().sessionOf(player);
    }

    @Override
    public Optional<SessionHandle> session(@NotNull String sessionId) {
        return requireAssembled().api().session(sessionId);
    }

    @Override
    public List<SessionHandle> sessions() {
        return requireAssembled().api().sessions();
    }

    @Override
    public SessionHandle createSession(@NotNull SessionRecipe recipe) {
        return requireAssembled().api().createSession(recipe);
    }

    @Override
    public boolean leaveSession(@NotNull UUID player) {
        return requireAssembled().api().leaveSession(player);
    }

    @Override
    public EventSubscription subscribeSessionEvents(@NotNull Consumer<SessionEventView> handler) {
        return requireAssembled().api().subscribeSessionEvents(handler);
    }

    @Override
    public MapInfo registerMap(@NotNull Plugin provider, @NotNull MapDefinition map) {
        return requireAssembled().api().registerMap(provider, map);
    }

    @Override
    public void unregisterMap(@NotNull Plugin provider, @NotNull String mapId) {
        requireAssembled().api().unregisterMap(provider, mapId);
    }

    @Override
    public List<MapInfo> maps() {
        return requireAssembled().api().maps();
    }

    // ── L0 装配面(不在冻结面;主类/命令线专用) ────────────────────────────

    /** 装配产物(未装配 → null);onDisable 据此判断是否需要关停(零装配即零善后)。 */
    public HydrokarbsAssembly.Context assembledContext() {
        return context;
    }

    /** 命令线的会话服务解析口:首次触碰同样触发装配(与 api 面同一装配闸)。 */
    public SessionService requireSessions() {
        return requireAssembled().sessions();
    }

    /** onDisable 关闸:此后未装配态的任何触碰响亮抛(不重建装配;已装配态照常委托)。 */
    public void markDisabled() {
        disabled = true;
    }

    // ── 装配(装配点唯一;两入口 = launch 显式 + 任意方法隐式) ───────────────

    /**
     * 就地装配(须持本实例锁且 {@code context == null}):失败原样上抛,
     * {@code context} 保持 null → 下次触碰重试(不留半装配态——装配序列内部
     * 自线性,失败点早于重物资建,见 HydrokarbsAssembly.assemble)。
     */
    private void assembleNow() {
        logger.info("First API call detected. Hydrokarbs will start assembly now.");
        HydrokarbsAssembly.Context produced = assembler.get();
        this.context = produced;
        StartupBanner.print(logger);            // 「看到横幅 = 装配完成」(原 onEnable 位随懒装配后移)
    }

    /** 隐式装配口:未装配 → 就地装配(恰一次);返回装配产物。 */
    private HydrokarbsAssembly.Context requireAssembled() {
        HydrokarbsAssembly.Context current = context;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (context == null) {
                refuseIfDisabled();
                assembleNow();
            }
            return context;
        }
    }

    /** 禁用闸:已禁用且未装配 → 响亮拒(onDisable 后不得重建装配)。 */
    private void refuseIfDisabled() {
        if (disabled) {
            throw new IllegalStateException("Hydrokarbs has been disabled and is not assembled yet! Assembly cannot be proceeded!");
        }
    }
}
