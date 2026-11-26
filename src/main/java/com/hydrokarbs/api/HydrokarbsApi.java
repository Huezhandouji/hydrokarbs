package com.hydrokarbs.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.map.MapDefinition;
import org.jetbrains.annotations.NotNull;

/**
 * 本框架的对外公共面,经 Bukkit ServicesManager 暴露(07-公共API §7.1/§7.2)。
 *
 * <p><b>v1 冻结面(§7.2;现 10 方法)</b>:方法集冻结、<b>只增不改</b>
 * (★19/★44 反射守卫,删/改签名即测试红);引擎契约类型({@code SwitchResult}/
 * {@code MatchPhaseSelection}/{@code Handoff})直接 import 自 {@code engine.session},
 * 不复制(§16.2)。API 版本协商面已退场(★v1.14,32 号)。★v1.15/33 号合法重录
 * (ADR-0021):{@code switchPhase(sessionId,…)}/{@code joinSession}/
 * {@code leaveSession} 三法迁 {@link SessionHandle},查询/建会话四法改产句柄——
 * 「id 不存在」自 future 内 {@code Rejected} 前移为解析点 {@code Optional.empty()}
 * (同步早失败,33 号明写);控制面以句柄承载,本接口只留解析口。★v1.16/34 号
 * 增量:{@code leaveSession(UUID)} 以玩家域单口(boolean 收口)回归本接口——
 * 免解析的「按玩家移出现属会话」便利口;会话域控制仍归句柄不变。★v1.18/36 号
 * 合法重录(ADR-0024):模式注册/摘除/模式目录四法随模式注册机制整体退场——
 * 模式工厂由建会话/切换方直传({@link SessionRecipe} 首分量即工厂),冻结面
 * 15 法 → 11 法。★v1.19/37 号合法重录:会话组件显式注册两法随贡献通道
 * (通道一)整体退场——会话级组件唯一声明来源 = {@code recipe.extraComponents}
 * (配方直传;装配点唯一;模式无权贡献),冻结面 11 法 → 9 法。★v1.21 懒加载
 * 增量(2026-11-23):{@code launch} 显式首启口 1 法追加(9 法 → 10 法)——
 * 插件 onEnable 不再装配,首次调用任意 api 方法(含本口)就地装配;动机与
 * 装配闸落点见 {@code LazyHydrokarbsApi}(L0 装配面)。
 *
 * <p><b>A9 三限制(§0.2-A9/§7.2)</b>:①聚合根 {@code build()} 后不可变;②第三方
 * 不能给已 build 的模式聚合追加组件或改组件表;③要「变体」就另持一个新 id 的
 * 工厂、另产新聚合。
 *
 * <p><b>线程契约</b>(§10.5/§14.1/§11.1):查询/建会话/目录方法主线程调用
 * (同步返回,结构非线程安全);句柄方法线程契约逐方法见 {@link SessionHandle}
 * ({@code switchPhase} 任意线程发起、Impl 回主线程、future 在主线程完成);订阅
 * 回调发生在事件发布线程(会话事件发布在主线程)。
 */
public interface HydrokarbsApi {

    // ── 查询(会话句柄解析口;现取不缓存,14.31 同款纪律) ────────────────────

    /** 玩家 → 所属会话句柄(名册查询);未入任何会话 → empty。主线程调用。 */
    Optional<SessionHandle> sessionOf(@NotNull UUID player);

    /** 按会话 id 解析句柄(只读查询);不存在 → empty(33 号语义迁移:同步早失败)。主线程调用。 */
    Optional<SessionHandle> session(@NotNull String sessionId);

    /** 全部存活会话句柄(引擎遍历序);空表合法(零会话起服为合法状态,§3.6)。主线程调用。 */
    List<SessionHandle> sessions();

    // ── 启动(★v1.21 懒加载面) ──────────────────────────────────────────────

    /**
     * 启动插件(★v1.21 懒加载面):<b>未装配</b>时本调用就地执行装配并返回
     * {@code true}(口径 = 「本次调用发起了装配」);<b>已装配</b> → {@code false}
     * (幂等,不重复装配)。首次调用本接口任意其他方法同样隐式先装配(装配点唯一,
     * 与本口等效,只是发起方不同)。装配失败原样上抛(响亮,不吞)——装配态保持
     * 未完成,后续调用重试。主线程调用。
     */
    boolean launch();

