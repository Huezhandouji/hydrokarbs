package com.hydrokarbs.testkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import com.hydrokarbs.api.HydrokarbsApiImpl;
import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.EngineTicker;
import com.hydrokarbs.engine.component.SessionComponentContributionRegistry;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.event.SessionEventBus;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.port.EngineServices;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionPolicy;
import com.hydrokarbs.engine.session.SessionServiceImpl;
import com.hydrokarbs.engine.session.SessionSpec;
import com.hydrokarbs.engine.session.SessionState;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.map.MapRegistry;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * api 集成测试基座(7.5;test 源集):真会话服务(假世界口/直通主线程/镜像挂接)+
 * 真地图目录(★v1.8 起无模板根,造数走 {@link MapTestKit})
 * + ⑨ 汇聚总线 + D14 贡献收录表
 * + 真 {@link HydrokarbsApiImpl}——★42/★43/★51~★53/★54 的离线端到端底座
 * (镜像 {@code SwitchHarness} 2.3 装配先例;离线零 Bukkit 静态调用)。
 * ★v1.18/36号(ADR-0024):模式注册机制整链退场——建会话与切换目标改经
 * {@link MatchPhaseProvider} 工厂直传,本基座不再装配注册表与 SPI 发现;
 * 模式 id 唯一来源 = build() 产出的聚合根自身。
 *
 * <p>组装口径:主线程执行器 = 直跑(切换完成点内联,与 SwitchHarness 同款);
 * 镜像挂接 = {@code sessionEventMirror(globalEvents::publish)}(生产行为的离线复刻,
 * 7.5 决策 12);会话创建后直调节拍器两拍推进首切实例(§16.4 三律①);回退 =
 * null(无回退,结束即散,31 号空串语义的工厂形态等价物)。
 * ★v1.7 起不再装配能力标签机制件(25 号修正案)。
 */
public final class OfflineApi {

    /** 共享测试标签(模式与注册式地图都带它,标签过滤可预期)。 */
    public static final Set<String> TAG = Set.of("common");

    public final MapRegistry maps;
    public final SessionEventBus globalEvents;
    public final SessionComponentContributionRegistry contributions;
    public final SessionServiceImpl service;
    public final EngineTicker ticker;
    public final HydrokarbsApiImpl api;
    /** 服务日志捕获(WARN/SEVERE 断言面;镜像 SwitchHarness)。 */
    public final List<LogRecord> logs = new ArrayList<>();

    /**
     * @param worlds 世界端口假件(即时成功/注入失败)
     */
    public OfflineApi(FakeWorldPort worlds) {
        Logger logger = Logger.getLogger("offline-api-" + System.nanoTime());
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
        this.maps = new MapRegistry();
        this.globalEvents = new SessionEventBus();
        this.contributions = new SessionComponentContributionRegistry();
        this.service = new SessionServiceImpl.Builder()
                .worlds(worlds)
                .maps(maps)
                .policy(SessionPolicy.defaults(SessionPolicy.Topology.ARENA))
                .fallbackPhase(null)                            // ★v1.18/36号:基座无回退(null = 结束即散,原空串先行即散的等价物,31 号)
                .engineServices(new EngineServices(new OfflineAssembly.FakePlatform()))
                .mainExecutor(Runnable::run)                   // 直通:切换完成点内联
                .sessionEventMirror(globalEvents::publish)     // ★v1.1-D3 镜像(7.5 决策 12)
                .logger(logger)
                .build();
        this.ticker = new EngineTicker(null, service);         // Plugin 位传 null:不 start,直调驱动
        this.api = new HydrokarbsApiImpl(service, maps, globalEvents,
                contributions, Runnable::run);
    }

    /** 建会话并推进到首切实例就位(真服务;两拍驱动,镜像 SwitchHarness.createSession)。 */
    public Session createSession(String id, MatchPhaseProvider initialPhase,
                                 List<SessionComponent.Specification<?>> sessionComponents) {
        Session session = service.create(
                new SessionSpec(new SessionId(id), initialPhase, List.of(), sessionComponents));
        ticker.tickAll();
        ticker.tickAll();
        assertTrue(session.state() == SessionState.RUNNING || session.state() == SessionState.ENDING,
                "会话建后应回常态(初始模式可装配时),实际 " + session.state());
        return session;
    }

    /** 无组件表便捷版。 */
    public Session createSession(String id, MatchPhaseProvider initialPhase) {
        return createSession(id, initialPhase, List.of());
    }

    /** 服务日志是否含指定级别 + 片段(断言辅助;参数化行经 MessageFormat 展开)。 */
    public boolean hasLog(Level level, String fragment) {
        return logs.stream().anyMatch(record -> record.getLevel() == level
                && formatted(record).contains(fragment));
    }

    private static String formatted(LogRecord record) {
        Object[] params = record.getParameters();
        return params == null ? String.valueOf(record.getMessage())
                : java.text.MessageFormat.format(record.getMessage(), params);
    }

    /** 最小模式(标签可配;人数窗 0~100,空名册可切)。 */
    public static MatchPhase phase(String id, Set<String> mapTags) {
        return new MatchPhase.Builder(id)
                .mapTags(mapTags)
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 0, 100).build())
                .build();
    }

    /** 固定模式假 provider(★v1.18/36号工厂直传便捷口:build 恒返同一预造模式)。 */
    public static MatchPhaseProvider provider(MatchPhase phase) {
        return () -> phase;
    }

    /** 最小注册式地图声明(带标签进约定键;世界目录落盘与注册由调用方自理)。 */
    public static MapDefinition map(java.nio.file.Path worldDirectoryPath, Set<String> tags) {
        return MapTestKit.declaration(worldDirectoryPath, tags);
    }
}
