package com.hydrokarbs.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.component.MatchPhaseComponent;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.Session;
import com.hydrokarbs.engine.session.SwitchResult;
import com.hydrokarbs.testkit.SessionProbeComponent;
import com.hydrokarbs.testkit.TestComponent;

/**
 * 实例组件经 {@code MatchPhaseComponent#getSessionComponent} 按类型取会话组件
 * ({@code getComponent} 的会话级孪生口;通道同 02-核心概念 §2.8-决断四——
 * {@code svc().self().session()} → {@code SessionView#component})。
 *
 * <p>契约:取到 = 声明序第一个可赋值会话组件,与 {@code SessionView#component} 同源;
 * 本会话未装配 → null(降级,不抛);现取不缓存(运行期附着后下一次取即见);
 * 按所属会话隔离(跨会话互不可见、跨切换恒同一实例);两取物口同构
 * ({@code protected final},{@code Class<T> → T}),只差类型上界。
 */
class MatchPhaseComponentSessionLookupTest {

    /** 回退/初始模式工厂(★v1.18/36号,ADR-0024:建会话改工厂直传)。 */
    private static final MatchPhaseProvider FB = SwitchHarness.provider(SwitchHarness.phase("fb", 0, 100));

    /** 带 reader 实例组件的模式工厂:reader 在 start / 每拍 update 各经 getSessionComponent 取一次探针。 */
    private static MatchPhaseProvider reader(String phaseId, Consumer<TestComponent> onStart,
                                             Consumer<TestComponent> onUpdate) {
        LinkedHashMap<String, MatchPhaseComponent.Specification<?>> instanceSpecs = new LinkedHashMap<>();
        instanceSpecs.put("reader", TestComponent.spec(new ArrayList<>(), onStart, onUpdate));
        return SwitchHarness.provider(SwitchHarness.phase(phaseId, 0, 100, instanceSpecs));
    }

    /** 经 getSessionComponent 取探针的回调(测试 lambda 简写)。 */
    private static Consumer<TestComponent> lookupInto(List<SessionComponent> seen) {
        return component -> seen.add(component.sessionSibling(SessionProbeComponent.class));
    }

    @Test
    void returnsSessionComponentByTypeFromStartAndUpdate() {
        List<SessionComponent> seenInStart = new ArrayList<>();
        List<SessionComponent> seenInUpdate = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        Session session = harness.createSession("s1",
                reader("reader-mode", lookupInto(seenInStart), lookupInto(seenInUpdate)),
                List.of(SessionProbeComponent.spec(new ArrayList<>())));

        harness.ticker.tickAll();   // 再驱动一拍 → reader 至少经历一次 update

        SessionProbeComponent probe = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(probe, "前置:会话装配了探针");
        assertEquals(1, seenInStart.size(), "start 钩取一次");
        assertFalse(seenInUpdate.isEmpty(), "update 钩每拍取一次");
        seenInStart.forEach(found -> assertSame(probe, found, "start 期即取到会话组件(会话组件先于首实例就绪)"));
        seenInUpdate.forEach(found -> assertSame(probe, found, "每拍经 getSessionComponent 恒取到同一实例"));
    }

    @Test
    void isAShortcutForSessionViewComponent() {
        List<Boolean> sameAsView = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        harness.createSession("s1", reader("reader-mode", null, component ->
                sameAsView.add(component.sessionSibling(SessionProbeComponent.class)
                        == component.sessionView().component(SessionProbeComponent.class))),
                List.of(SessionProbeComponent.spec(new ArrayList<>())));

        harness.ticker.tickAll();

        assertFalse(sameAsView.isEmpty(), "reader 至少经历一次 update");
        assertTrue(sameAsView.stream().allMatch(Boolean::booleanValue),
                "getSessionComponent 与 svc().self().session().component 同源(同一会话组件实例)");
    }

    @Test
    void returnsNullWhenSessionHasNoSuchComponent() {
        List<SessionComponent> seen = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        Session session = harness.createSession("s1",
                reader("reader-mode", null, lookupInto(seen)), List.of());

        harness.ticker.tickAll();

        assertFalse(seen.isEmpty(), "reader 已跑过钩子");
        assertTrue(seen.stream().allMatch(Objects::isNull),
                "本会话未装配该会话组件 → null(软接入降级,不抛): " + seen);
        assertNull(session.sessionComponents().get(SessionProbeComponent.class), "前置:会话确实没装配探针");
    }

