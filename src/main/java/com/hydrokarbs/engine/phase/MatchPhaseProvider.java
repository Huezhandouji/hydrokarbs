package com.hydrokarbs.engine.phase;

/**
 * 模式工厂接口(07-公共API §7.2;13-扩展步骤 §13.4)。★v1.18/36号/ADR-0024:
 * 注册机制整链退场,本接口改为<b>切换/建会话时直传的工厂</b>——调用方传入,引擎不查表。
 * 聚合根 {@link MatchPhase} 是 final 类,Builder 即声明语言,本接口即 SPI;
 * 每次切换 build 新聚合(不可变数据 + 冻结 spec,廉价);参照实现:{@code examples/TheirPlugin}。
 *
 * <p><b>模式 id 唯一来源 = build() 产出的聚合根自身</b>(工厂不再自报 id;重复 id
 * 防护随注册目录消亡——跨插件各自持同 id 工厂互不干扰,合法)。build() 抛异常 =
 * 本次切换 A1 拒(「目标模式构建失败」),旧实例毫发无损。
 *
 * <p><b>A9 三限制(§0.2-A9)</b>:build() 后不可变;不可追加/改组件表;要变体就另持工厂。
 *
 * <p><b>依赖白名单(§13.4)</b>:① {@code com.hydrokarbs.api};② engine 契约
 * ({@code engine.phase}/{@code engine.session} 值类型、两级组件基类);
 * ③ L3 组件公开 {@code Specification}。<b>组件抛异常只隔离自己的实例</b>(§3.1)。
 */
@FunctionalInterface
public interface MatchPhaseProvider {

    /** 造聚合根(切换/建会话时由引擎调用;模式参数由提供方自读自管)。 */
    MatchPhase build();
}
