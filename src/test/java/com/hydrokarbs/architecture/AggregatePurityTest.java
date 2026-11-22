package com.hydrokarbs.architecture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.phase.MatchPhase;

/**
 * 聚合根零行为(★22;02-核心概念 §2.8-决断二;14-陷阱清单 §14.23)。
 *
 * <p>反射冻结 {@link MatchPhase} 的公开方法集:断言「恰好等于」十个而非「包含」——
 * 多一个方法即红。{@code MatchPhase} 上出现任何「顺手的方法」都意味着有一段行为
 * 找不到组件之家;失败时的唯一正确动作是把行为还给组件(给描述符加构造数据或新造
 * 组件),不是改断言。
 *
 * <p>只扫 {@code MatchPhase} 自身:{@code getDeclaredMethods()} 不含嵌套类的声明
 * (Builder/ComponentEntry 是嵌套类,各有自由,不在冻结面内)。
 *
 * <p>★v1.18/36号(ADR-0024)冻结面合法重录:九 → 十,{@code matchesMapTags} 新入——
 * 模式↔地图耦合判据自原注册表的 matchesTags 静态谓词迁至聚合根
 * (31号决策 B 迁移落点,蓝图形状契约第 7 条);注册机制整链退场后它是唯一判据位,
 * 不属「顺手的方法」。
 */
class AggregatePurityTest {

    /** §2.8-决断二的机械清单:十个方法,一个不多、一个不少(★v1.18/36号:matchesMapTags 新入,ADR-0024)。 */
    private static final Set<String> FROZEN_PUBLIC_METHODS = Set.of(
            "verifyDependencies",
            "createInstance",
            "id",
            "displayName",
            "description",
            "icon",
            "mapTags",
            "meta",
            "components",
            "matchesMapTags");

    @Test
    void publicMethodSetIsExactlyTheTenFrozenOnes() {
        Set<String> actual = Arrays.stream(MatchPhase.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> method.getDeclaringClass() == MatchPhase.class)
                .filter(method -> !method.isSynthetic() && !method.isBridge())
                .map(Method::getName)
                .collect(Collectors.toSet());
        assertEquals(FROZEN_PUBLIC_METHODS, actual,
                () -> "MatchPhase 公开方法集必须恰好等于十个(§2.8-决断二;★22;★v1.18/36号 matchesMapTags 新入,ADR-0024)。"
                        + "期望=" + FROZEN_PUBLIC_METHODS + " 实际=" + actual
                        + ";多了 = 聚合根长出行为(把行为还给组件),少了 = 契约被删。");
    }

    @Test
    void aggregateRootIsFinalWithNoPublicConstructor() {
        assertTrue(Modifier.isFinal(MatchPhase.class.getModifiers()),
                "MatchPhase 必须 final(聚合根不被继承改写)");
        assertTrue(Arrays.stream(MatchPhase.class.getDeclaredConstructors())
                        .noneMatch(constructor -> Modifier.isPublic(constructor.getModifiers())),
                "MatchPhase 不得有 public 构造器(唯一装配入口是 Builder)");
    }
}
