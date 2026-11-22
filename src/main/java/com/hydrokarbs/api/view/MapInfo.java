package com.hydrokarbs.api.view;

/**
 * 地图快照:api 侧不可变 record(07 §7.1/§7.2 值对象行;数据源 = 纯静态
 * {@code MapDefinition},20-D1)。★v1.8 视图收缩:只留框架有消费面的字段;
 * ★v1.20 词料退场:{@code id} = 声明显式 id(不再由目录名派生),tags 字段随
 * 地图词料整体退场;{@code resetStrategy} 存声明枚举的 {@code name()}
 * (枚举不进冻结面,§0.5.3)。
 */
public record MapInfo(String id, String resetStrategy) {
}
