package com.hydrokarbs.engine.session;

/**
 * 模式切换的结果货币(§3.2;一种结果格式贯穿,错误语义统一)。
 *
 * <p><b>拒绝码恰 2 个</b>(★v3.1 冻结契约,沿革见 §0.5.3;★v1.18/36号/ADR-0024:
 * 原「目标模式 id 不在注册目录」码随注册机制消亡——目标模式改由直传工厂构建,
 * build 失败并入 {@link Reason#REJECTED_BY_TARGET_PHASE}):{@link Reason#SWITCH_IN_PROGRESS}
 * (切换中重入被拒)、{@link Reason#REJECTED_BY_TARGET_PHASE}(其余一切拒绝)。
 * 码表刻意收缩:细目是声明侧检查管线的内部词汇,不是切换契约的公共词汇;诊断信息一律走
 * {@link Rejected#detail()}(人读清单,只进日志与提示,不是可编程契约)。
 *
 * <p><b>{@link Succeeded#cause} 的语义</b>:携带触发本次切换的 {@link EndResult}——
 * 外部调用(含 force 强切)为 {@link EndResult#nowhere()},自动切换(结束请求驱动)
 * 为结束请求原样透传,调用方据此区分「主动切」与「打完自动切」。
 */
public sealed interface SwitchResult {

    /** 切换成功:会话 id + 来源/目标模式 id + 触发原因(§3.2 记录签名)。 */
    record Succeeded(SessionId session, String fromPhase, String toPhase, EndResult cause)
            implements SwitchResult {
    }

    /** 切换被拒:拒绝码(恰 2 个)+ 人读诊断清单。 */
    record Rejected(Reason code, String detail) implements SwitchResult {
    }

    /**
     * 拒绝码枚举(冻结契约,新增值须过设计评审;论证见本接口 javadoc)。
     * ★v1.18/36号/ADR-0024:删除原「目标不在注册目录」码(目标模式改由直传工厂
     * 构建,build 失败即目标侧拒绝,无需独立码),自此恰 2 个。
     */
    enum Reason {
        /** 会话正处于切换中,重入被拒(时序冲突,稍后重试)。 */
        SWITCH_IN_PROGRESS,
        /** 其余一切拒绝:目标侧(工厂构建/人数窗/依赖校验/地图适配/世界副本准备)或
         *  切换防护(最短驻留)不满足;detail 携带人读原因清单(★v1.7 起无能力校验)。 */
        REJECTED_BY_TARGET_PHASE
    }
}
