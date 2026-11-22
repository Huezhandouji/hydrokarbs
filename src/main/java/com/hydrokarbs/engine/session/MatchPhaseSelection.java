package com.hydrokarbs.engine.session;

import java.util.Objects;
import java.util.Optional;

import com.hydrokarbs.engine.phase.MatchPhaseProvider;

/**
 * 目标模式选择:切换指令的「下一站」描述(03-会话与模式切换 §3.2)。
 * ★v1.18/36号/ADR-0024:目标模式由直传工厂 {@code provider} 表达(注册/查表口径
 * 退场);mapId 为空 → 经地图挑选策略挑一张(★v1.20:模式侧地图标签过滤随地图
 * 词料退场,候选只由会话地图池裁剪);引擎对
 * 「下一站」零理解,投票/轮换/管理员指定只是产出本类型的不同上游。force 显式豁免
 * 人数窗下限等防护(调用方显式选择,走 review 条款)。
 */
public record MatchPhaseSelection(MatchPhaseProvider provider, Optional<String> mapId, boolean force) {

    /** 单参工厂:只指定模式,不带地图、不带豁免。 */
    public static MatchPhaseSelection of(MatchPhaseProvider provider) {
        return new MatchPhaseSelection(provider, Optional.empty(), false);
    }

    public MatchPhaseSelection {
        // ★v1.18/36号:provider 必填(直传工厂是目标模式的唯一载体);mapId 可空、force 默认否。
        Objects.requireNonNull(provider, "provider");
    }
}
