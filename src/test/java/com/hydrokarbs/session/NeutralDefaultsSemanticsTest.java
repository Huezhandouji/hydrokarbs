package com.hydrokarbs.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.component.MatchPhaseComponent;
import com.hydrokarbs.engine.event.SessionEvent;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.session.DissolveReason;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SessionPolicy;
import com.hydrokarbs.engine.session.SessionSpec;
import com.hydrokarbs.engine.session.SessionState;
import com.hydrokarbs.engine.session.SwitchResult;
import com.hydrokarbs.testkit.ProbeComponent;

/**
 * 空值/缺省语义(★v1.3 首建;★v1.13/31 号 supersede 整类重立;
 * ★v1.18/36号 ADR-0024 语义等价重录):
 * <ol>
 *   <li>初始模式未配置(initialPhase = null,原「空串」语义等价物)/初始工厂
 *       build 抛(原「未注册」场景等价物)→ WARN + 泊回退模式;后补非 force
 *       切换受最短驻留约束(推时钟过窗口或传 force 后可用);</li>
 *   <li>回退工厂未装配(null,原「空串」语义等价物)→ SEVERE + 即时
 *       FALLBACK_DISSOLVE 解散 + 成员安置;</li>
 *   <li>回退工厂 build 抛 → 回退切换被拒 → SEVERE(带 detail)+ 解散。</li>
 * </ol>
 * 附:模式侧空 mapTags = 通配任意地图(31 号决策 B);模式元数据零键 = 中性缺省
 * (min=0/上限全开,经 MatchPhaseMetadata 读法)。引擎源码零模式字面量(§14.21)。
 */
@Timeout(30)
class NeutralDefaultsSemanticsTest {

    private static MatchPhaseSelection forceSel(MatchPhaseProvider provider) {
        return new MatchPhaseSelection(provider, java.util.Optional.empty(), true);
    }

    /** build 恒抛的坏工厂(★v1.18/36号:A1 失败 = 工厂 build 抛异常,ADR-0024)。 */
    private static MatchPhaseProvider boomFactory(String message) {
        return () -> {
            throw new IllegalStateException(message);
        };
    }

    // ── ① 初始模式未配置(null)/初始工厂 build 抛:WARN + 泊回退;后补受驻留约束(可 force/过窗口) ──

    @Test
    void nullInitialPhaseWarnsParksOnFallbackThenLaterSwitchWorksAfterDwell() throws Exception {
        // ★v1.18/36号:SessionSpec.initialPhase 允许 null = 未配置待机(原空串语义的
        // 工厂形态等价物;31 号「泊回退后可后补切换」语义不变)。
        SwitchHarness harness = new SwitchHarness(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));
        Session session = harness.service.create(
                new SessionSpec(new SessionId("s1"), null, List.of(), List.of()));
        harness.ticker.tickAll();
        harness.ticker.tickAll();

        assertEquals(1, harness.service.all().size(), "未配置初始模式不炸启动:会话保留在册");
        assertEquals(SessionState.RUNNING, session.state(), "泊回退后回常态");
        assertEquals("fb", session.currentInstance().orElseThrow().phaseId(),
                "首切失败泊回退模式(31 号:不再无实例驻留)");
        assertTrue(harness.logLines.stream().anyMatch(line ->
                        line.startsWith("WARNING") && line.contains("initial phase")),
                "未配置初始模式记 WARN: " + harness.logLines);
        assertTrue(harness.logLines.stream().noneMatch(line ->
                        line.startsWith("SEVERE") && line.contains("initial phase")),
                "首切失败仍不 SEVERE(已知问题#5 消除口径保留): " + harness.logLines);

