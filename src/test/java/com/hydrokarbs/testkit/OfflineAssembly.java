package com.hydrokarbs.testkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.component.MatchPhaseComponent;
import com.hydrokarbs.engine.instance.MatchPhaseInstance;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.port.EngineServices;
import com.hydrokarbs.engine.port.PlatformPort;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionMember;
import com.hydrokarbs.engine.session.SessionPolicy;
import com.hydrokarbs.engine.session.SessionSpec;
import com.hydrokarbs.map.MapDefinition;

/**
 * 离线装配工具(施工计划 1.5「离线装配的最小假件清单」,test 源集):
 * 测试地图、会话测试桩、假平台、模式拼装便捷口。
 * 全部只依赖引擎公开面;零 Bukkit import(Plugin 位置以全限定名返回 null)。
 */
public final class OfflineAssembly {

    private OfflineAssembly() {
    }

    /**
     * 测试地图(最小声明;★v1.8 两参新形状——路径占位即声明目录名 test_map,
     * metadata 传 {@link AttributeBag#empty()}(无标签声明);引擎实例装配不触文件系统,
     * 无需真实落盘;注册场景请走 MapTestKit)。
     */
    public static MapDefinition map() {
        return new MapDefinition(java.nio.file.Path.of("test_map"), AttributeBag.empty());
    }

    /** 记录结束请求的会话测试桩(覆写非 final 方法)。 */
    public static final class RecordingSession extends Session {

        /** 结束请求记录:(实例 id 尾段, 去向描述)。 */
        public final List<String> endNotices = new ArrayList<>();
        /** 原始结束请求记录(实例, 结果)。 */
        public final List<Map.Entry<MatchPhaseInstance, EndResult>> rawEndNotices = new ArrayList<>();

        public RecordingSession(String id, SessionMember... members) {
            // ★v1.18/36号:模式位改工厂直传(记录桩不驱动切换,占位工厂)
            super(new SessionSpec(new SessionId(id),
                    () -> new MatchPhase.Builder("recording-probe").build(), List.of()),
                    SessionPolicy.defaults(SessionPolicy.Topology.ROTATION));
            for (SessionMember member : members) {
                roster().join(member.uuid(), member.joinedAtMillis());
            }
        }

        @Override
        public void instanceEnded(MatchPhaseInstance instance, EndResult result) {
            endNotices.add(instance.id().value() + "/"
                    + (result.transition().isEmpty() ? "nowhere" : "intent:" + describe(result)));
            rawEndNotices.add(Map.entry(instance, result));
        }

        private static String describe(EndResult result) {
            // ★v1.18/36号(ADR-0024):选区模式位 = 工厂,描述取 build() 产物 id。
            return result.transition().map(t -> t.target().provider().build().id()).orElse("?");
        }
    }

    /** 空成员会话桩。 */
    public static RecordingSession session(String id) {
        return new RecordingSession(id);
    }

    /** 平台假实现:记录并即时执行一次性任务;句柄 close 即计数。 */
    public static final class FakePlatform implements PlatformPort {

        /** later→scheduleOnce 的延迟记录。 */
        public final List<Long> delays = new ArrayList<>();
        /** 已执行的任务快照。 */
        public final List<Runnable> tasks = new ArrayList<>();
        /** 句柄 close 次数(close 统一回收的外显)。 */
        public int cancels;

        @Override
        public Logger logger() {
            return Logger.getLogger("test-platform");
        }

        @Override
        public org.bukkit.plugin.Plugin plugin() {   // Bukkit 位置:纯接口,返回 null,不 import
            return null;
        }

        @Override
        public AutoCloseable scheduleOnce(long delayTicks, Runnable task) {
            delays.add(delayTicks);
            tasks.add(task);
            task.run();
            return () -> cancels++;
        }
    }

    /** 四件套拼装便捷口:按传入顺序 addComponent(声明序 = 入表序;mapTags 缺省空集)。 */
    public static MatchPhase phase(String phaseId, LinkedHashMap<String, MatchPhaseComponent.Specification<?>> specs) {
        MatchPhase.Builder builder = new MatchPhase.Builder(phaseId)
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 0, 100).build());
        specs.forEach(builder::addComponent);
        return builder.build();
    }

    /** 造实例(真容器;awakeAll/startAll 为包私有,调用方须在 engine.instance 包)。 */
    public static MatchPhaseInstance instance(MatchPhase phase, RecordingSession session, FakePlatform platform) {
        return phase.createInstance(session, map(), null, Handoff.empty(), new EngineServices(platform));
    }
}
