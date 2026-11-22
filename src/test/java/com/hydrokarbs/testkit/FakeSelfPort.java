package com.hydrokarbs.testkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.hydrokarbs.engine.event.MatchPhaseInstanceEvent;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort;
import com.hydrokarbs.engine.instance.Participant;
import com.hydrokarbs.engine.port.MatchPhaseInstancePort;
import com.hydrokarbs.engine.port.SessionView;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.HandoffView;
import com.hydrokarbs.map.MapDefinition;

/**
 * 假实例自面(组件单测用):tick 手动推进、end/later 全记录、
 * 事件口为真总线。零 Bukkit import(本接口面无 Bukkit 类型)。
 * ★v1.18/36号(ADR-0024):实例级组件切换入口 switchTo 随 MatchPhaseInstancePort
 * 收缩出册,本假件同步删记录(会话域 requestSwitch 与声明式 EndResult 不受影响)。
 */
public final class FakeSelfPort implements MatchPhaseInstancePort {

    /** 手动推进的 tick 计数(测试按需 advance)。 */
    public int tickCount;

    /** end 调用记录(每次一条;幂等护栏在真容器,这里全记)。 */
    public final List<EndResult> endCalls = new ArrayList<>();

    /** later 登记记录:(延迟, 任务) 对,不执行。 */
    public final List<int[]> laterDelays = new ArrayList<>();
    public final List<Runnable> laterTasks = new ArrayList<>();

    /** 真事件总线(发布/订阅行为与容器一致)。 */
    public final MatchPhaseInstanceEventBus bus = new MatchPhaseInstanceEventBus();

    private final Handoff handoff = Handoff.empty();

    /** 推进一拍并返回新值(镜像容器的时钟行为:先推进、后派发)。 */
    public int advanceTick() {
        return ++tickCount;
    }

    @Override
    public List<Participant> participants() {
        return List.of();
    }

    @Override
    public Optional<Participant> participant(UUID uuid) {
        return Optional.empty();
    }

    @Override
    public long tick() {
        return tickCount;
    }

    @Override
    public HandoffView handoff() {
        return handoff;
    }

    @Override
    public MapDefinition map() {
        return null;
    }

    @Override
    public MatchPhaseInstanceEventPort events() {
        return bus;
    }

    @Override
    public void later(int delayTicks, Runnable task) {
        laterDelays.add(new int[]{delayTicks});
        laterTasks.add(task);
    }

    @Override
    public void end(EndResult result) {
        endCalls.add(result);
    }

    /** 2.6 增补:所属会话只读视图——假件无会话骨架,测试需要时覆写本字段。 */
    public SessionView sessionOverride;

    @Override
    public SessionView session() {
        return sessionOverride;
    }
}
