package com.hydrokarbs.phase.empty;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;

/**
 * 出厂兜底占位模式(31 号;★v1.18/36 号,ADR-0024:装配直引的出厂回退工厂):
 * 唯一职责 = <b>回退落点</b>——保证会话任何时刻有模式实例可泊(切换回退/首切失败
 * 共用同一落点;摘除回退随模式注册机制一并退场)。零组件、零配置面(仍受会话
 * 地图池过滤;★v1.20:模式侧地图标签通配口径随地图词料退场)、recordsHistory=false、人数窗
 * (0, {@link Integer#MAX_VALUE})——三键经 {@link MatchPhaseMetadata} 词料键声明;
 * force 只豁免人数下限、上限永不豁免(A4/防护③),上限全开才能兜任意名册;
 * displayName/description 走 Builder 缺省、icon 保持 null(消费方自理)。
 *
 * <p>id 取 {@code limbo}(悬置等待态)而非 empty:后者撞 Java 惯用词,进不了
 * 引擎禁词表(整行子串匹配测试)。SPI 清单/注册表已随 ★v1.18/36 号整体退场——
 * 本工厂由装配按 {@code session.fallback-enabled} 直引注入回退位,无提供方归属、
 * 无注册面,天然无摘除口(31 号 H 防摘语义由「装配直引」承接);每次切换 build
 * 新聚合,不再是注册期一次性单例。
 */
public final class EmptyMatchPhaseFactory implements MatchPhaseProvider {

    /** 出厂空模式 id(文案常量;模式 id 唯一来源 = build() 产出的聚合根自身,重复 id 防护随注册表消亡)。 */
    public static final String PHASE_ID = "limbo";

    /** 零组件占位模式(出厂空模式零配置面;每次调用产新聚合——★v1.18/36 号切换即建)。 */
    @Override
    public MatchPhase build() {
        return new MatchPhase.Builder(PHASE_ID)
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 0, Integer.MAX_VALUE).build())
                .build();
    }
}
