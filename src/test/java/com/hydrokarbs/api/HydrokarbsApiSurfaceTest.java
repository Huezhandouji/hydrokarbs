package com.hydrokarbs.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/**
 * 公共 API 冻结(★19;07 §7.2):反射冻结 9 方法集 + {@code SessionHandle} 6 法
 * 镜像冻结集(★v1.15/33 号起双清单),归一为 {@code "name(参数类型列表):返回类型"}
 * 规范串集合与清单常量<b>全等</b>——任何删/改签名即红,「只增不改」。
 *
 * <p>运营细则:新增方法 = 追加清单 + 单独说明动机与消费者;改签名 = 视同删+增,
 * 已有调用方同步改;删除先标 {@code @Deprecated} 一个发布周期;record 加字段
 * 无损但可在清单外补分量断言。
 *
 * <p>泛型实参经反射不可区分,由 {@code HydrokarbsApiImplTest} 补断言;战绩两方法
 * 随 ★v1.3/R1 悬置不在清单。各版本方法数沿革见 07 §7.2 与 22/24/25/26/31/33/37 号
 * 修正案;API_VERSION 常量与版本协商面已随 ★v1.14/32 号退场。★v1.15/33 号合法
 * 重录(ADR-0021):{@code switchPhase(sessionId,…)}/{@code joinSession}/
 * {@code leaveSession} 三法迁 {@code SessionHandle}(3 行删);四法返回类型改
 * 句柄——{@code createSession} 行重录,{@code sessionOf/session/sessions} 泛型
 * 实参变化不显于归一化行(反射盲区,ImplTest 承载),行面不动。
 * ★v1.18/36号合法重录(ADR-0024):模式注册机制整链退场——模式注册/摘除
 * 与模式目录两查共四钉随注册面删除(15 法 → 11 法),
 * 重录背书 = ADR-0024/36号修正案。★v1.19/37号合法重录(ADR-0025):
 * 会话组件显式注册两钉随贡献通道(通道一)整体退场删除(11 法 → 9 法),
 * 句柄镜像增 {@code addSessionComponent} 一钉(5 → 6 法),
 * 重录背书 = ADR-0025/37号修正案。★v1.21 懒加载增量(2026-11-23):
 * {@code launch()} 1 钉追加(9 法 → 10 法)——动机 = 插件 onEnable 不再装配,
 * 首次调用任意 api 方法就地装配(懒加载);消费者 = 第三方宿主(显式首启口)
 * 与框架装配闸(L0 网关 LazyHydrokarbsApi)。性质 = 「只增不改」增款,无删改。
 */
class HydrokarbsApiSurfaceTest {

    /** v7 冻结清单(10 行对 10 法;★v1.15/33 号:17 行 → 删 3 迁句柄、createSession 行重录;★v1.16/34 号:+leaveSession;★v1.18/36号:模式注册 4 钉删除,ADR-0024;★v1.19/37号:贡献注册 2 钉删除,ADR-0025;★v1.21 懒加载:+launch)。 */
    private static final Set<String> FROZEN = Set.of(
            // ── v1 面(7.1,2026-10-25;★v1.4 删两参 createSession;★v1.15/33 号
            //    switchPhase 迁 SessionHandle) ──────────────────────────────
            "sessionOf(java.util.UUID):java.util.Optional",                        // 查询(泛型实参 → SessionHandle,★v1.15)
            "session(java.lang.String):java.util.Optional",                        // 查询(同上)
            "sessions():java.util.List",                                           // 查询(同上)
            "launch():boolean",                                                    // 启动(★v1.21 懒加载:未装配 → 就地装配返 true;已装配 → false;首次调用任意方法隐式同闸)
            "maps():java.util.List",                                               // 目录(★v1.18/36号:模式目录 phases()/phase() 随注册面退场,ADR-0024)
            // ── 7.5 增量(v1.1 v2 面 + ★v1.2 v3 面;07 §7.1/19 §3/20 §2;
            //    ★v1.7 删 D4 能力标签 2 行;★v1.15/33 号 joinSession/leaveSession
            //    迁 SessionHandle) ──
            "subscribeSessionEvents(java.util.function.Consumer):"
                    + "com.hydrokarbs.api.EventSubscription",                      // D3 订阅(★43)
            "createSession(com.hydrokarbs.api.SessionRecipe):"
                    + "com.hydrokarbs.api.SessionHandle",                          // D14 通道二(★52;★v1.15 返句柄)
            "leaveSession(java.util.UUID):boolean",                               // 玩家域移出(★v1.16/34 号;KICK 立即移除,不在册 false)
            "registerMap(org.bukkit.plugin.Plugin,com.hydrokarbs.map.MapDefinition):"
                    + "com.hydrokarbs.api.view.MapInfo",                           // ★v1.2 地图注册(★54)
            "unregisterMap(org.bukkit.plugin.Plugin,java.lang.String):void");       // ★v1.2 地图摘除
            // ── ★v1.6 增量段(显式注册收敛)已空:模式两钉随 ★v1.18/36号 注册面退场,
            //    会话组件两钉随 ★v1.19/37号 贡献通道退场删除(ADR-0025;冻结面 11 法 → 9 法) ──