    @Test
    void seesComponentsAttachedAtRuntimeOnNextLookup() {
        List<SessionComponent> seen = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        Session session = harness.createSession("s1",
                reader("reader-mode", null, lookupInto(seen)), List.of());
        harness.ticker.tickAll();   // 先驱动一拍 → 附着前至少取过一次
        assertFalse(seen.isEmpty(), "附着前 reader 已取过");
        assertTrue(seen.stream().allMatch(Objects::isNull), "附着前取不到: " + seen);

        session.sessionComponents().attach("late-probe", SessionProbeComponent.spec(new ArrayList<>()));   // 运行期附着(D12)

        harness.ticker.tickAll();
        SessionProbeComponent attached = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(attached, "前置:附着件已在注册表");
        assertSame(attached, seen.get(seen.size() - 1), "现取不缓存(14.27):附着后下一次取即见");
    }

    @Test
    void resolvesWithinOwningSessionOnly() {
        List<SessionComponent> seenByFirst = new ArrayList<>();
        List<SessionComponent> seenBySecond = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        Session first = harness.createSession("s1",
                reader("reader-a", null, lookupInto(seenByFirst)),
                List.of(SessionProbeComponent.spec(new ArrayList<>())));
        Session second = harness.createSession("s2",
                reader("reader-b", null, lookupInto(seenBySecond)),
                List.of(SessionProbeComponent.spec(new ArrayList<>())));
        harness.ticker.tickAll();   // 再驱动一拍 → 两个会话的 reader 都至少取过一次

        SessionProbeComponent inFirst = first.sessionComponents().get(SessionProbeComponent.class);
        SessionProbeComponent inSecond = second.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(inFirst);
        assertNotNull(inSecond);
        assertNotSame(inFirst, inSecond, "前置:每会话一份(★27)");
        assertFalse(seenByFirst.isEmpty() || seenBySecond.isEmpty(), "两个会话的 reader 都已取过");
        assertSame(inFirst, seenByFirst.get(seenByFirst.size() - 1), "s1 的实例组件只取到 s1 的会话组件");
        assertSame(inSecond, seenBySecond.get(seenBySecond.size() - 1), "s2 的实例组件只取到 s2 的会话组件");
    }

    @Test
    void seesSameSessionComponentAcrossPhaseSwitch() throws Exception {
        List<SessionComponent> seenByFirstInstance = new ArrayList<>();
        List<SessionComponent> seenByNextInstance = new ArrayList<>();
        SwitchHarness harness = new SwitchHarness(FB);
        Session session = harness.createSession("s1",
                reader("mode-a", null, lookupInto(seenByFirstInstance)),
                List.of(SessionProbeComponent.spec(new ArrayList<>())));
        SessionComponent before = session.sessionComponents().get(SessionProbeComponent.class);
        assertNotNull(before);
        harness.ticker.tickAll();   // 再驱动一拍 → 首实例的 reader 至少经历一次 update
        assertFalse(seenByFirstInstance.isEmpty(), "切换前首实例的 reader 已取过");
        seenByFirstInstance.forEach(found -> assertSame(before, found, "切换前:首实例取到的即该会话组件"));

        var future = harness.service.switchPhase(session.id(),
                new MatchPhaseSelection(reader("mode-b", null, lookupInto(seenByNextInstance)), Optional.empty(), true),
                Handoff.empty());
        harness.ticker.tickAll();   // ① 执行 B 段(挂起计划已就绪)
        harness.ticker.tickAll();   // 稳态一拍 → 新实例的 reader 至少经历一次 update
        assertEquals(SwitchResult.Succeeded.class, future.get(2, TimeUnit.SECONDS).getClass(), "切换成功");

        assertSame(before, session.sessionComponents().get(SessionProbeComponent.class), "会话组件跨切换恒同一实例(★33)");
        assertFalse(seenByNextInstance.isEmpty(), "新实例的 reader 已跑过钩子");
        seenByNextInstance.forEach(found -> assertSame(before, found, "切换后新实例经 getSessionComponent 取到同一会话组件"));
    }

    @Test
    void sessionTwinMirrorsGetComponentShape() throws Exception {
        Method instance = MatchPhaseComponent.class.getDeclaredMethod("getComponent", Class.class);
        Method session = MatchPhaseComponent.class.getDeclaredMethod("getSessionComponent", Class.class);

        for (Method lookup : List.of(instance, session)) {
            assertTrue(Modifier.isProtected(lookup.getModifiers()) && Modifier.isFinal(lookup.getModifiers()),
                    lookup.getName() + " 与 getComponent 同构:protected final(只给子类用、不可覆写)");
            assertEquals(lookup.getTypeParameters()[0], lookup.getGenericReturnType(),
                    lookup.getName() + " 与 getComponent 同构:Class<T> → T(按类型取、强类型返回)");
        }
        assertEquals(MatchPhaseComponent.class, instance.getTypeParameters()[0].getBounds()[0],
                "getComponent 只取实例级组件(类型上界 = MatchPhaseComponent)");
        assertEquals(SessionComponent.class, session.getTypeParameters()[0].getBounds()[0],
                "getSessionComponent 只取会话级组件(类型上界 = SessionComponent)");
    }
}
