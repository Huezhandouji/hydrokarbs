package com.hydrokarbs.phase.empty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;

/**
 * 出厂空模式工厂(★v1.13/31 号):id=limbo、零组件、空 mapTags(通配)、
 * meta=(false, 0, MAX)——回退落点的全部形状逐项断言(离线零 Bukkit)。
 * ★v1.18/36号(ADR-0024):SPI 清单随模式注册机制整链退场删除——本工厂改
 * <b>装配直引</b>的出厂回退工厂(无提供方归属、id() 覆写随接口收缩删除,
 * 原「SPI 恰发现」用例随之退场;模式 id 唯一来源 = build() 产出的聚合根自身)。
 */
class EmptyMatchPhaseFactoryTest {

    /** 形状断言:无参 build 产零组件 + 通配 + 全开人数窗(零配置面);
     *  id 断言改按 build() 产物(★v1.18/36号:工厂不再自报 id)。 */
    @Test
    void buildsZeroComponentWildcardPhaseWithOpenWindowMeta() {
        EmptyMatchPhaseFactory factory = new EmptyMatchPhaseFactory();

        MatchPhase phase = factory.build();
        assertEquals("limbo", phase.id(), "id = limbo(31 号;empty 与 Java 惯用词碰撞不可入禁词表)");
        assertTrue(phase.components().isEmpty(), "零组件表(占位模式无玩法行为)");
        assertTrue(phase.mapTags().isEmpty(), "mapTags 空 = 通配任意地图(31 号决策 B)");
        assertFalse(MatchPhaseMetadata.recordsHistory(phase.meta()), "占位等待不落史");
        assertEquals(0, MatchPhaseMetadata.minParticipants(phase.meta()), "下限 0:空名册可泊(force 豁免无需动用)");
        assertEquals(Integer.MAX_VALUE, MatchPhaseMetadata.maxParticipants(phase.meta()),
                "上限全开:兜任意名册(上限永不豁免,A4/防护③)");
        phase.verifyDependencies();      // 空表依赖校验天然通过(不抛即断言)
    }
}