        // 泊回退已记切换时刻:窗口内非 force 后补被防护①拒(31 号行为回退,登记)
        SwitchResult.Rejected rejected = assertInstanceOf(SwitchResult.Rejected.class,
                harness.service.switchPhase(session.id(),
                        MatchPhaseSelection.of(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100))), Handoff.empty())
                        .get(2, TimeUnit.SECONDS));
        assertTrue(rejected.detail().contains("驻留不足"),
                "泊回退后最短驻留窗口内非 force 后补被拒: " + rejected.detail());

        // 推时钟过窗口 → 后补切换真实可用(「待后补切换」不是空话)
        for (int i = 0; i < SessionPolicy.DEFAULT_MIN_DWELL_TICKS + 2; i++) {
            session.idleTimers();
        }
        var future = harness.service.switchPhase(session.id(),
                MatchPhaseSelection.of(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100))), Handoff.empty());
        harness.ticker.tickAll();
        harness.ticker.tickAll();
        assertInstanceOf(SwitchResult.Succeeded.class, future.get(2, TimeUnit.SECONDS));
        assertEquals("fb", session.currentInstance().orElseThrow().phaseId(), "后补切换后实例就位");
    }

    /** ★v1.18/36号(ADR-0024):原「未注册初始模式」用例改写——A1 失败 = 工厂
     *  build 抛异常(「未注册 id」场景随注册面消亡),泊回退语义不变。 */
    @Test
    void throwingInitialFactoryWarnsAndParksOnFallback() throws Exception {
        SwitchHarness harness = new SwitchHarness(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));
        Session session = harness.service.create(
                new SessionSpec(new SessionId("s1"), boomFactory("ghost-mode"), List.of(), List.of()));
        harness.ticker.tickAll();
        harness.ticker.tickAll();

        assertEquals(1, harness.service.all().size(), "坏工厂初始模式:会话保留(与未配置同语义)");
        assertEquals(SessionState.RUNNING, session.state());
        assertEquals("fb", session.currentInstance().orElseThrow().phaseId(), "泊回退模式");
        assertTrue(harness.logLines.stream().anyMatch(line ->
                        line.startsWith("WARNING") && line.contains("initial phase")),
                "坏工厂初始模式同样记 WARN: " + harness.logLines);
        assertTrue(harness.logLines.stream().noneMatch(line ->
                        line.startsWith("SEVERE") && line.contains("initial phase")),
                "坏工厂初始模式不再 SEVERE: " + harness.logLines);
    }

    // ── ② 回退工厂未装配(null):SEVERE(31 号跳级)+ 即时解散 + 成员安置 ────────────

    @Test
    void unsetFallbackSevereDissolvesImmediatelyWithRelocation() throws Exception {
        List<String> boomLog = new ArrayList<>();
        LinkedHashMap<String, MatchPhaseComponent.Specification<?>> boomSpecs = new LinkedHashMap<>();
        boomSpecs.put("boom", new ProbeComponent.Spec(boomLog).failOnStart("start-boom"));
        MatchPhaseProvider boommode = SwitchHarness.provider(SwitchHarness.phase("boommode", 0, 100, boomSpecs));
        // ★v1.18/36号:回退传 null = 无回退(结束即散,原空串先行即散语义的等价物,31 号)。
        SwitchHarness harness = new SwitchHarness(null);
        Session session = harness.createSession("s1",
                SwitchHarness.provider(SwitchHarness.phase("base", 0, 100)));
        List<SessionEvent> events = SwitchHarness.recordEvents(session);
        for (int i = 0; i < 3; i++) {
            harness.service.join(session.id(), UUID.randomUUID());
        }

        var future = harness.service.switchPhase(session.id(), forceSel(boommode), Handoff.empty());
        for (int i = 0; i < 3; i++) {
            harness.ticker.tickAll();
        }

        assertInstanceOf(SwitchResult.Rejected.class, future.get(2, TimeUnit.SECONDS));
        assertTrue(harness.service.all().isEmpty(), "无回退:即时二级解散兜底(31 号)");
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.SessionDissolved dissolved
                        && dissolved.reason() == DissolveReason.FALLBACK_DISSOLVE),
                "发解散事件(原因 FALLBACK_DISSOLVE)");
        assertTrue(harness.logLines.stream().anyMatch(line ->
                        line.startsWith("SEVERE") && line.contains("no valid fallback phase")),
                "无回退记 SEVERE(31 号,原 WARN 跳级): " + harness.logLines);
        assertEquals(1, harness.relocations.size(), "成员安置函数被调用(二级兜底)");
    }

    // ── ③ 回退工厂 build 抛:回退切换被拒 → SEVERE(带 detail)+ 解散 ──────────

    /** ★v1.18/36号(ADR-0024):原「回退模式未注册」用例改写——回退工厂 build 抛
     *  即回退被拒,二级解散语义不变(31 号单点判据)。 */
    @Test
    void throwingFallbackFactorySevereDissolvesWithDetail() throws Exception {
        List<String> boomLog = new ArrayList<>();
        LinkedHashMap<String, MatchPhaseComponent.Specification<?>> boomSpecs = new LinkedHashMap<>();
        boomSpecs.put("boom", new ProbeComponent.Spec(boomLog).failOnStart("start-boom"));
        MatchPhaseProvider boommode = SwitchHarness.provider(SwitchHarness.phase("boommode", 0, 100, boomSpecs));
        SwitchHarness harness = new SwitchHarness(boomFactory("ghost-fb"));
        Session session = harness.createSession("s1",
                SwitchHarness.provider(SwitchHarness.phase("base", 0, 100)));
        List<SessionEvent> events = SwitchHarness.recordEvents(session);
        for (int i = 0; i < 3; i++) {
            harness.service.join(session.id(), UUID.randomUUID());
        }

        var future = harness.service.switchPhase(session.id(), forceSel(boommode), Handoff.empty());
        for (int i = 0; i < 3; i++) {
            harness.ticker.tickAll();
        }

        assertInstanceOf(SwitchResult.Rejected.class, future.get(2, TimeUnit.SECONDS));
        assertTrue(harness.service.all().isEmpty(), "回退工厂 build 抛:回退被拒 → 二级解散(31 号单点判据)");
        assertTrue(events.stream().anyMatch(e -> e instanceof SessionEvent.SessionDissolved dissolved
                        && dissolved.reason() == DissolveReason.FALLBACK_DISSOLVE),
                "发解散事件(原因 FALLBACK_DISSOLVE)");
        assertTrue(harness.logLines.stream().anyMatch(line ->
                        line.startsWith("SEVERE") && line.contains("fallback switch rejected")),
                "回退被拒记 SEVERE(带 detail): " + harness.logLines);
        assertTrue(harness.logLines.stream().anyMatch(line ->
                        line.startsWith("SEVERE") && line.contains("fallback phase also failed")),
                "二级兜底 SEVERE 日志原样(dissolveNow 终态行): " + harness.logLines);
    }

    // ── ④ 模式侧空 mapTags = 通配任意地图(31 号决策 B):无 mapId 直切成功 ──

    @Test
    void emptyMapTagsPhaseResolvesMapByWildcardAndSwitches() throws Exception {
        // 空 mapTags 模式(harness 的便捷口固定带 TAG,这里显式 Build 以落空集)
        MatchPhase wild = new MatchPhase.Builder("wild")
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 0, 100).build())
                .build();
        MatchPhaseProvider wildProvider = SwitchHarness.provider(wild);
        SwitchHarness harness = new SwitchHarness(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));
        Session session = harness.createSession("s1",
                SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));

        var future = harness.service.switchPhase(session.id(), forceSel(wildProvider), Handoff.empty());
        harness.ticker.tickAll();
        harness.ticker.tickAll();

        assertInstanceOf(SwitchResult.Succeeded.class, future.get(2, TimeUnit.SECONDS),
                "空 mapTags 通配:装载序第一张池内图可解析(31 号决策 B)");
        assertEquals("wild", session.currentInstance().orElseThrow().phaseId(), "直切实例就位");
    }

    // ── ⑤ 模式元数据零键 = 中性缺省:非 force 人数窗仍按约定键读法裁决 ──────

    @Test
    void noKeyMetadataPhaseDefaultsToNeutralWindowAndSwitches() throws Exception {
        // 零键模式:.metadata(AttributeBag.empty())——不写任何约定键(min/max 缺席)
        MatchPhase noKeys = new MatchPhase.Builder("nokeys")
                .mapTags(SwitchHarness.TAG)
                .metadata(AttributeBag.empty())
                .build();
        MatchPhaseProvider noKeysProvider = SwitchHarness.provider(noKeys);
        MatchPhaseProvider tight = SwitchHarness.provider(SwitchHarness.phase("tight", 5, 100));
        SwitchHarness harness = new SwitchHarness(SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));
        Session session = harness.createSession("s1",
                SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100)));
        for (int i = 0; i < 3; i++) {
            harness.service.join(session.id(), UUID.randomUUID());
        }
        for (int i = 0; i < SessionPolicy.DEFAULT_MIN_DWELL_TICKS + 2; i++) {
            session.idleTimers();
        }

        // 3 人在册、非 force 切入 min=5 模式:A4 人数窗外拒绝(缺省读法仍在岗)
        SwitchResult.Rejected rejected = assertInstanceOf(SwitchResult.Rejected.class,
                harness.service.switchPhase(session.id(), MatchPhaseSelection.of(tight), Handoff.empty())
                        .get(2, TimeUnit.SECONDS));
        assertTrue(rejected.detail().contains("人数窗"), "3 人 < min=5 非豁免被拒: " + rejected.detail());

        // 切入零键模式本身成功:min 缺省 = 0、max 缺省 = 全开(中性缺省语义没坏)
        var future = harness.service.switchPhase(session.id(), MatchPhaseSelection.of(noKeysProvider), Handoff.empty());
        harness.ticker.tickAll();
        harness.ticker.tickAll();
        assertInstanceOf(SwitchResult.Succeeded.class, future.get(2, TimeUnit.SECONDS),
                "零键元数据 = 中性缺省:3 人在册非 force 可切入");
        assertEquals("nokeys", session.currentInstance().orElseThrow().phaseId(), "零键模式实例就位");
    }
}
