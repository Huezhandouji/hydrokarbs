package com.example.their;

import java.util.Set;

import net.kyori.adventure.text.Component;

import org.bukkit.Material;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;

/**
 * 第三方模式工厂:只有 Builder 声明,零生命周期代码(§13.4 落地版)。★v1.18/36 号:
 * 建会话/切换时直传的工厂(注册机制退场,无注册时序),每次调用 build 新聚合
 * (不可变数据+冻结 spec,廉价);模式 id 唯一来源 = build() 产出的聚合根自身。
 * 模式即产品:组件声明全是构造数据——本示例不挂阶段/结束判定组件,不自行发起
 * 结束;无显式去向的结束回落 {@code session.fallback-enabled}(★v1.13 引入,
 * ★v1.18/36 号键名由 fallback-mode 更名),以外部 switch 为主用法。
 * meta 词料键:recordsHistory=false + 人数窗 1~16(经 {@link MatchPhaseMetadata}
 * 约定键);mapTags 用中性 tag {@code demo}
 * (按 tags 交集解析,§12.2);模式参数(若有)由提供方自读自管;框架不供给配置。
 */
public final class TheirPhaseFactory implements MatchPhaseProvider {

    /** 本样例模式 id(build() 产物的标识;★v1.18/36 号:注册表已退场,不再作收录键)。 */
    public static final String PHASE_ID = "their_mode";

    @Override
    public MatchPhase build() {
        return new MatchPhase.Builder(PHASE_ID)
                .displayName(Component.text("Their Mode"))
                .icon(Material.BELL)
                .mapTags(Set.of("demo"))
                .metadata(MatchPhaseMetadata.addTo(new AttributeBag.Builder(), false, 1, 16).build())
                .addComponent("banner", new TheirBannerComponent.Spec())
                .build();
    }
}
