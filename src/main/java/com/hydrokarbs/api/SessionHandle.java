package com.hydrokarbs.api;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.hydrokarbs.api.view.SessionInfo;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.JoinResult;
import com.hydrokarbs.engine.session.LeaveReason;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.SwitchResult;
import org.jetbrains.annotations.NotNull;

/**
 * 会话控制句柄(★v1.15/33 号;ADR-0021):单个会话的控制与信息面——原
 * {@code HydrokarbsApi} 上 {@code switchPhase(sessionId,…)}/{@code joinSession}/
 * {@code leaveSession} 三法的会话侧形态(冻结面合法重录,07 §7.2)。
 * <b>方法面 6 法</b>(★v1.19/37 号,ADR-0025;注:33 号五法之外,37 号新增运行期
 * 附着口 {@link #addSessionComponent}——D12 会话组件实例唯一运行期进入点,§3.8)。
 *
 * <p><b>不可变定位器</b>:句柄只持会话 id 与委托,不持活 {@code Session}/名册/实例
 * 引用——每次操作现解析目标会话(「现取不缓存」纪律向控制面的延伸,14.31 同款);
 * 会话消亡后句柄不失效为错误,而是走各方法注记的失效语义。经
 * {@code HydrokarbsApi#sessionOf/session/sessions/createSession} 解析获得。
 *
 * <p><b>组合式 SessionInfo</b>(33 号裁决一):快照 record 原样保留,句柄上唯一
 * 信息口 {@link #info()}——不把快照分量复制成句柄方法(一份不写两处)。
 *
 * <p><b>线程契约</b>(§10.5/§14.1):除 {@code switchPhase} 外均主线程调用
 * (同步返回,结构非线程安全);{@code switchPhase} 任意线程发起、Impl 回主线程、
 * future 在主线程完成——回调里做玩家操作请自行再回主线程。
 */
public interface SessionHandle {

    /** 本句柄定位的会话 id(纯值,会话消亡后仍可读)。 */
    String sessionId();

    /**
     * 现取会话快照(「现取不缓存」):会话已消亡 → {@code empty}。主线程调用。
     * <p>快照即 {@link SessionInfo} record(字段口径见其接口注:members 含宽限期
     * 成员、无实例时 phaseId/mapId 空串)。
     */
    Optional<SessionInfo> info();

    /**
     * 将玩家加入本会话——{@code SessionService#join} 的受控暴露(§3.2;含
     * {@code JoinAdmission} 裁决)。引擎既有裁决原样透传:会话不存在(已消亡)/
     * 正在解散 / 入场裁决拒绝 → {@code JoinResult.Rejected}(detail 人读;调用方
     * 兜底提示);成员已在册 → 幂等重入(§3.2)。主线程调用。
     */
    JoinResult join(UUID player);

    /**
     * 将玩家移出本会话——<b>会话域守卫</b>(33 号裁决二):仅当玩家现属会话 ==
     * 本句柄会话才委托 {@code SessionService#leave},否则 no-op;主线程内查后调,
     * 无竞态。玩家不在任何会话 = no-op(幂等,D2)。{@code reason} 决定离开语义
     * (QUIT = 断线宽限在册 / KICK = 立即移除,§3.2)。主线程调用。
     */
    void leave(UUID player, LeaveReason reason);

    /**
     * 切换本会话的模式——{@code SessionService#switchPhase} 的受控暴露(§3.2)。
     * <p>失败语义:会话已消亡 → future 完成 {@code Rejected(REJECTED_BY_TARGET_PHASE)}
     * (detail 点名会话 id;★v1.18/36 号,ADR-0024:原「目标模式不在注册表」拒绝码
     * 随模式注册机制退场,句柄失效路径并入「其余一切拒绝」码);其余拒绝经引擎回退
     * 管线原样透传;null target → future 异常完成;future 永不悬挂(§3.2)。
     * 任意线程发起,Impl 回主线程、future 在主线程完成(§14.1)——回调里做玩家操作
     * 请自行再回主线程。
     */
    CompletableFuture<SwitchResult> switchPhase(MatchPhaseSelection target, Handoff payload);

    /**
     * 向本会话附着<b>一个</b>会话级组件(★v1.19/37 号;ADR-0025;D12)——会话组件
     * 实例两大进入点之一(另一 = 创建期配方装配 {@code SessionRecipe#extraComponents})。
     * 与后者的形状不对称<b>有意</b>:创建期 = 声明式整份蓝图(List,一次性,失败 =
     * 会话创建失败);运行期 = 命令式单步(单件,逐次)——勿「统一」。
     * <p>①单件;②主线程<b>同步</b>(预检过闸即当场生效,{@code awake}/
     * {@code start} 跑完才返回);③<b>响亮抛</b>——{@link IllegalStateException}
     * (组件 id 撞既有绑定 / 会话已消亡或不在 {@code RUNNING} / 有切换排队)与
     * {@code ComponentDependencyException}(必需依赖不被当前既有绑定满足,
     * {@code isProvidedByOther}「自己不算自己」),失败零落地(主线程单点天然原子,
     * 无回滚机制);④窗口守卫:仅 {@code RUNNING} 且无挂起切换,ENDING/
     * SWITCHING/DISSOLVING/切换排队中/会话已消亡 → 同抛点名(已裁决:ENDING 不
     * 放行);⑤只进不出——无拆卸、无替换、已隔离件不复活;调用序 = 声明序 =
     * 装配序(14.30 的运行期延伸),附着件追加绑定表尾部、stop 逆序最先停,登记
     * 资源随 dissolve 统一回收。
     * <p>附着不重验既有件(绑定集单调增长);后附着件可供给既有件的可选依赖
     * (可选依赖运行期自查、现取不缓存,14.27);先附着件不可能必需依赖后附着件
     * (特性非缺陷)。组件 id = 供给面类型简单名(单一落点
     * {@code SessionServiceImpl#deriveComponentId})。行为性失败({@code awake}/
     * {@code start} 抛)按既有 D9 隔离单件停用,<b>会话不解散</b>。
     */
    void addSessionComponent(@NotNull SessionComponent.Specification<?> spec);
}
