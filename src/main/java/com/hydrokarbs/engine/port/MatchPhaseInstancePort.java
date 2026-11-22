package com.hydrokarbs.engine.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.hydrokarbs.engine.instance.Participant;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.HandoffView;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort;
import com.hydrokarbs.map.MapDefinition;

/**
 * 实例自面:框架「基础端口」的落点(02-核心概念 §2.5;结束从这里走)。
 * ★v1.18/36号/ADR-0024:实例级组件的切换口(原 switchTo 命令)整段退场——组件不再
 * 直接发起模式切换,去向意图改经 {@code end(EndResult 携带 TransitionIntent)}
 * 的声明式通道表达(原「切换从这里走」口径随之收口)。
 * 实现体是实例容器(self 端口组,捕获容器自身)。
 *
 * <p>★v4 唯一修订:新增 {@link #session()}(我所属会话的只读视图,§2.8-决断四)
 * ——只增该方法,其余签名不动。
 */
public interface MatchPhaseInstancePort {

    /** 本实例的参赛者快照(声明序无关;返回不可变列表)。 */
    List<Participant> participants();

    /** 按 uuid 取参赛者;不在本实例返回 empty。 */
    Optional<Participant> participant(UUID uuid);

    /** 实例已存活 tick 数。 */
    long tick();

    /** 入口交接载荷(只读)。 */
    HandoffView handoff();

    /** 本次运行的地图。 */
    MapDefinition map();

    /** 实例事件端口:发布 / 订阅(订阅随组件 stop 自动回收)。 */
    MatchPhaseInstanceEventPort events();

    /** 延迟任务(句柄登记到发起组件名下,stop 自动取消)。 */
    void later(int delayTicks, Runnable task);

    /**
     * ★ 请求本实例结束。实例进入 ENDING,ticker 下一 tick 处置(不立即清场,§3.1)。
     * 结束是组件的主动声明,不被框架轮询;携带 {@link EndResult#transition()}
     * 即声明式去向(组件表达「下一站」的唯一通道)。
     */
    void end(EndResult result);

    /** ★v4 新增:我所属会话的只读视图(会话级组件的只读查询入口;§2.5.1、§2.8-决断四)。 */
    SessionView session();
}