    // ── 控制(与 /sm 命令同权,§7.1) ────────────────────────────────────────

    /**
     * 创建会话(★v1.1-D14 通道二:会话配方,单次贡献会话组件)——公共 API 建会话的
     * 唯一形态(★v1.4)。会话组件实例的两大进入点 = 本配方装配(组件经
     * {@code recipe.extraComponents} 配方直传)+ {@link SessionHandle#addSessionComponent}
     * 运行期附着(★v1.19/37 号;单件/单向);模式无权贡献。
     * <p>装配期响亮失败(§7.3):{@code recipe.initialPhase} 工厂产出坏模板(build 抛 /
     * 缺必需依赖)/ 组件 id 查重冲突 → 抛(★v1.18/36 号:原「未注册 id」闸随注册表
     * 消亡,工厂坏模板即拒载信号),会话不创建、不留半装配态(抛时句柄不存在,响亮
     * 失败语义不变);成功返回新会话句柄(★v1.15/33 号,原快照返回改句柄)。主线程调用。
     */
    SessionHandle createSession(@NotNull SessionRecipe recipe);

    /**
     * 按玩家移出其现属会话(玩家域单口,★v1.16/34 号新增):解析玩家现属会话后
     * 委托 {@code SessionService#leave}——<b>立即移除语义</b>(离开原因固定
     * {@code KICK}:返回 {@code true} 时玩家已不在任何名册;断线宽限语义
     * {@code QUIT} 属连接监听管线,不在本口)。成功移出 → {@code true};玩家
     * 不在任何会话 → {@code false}(幂等失败,同步早失败口径同 33 号)。
     * 主线程调用。
     */
    boolean leaveSession(@NotNull UUID player);

    // ── 会话事件订阅(★v1.1-D3;★43) ────────────────────────────────────────

    /**
     * 订阅会话事件(八事件快照族,§3.1)。返回句柄,{@code close()} 注销(句柄纪律
     * 见 {@link EventSubscription});订阅者异常被隔离(WARN 后其余订阅者照常)。
     * 顺序承诺:单会话内事件有序;跨插件订阅者间不承诺送达顺序。快照不可变、
     * 不含活会话/活组件引用;实例事件不经本面暴露。
     */
    EventSubscription subscribeSessionEvents(@NotNull Consumer<SessionEventView> handler);

    // ── 地图注册(★v1.2;★54) ───────────────────────────────────────────────

    /**
     * 注册地图(声明 = 纯静态 {@link MapDefinition} 直接交成品;★v1.8 按路径直交)。
     * 注册期校验<b>响亮抛</b>(20-D3):id 查重(id 显式声明,★v1.20 词料退场、无
     * 词料,同一 id 再注册必撞;同一规范化路径在不同 id 下重复注册 = 合法,★用户
     * 裁决 2026-11-22)、世界目录存在性(缺失/非目录抛带完整绝对路径;先落盘后注册,
     * 14.39)。成功返回 {@link MapInfo} 并进 {@link #maps()} 目录。主线程调用。
     */
    MapInfo registerMap(@NotNull org.bukkit.plugin.Plugin provider, @NotNull MapDefinition map);

    /**
     * 摘除地图(20-D4)。{@code mapId} = 声明显式 id(★v1.20 词料退场)。该图为任一
     * 存活会话当前实例所用 → 摘除被拒(detail 点名会话;图随会话打完自然退出,或
     * dissolve 后再摘)。已不在目录 = no-op(幂等)。提供方插件 disable → 框架兜底
     * 摘除(正用则保留并 WARN)。主线程调用。
     */
    void unregisterMap(@NotNull org.bukkit.plugin.Plugin provider, @NotNull String mapId);

    // ── 地图目录(顺序 = 注册序,不排序不过滤、无特判——14.21) ──────────────

    /** 全部已注册地图快照(注册序;快照 = id/处置策略两字段,无词料,★v1.20;空表合法)。主线程调用。 */
    List<MapInfo> maps();
}
