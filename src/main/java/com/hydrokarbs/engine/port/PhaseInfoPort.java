package com.hydrokarbs.engine.port;

import com.hydrokarbs.engine.AttributeBag;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;

import java.util.List;

/**
 * 模式模板只读信息面:实例组件经 {@code svc().phaseInfo()} 读本实例的模式声明
 * (id/名称/描述/图标/meta(AttributeBag,缺席键 = 中性缺省))(02-核心概念 §2.5)。
 *
 * <p>成员与 {@code MatchPhase} 的只读访问器同名对齐;只读,不暴露组件表。
 * ★v1.18/36号(ADR-0024)更名:原名与已退场的 api 视图层模式快照类同词根
 * (门禁违禁词根随该快照类退场清零),本端口存活如常仅更名,语义与成员面不变。
 * ★v1.20(地图显式 id 与词料退场):模式侧地图标签成员随该机制删除;
 * meta() 为模式元数据词料容器,与地图声明词料无涉,保留如常。
 */
public interface PhaseInfoPort {

    String id();

    Component displayName();

    List<Component> description();

    /** 入口牌子/GUI 图标;未声明时为 null。 */
    Material icon();

    AttributeBag meta();
}
