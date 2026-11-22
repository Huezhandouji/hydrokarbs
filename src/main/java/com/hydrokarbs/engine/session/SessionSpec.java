package com.hydrokarbs.engine.session;

import java.util.List;
import java.util.Objects;

import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;

/**
 * 会话声明:初始模式、地图策略与会话级组件表(§3.1;★v4-D4)。
 *
 * <p>纯数据,由<b>宿主构造</b>。★v1.18/36号/ADR-0024:{@code initialPhase} 是模式
 * 工厂(直传,原字符串 id 载体随注册机制退场)——Session 自身不调它(调用是切换 A1
 * 对工厂的 build);它是每会话首切换目标,{@code null} = 未配置(原「空串」位的
 * 等价裁决:不发起注定失败的首切,与首切失败同路 WARN + 泊回退——31号「不再无
 * 实例驻留」口径不变),引擎不认识任何具体模式 id;
 * {@code mapPool} 亦由宿主给。
 *
 * <p><b>★v4-D4 组件表</b>:<b>有序 = 装配序 = 派发序</b>(声明序纪律);由宿主
 * 组装时构建,<b>模式无权注册/增删会话级组件</b>。传入即冻结:构造防御性拷贝 +
 * 不可变视图(可变声明经装配期 {@code freeze()} 收口,共享 SPEC 常量跨会话互不串改)。
 */
public record SessionSpec(SessionId id, MatchPhaseProvider initialPhase, List<String> mapPool,
                          List<SessionComponent.Specification<?>> sessionComponents) {

    /** 三参便捷构造(无会话组件;既有调用零迁移:rotation 拓扑/测试桩同此口径)。 */
    public SessionSpec(SessionId id, MatchPhaseProvider initialPhase, List<String> mapPool) {
        this(id, initialPhase, mapPool, List.of());
    }

    public SessionSpec {
        Objects.requireNonNull(id, "id");
        // ★v1.18/36号:initialPhase 允许 null——null = 初始模式未配置(原「空串」位随
        // 字符串载体消亡后的等价裁决:与首切失败同路 WARN + 泊回退,31号「不再无实例
        // 驻留」口径不变);非 null 工厂产出坏模板由切换 A1 拒后泊回退,零特判。
        Objects.requireNonNull(sessionComponents, "sessionComponents");
        mapPool = List.copyOf(mapPool);
        sessionComponents = List.copyOf(sessionComponents);
    }
}