    /** SessionHandle 冻结清单(6 行对 6 法;★v1.15/33 号新增,冻结面镜像;★v1.19/37号:+addSessionComponent,ADR-0025)。 */
    private static final Set<String> HANDLE_FROZEN = Set.of(
            "sessionId():java.lang.String",                                        // 定位 id(纯值)
            "info():java.util.Optional",                                           // 组合式信息口(泛型实参 = SessionInfo)
            "join(java.util.UUID):com.hydrokarbs.engine.session.JoinResult",       // D2 成员(★42 会话侧形态)
            "leave(java.util.UUID,com.hydrokarbs.engine.session.LeaveReason):void",   // D2 成员(会话域守卫)
            "switchPhase(com.hydrokarbs.engine.session.MatchPhaseSelection,"
                    + "com.hydrokarbs.engine.session.Handoff):java.util.concurrent.CompletableFuture",   // 控制
            "addSessionComponent(com.hydrokarbs.engine.component.SessionComponent$Specification):void");   // ★v1.19/37号运行期附着口(ADR-0025)

    @Test
    void methodSetEqualsFrozenSurface() {
        Set<String> actual = Arrays.stream(HydrokarbsApi.class.getDeclaredMethods())
                .map(HydrokarbsApiSurfaceTest::signature)
                .collect(Collectors.toSet());
        assertEquals(FROZEN, actual,
                "HydrokarbsApi 方法集与冻结清单不符——「只增不改」(07-公共API §7.2;★19)。"
                        + "新增 = 追加清单并单独 PR 说明动机与消费者;删/改签名 = 破坏冻结面,驳回归位");
    }

    @Test
    void sessionHandleMethodSetEqualsFrozenSurface() {
        Set<String> actual = Arrays.stream(SessionHandle.class.getDeclaredMethods())
                .map(HydrokarbsApiSurfaceTest::signature)
                .collect(Collectors.toSet());
        assertEquals(HANDLE_FROZEN, actual,
                "SessionHandle 方法集与冻结清单不符——「只增不改」(★v1.15/33 号;ADR-0021;"
                        + "07-公共API §7.2 冻结面镜像)。新增 = 追加清单并单独 PR 说明"
                        + "动机与消费者;删/改签名 = 破坏冻结面,驳回归位");
    }

    /** 归一化:方法名(参数类型逗号串,声明序):返回类型(全 Class#getName)。 */
    private static String signature(Method method) {
        String params = Arrays.stream(method.getParameterTypes())
                .map(Class::getName)
                .collect(Collectors.joining(","));
        return method.getName() + "(" + params + "):" + method.getReturnType().getName();
    }
}
