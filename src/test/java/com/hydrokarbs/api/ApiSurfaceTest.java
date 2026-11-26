package com.hydrokarbs.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.component.MatchPhaseComponent;
import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEvent;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus;
import com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort;
import com.hydrokarbs.engine.event.SessionEvent;
import com.hydrokarbs.engine.event.SessionEventBus;
import com.hydrokarbs.engine.instance.MatchPhaseInstanceView;
import com.hydrokarbs.engine.instance.Participant;
import com.hydrokarbs.engine.phase.MatchPhase;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;
import com.hydrokarbs.engine.port.JoinAdmission;
import com.hydrokarbs.engine.port.JoinContext;
import com.hydrokarbs.engine.port.JoinDecision;
import com.hydrokarbs.engine.port.MatchPhaseInstanceAccess;
import com.hydrokarbs.engine.port.MatchPhaseInstancePort;
import com.hydrokarbs.engine.port.MatchPhaseInstanceServices;
import com.hydrokarbs.engine.port.SessionEventPort;
import com.hydrokarbs.engine.port.SessionPort;
import com.hydrokarbs.engine.port.SessionServices;
import com.hydrokarbs.engine.port.SessionView;
import com.hydrokarbs.engine.session.DissolveReason;
import com.hydrokarbs.engine.session.EndResult;
import com.hydrokarbs.engine.session.Handoff;
import com.hydrokarbs.engine.session.HandoffView;
import com.hydrokarbs.engine.session.JoinResult;
import com.hydrokarbs.engine.session.LeaveReason;
import com.hydrokarbs.engine.session.MatchPhaseSelection;
import com.hydrokarbs.engine.session.SessionId;
import com.hydrokarbs.engine.session.SwitchResult;
import com.hydrokarbs.engine.session.TransitionIntent;
import com.hydrokarbs.component.endgate.EndCondition;
import com.hydrokarbs.component.endgate.EndGateComponent;
import com.hydrokarbs.component.endgate.GateVerdict;
import com.hydrokarbs.component.endgate.MatchOutcome;
import com.hydrokarbs.component.phase.PhaseChanged;
import com.hydrokarbs.component.phase.PhaseComponent;
import com.hydrokarbs.component.phase.PhaseSpec;
import com.hydrokarbs.component.rule.Rule;
import com.hydrokarbs.component.rule.RuleBookComponent;
import com.hydrokarbs.component.rule.RuleContext;
import com.hydrokarbs.component.session.EmptyArenaComponent;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.api.view.MapInfo;
import com.hydrokarbs.api.view.SessionInfo;

/**
 * API 编译面封闭(★44;07 §7.2):双断言——①{@code HydrokarbsApi} 签名只引用
 * 白名单类型 + JDK + Bukkit/Adventure 平台原语;②白名单公开签名<b>只增不改</b>
 * (反射快照与 {@link #BASELINE} 全等;删/改即红,新增须追加基线行并说明)。
 *
 * <p>白名单逐包清单与出处见 {@link #WHITELIST} 行内注释(07 §7.2/19-D6 口径,
 * 新增条目须同步注释出处)。永不导出的反面清单:SessionService 族、EngineTicker、
 * WorldPort、两 Registry 族、bridge 包、SessionSpec(19-D14)、各 Impl——由断言①
 * 间接守卫,直改公开面归 review 条款(★49)。编译器生成面(equals/hashCode/
 * toString/values/valueOf)一并入册。
 */
class ApiSurfaceTest {

    /** 白名单逐包清单(出处见类注;顺序 = 注释块序,无语义)。 */
    private static final List<Class<?>> WHITELIST = List.of(
            // ── api/**(07 §7.1 全部公开类型;★v1.6 起 SessionComponentProvider 出册;
            //    ★v1.15/33 号 SessionHandle 入册——控制面句柄,ADR-0021;
            //    ★v1.18/36号:模式快照视图出册——模式目录随注册面退场,ADR-0024) ──
            HydrokarbsApi.class, EventSubscription.class, SessionRecipe.class,
            SessionHandle.class,
            SessionEventView.class,
            SessionEventView.Created.class, SessionEventView.MemberJoined.class,
            SessionEventView.MemberLeft.class, SessionEventView.MemberReconnected.class,
            SessionEventView.PhaseSwitchStarted.class, SessionEventView.PhaseSwitchCompleted.class,
            SessionEventView.Dissolved.class, SessionEventView.ComponentQuarantined.class,
            SessionInfo.class, MapInfo.class,
            // ── engine.phase/**(19-D6;★v1.13/31 号:DefaultTransition 出册) ──
            MatchPhase.class, MatchPhase.Builder.class, MatchPhase.ComponentEntry.class,
            MatchPhaseMetadata.class, MatchPhaseProvider.class,
            // ── 两级组件基类 + Specification/Snapshot/Factory(不含 Registry,19-D6) ──
            MatchPhaseComponent.class, MatchPhaseComponent.Specification.class,
            MatchPhaseComponent.Specification.Snapshot.class, MatchPhaseComponent.Factory.class,
            SessionComponent.class, SessionComponent.Specification.class,
            SessionComponent.Specification.Snapshot.class, SessionComponent.Factory.class,
            // ── engine.session 值类型(D6 九件 + HandoffView 签名闭包;SessionSpec 不在册,19-D14;
            //    ★v1.17/35 号:MatchPhaseConfig 随模式配置面退场出册) ──
            Handoff.class, Handoff.Key.class, Handoff.Builder.class, HandoffView.class,
            EndResult.class, TransitionIntent.class, MatchPhaseSelection.class,
            SwitchResult.class, SwitchResult.Succeeded.class, SwitchResult.Rejected.class,
            SwitchResult.Reason.class, JoinResult.class, JoinResult.Joined.class,
            JoinResult.Rejected.class, LeaveReason.class, DissolveReason.class,
            SessionId.class,
            // ── engine.port 契约(19-D6 + JoinContext/JoinDecision 签名闭包;
            //    AttributeBag 实为 engine 根,模式词料容器——★v1.20 地图侧词料
            //    退场,留册因模式侧 MatchPhaseMetadata 仍用) ──
            MatchPhaseInstanceServices.class, MatchPhaseInstancePort.class,
            SessionServices.class, SessionPort.class, MatchPhaseInstanceAccess.class,
            SessionView.class, JoinAdmission.class, JoinContext.class,
            JoinDecision.class, JoinDecision.Kind.class, AttributeBag.class,
            AttributeBag.Key.class, AttributeBag.Builder.class,
            // ── engine.event/**(19-D6 整包口径) ──
            SessionEvent.class, SessionEvent.SessionCreated.class,
            SessionEvent.MemberJoined.class, SessionEvent.MemberLeft.class,
            SessionEvent.MemberReconnected.class, SessionEvent.PhaseSwitchStarted.class,
            SessionEvent.PhaseSwitchCompleted.class, SessionEvent.SessionDissolved.class,
            SessionEvent.SessionComponentQuarantined.class, SessionEventPort.class,
            SessionEventBus.class, MatchPhaseInstanceEvent.class,
            MatchPhaseInstanceEvent.Structural.class, MatchPhaseInstanceEvent.MatchPhaseInstanceStarted.class,
            MatchPhaseInstanceEvent.MatchPhaseInstanceEnded.class, MatchPhaseInstanceEvent.ParticipantJoined.class,
            MatchPhaseInstanceEvent.ParticipantLeft.class, MatchPhaseInstanceEvent.ParticipantSpawned.class,
            MatchPhaseInstanceEvent.ParticipantKilled.class, MatchPhaseInstanceEvent.Custom.class,
            MatchPhaseInstanceEventPort.class, MatchPhaseInstanceEventBus.class,
            // ── engine.instance 只读视图(component/ 数据件签名闭包补充) ──
            MatchPhaseInstanceView.class, Participant.class,
            // ── component/** 公开数据件与事件类型(19-D6) ──
            EndCondition.class, GateVerdict.class, MatchOutcome.class, MatchOutcome.Kind.class,
            EndGateComponent.class, EndGateComponent.Spec.class, PhaseChanged.class,
            PhaseSpec.class, PhaseSpec.Kind.class, PhaseComponent.class, PhaseComponent.Spec.class,
            PhaseComponent.PhaseCountdown.class, Rule.class, RuleContext.class,
            RuleBookComponent.class, RuleBookComponent.Spec.class,
            EmptyArenaComponent.class, EmptyArenaComponent.Spec.class,
            // ── map/ 读面(19-D6;registerMap 签名必需;★v1.8 瘦身后
            //    Bounds/RegionSet/NamedRegion/SpawnPoint/InteractPoint 随瘦身出册;
            //    ★v1.20 词料退场:显式 id 三分量,metadata/TAGS/tags 成员删除) ──
            MapDefinition.class);

    // ── 断言 ①:HydrokarbsApi 签名零非白名单类型(★44 前半) ────────────────

    @Test
    void apiMethodSignaturesReferenceOnlyWhitelistTypes() {
        for (Method method : HydrokarbsApi.class.getDeclaredMethods()) {
            assertReferencedTypesAllowed(method.getName() + " 返回", method.getGenericReturnType());
            for (Type parameter : method.getGenericParameterTypes()) {
                assertReferencedTypesAllowed(method.getName() + " 参数", parameter);
            }
        }
    }

    /** 递归展开泛型(ParemterizedType/数组/通配符/类型变量),逐叶类型判定允许集。 */
    private static void assertReferencedTypesAllowed(String where, Type type) {
        if (type instanceof Class<?> raw) {
            assertTrue(isAllowed(raw), where + " 引用非白名单类型: " + raw.getName()
                    + "(★44;白名单见本测试类注,新增面 = 同步扩白名单 + PR 说明)");
            return;
        }
        if (type instanceof ParameterizedType parameterized) {
            assertReferencedTypesAllowed(where, parameterized.getRawType());
            for (Type argument : parameterized.getActualTypeArguments()) {
                assertReferencedTypesAllowed(where, argument);
            }
            return;
        }
        if (type instanceof java.lang.reflect.GenericArrayType array) {
            assertReferencedTypesAllowed(where, array.getGenericComponentType());
            return;
        }
        // ★v1.6 技术修正(命题不变、非放宽):通配符/类型变量无「类型名」可判,
        // 递归其上界——上界引用类型仍须过白名单(例 = SessionRecipe#extraComponents
        // 分量的 List<SessionComponent.Specification<?>>;★v1.19/37号:原例随
        // 贡献通道退场,换存续签名重述)。
        if (type instanceof java.lang.reflect.WildcardType wildcard) {
            for (Type bound : wildcard.getUpperBounds()) {
                assertReferencedTypesAllowed(where, bound);
            }
            for (Type bound : wildcard.getLowerBounds()) {
                assertReferencedTypesAllowed(where, bound);
            }
            return;
        }
        if (type instanceof java.lang.reflect.TypeVariable<?> variable) {
            for (Type bound : variable.getBounds()) {
                assertReferencedTypesAllowed(where, bound);
            }
            return;
        }
        throw new AssertionError(where + " 出现未支持的反射形态: " + type);
    }

    /** 允许集:白名单 ∪ JDK(java./javax.)∪ Bukkit/Adventure 平台原语 ∪ 基本类型。 */
    private static boolean isAllowed(Class<?> type) {
        if (type.isPrimitive()) {
            return true;
        }
        String name = type.getName();
        if (name.startsWith("java.") || name.startsWith("javax.")) {
            return true;                            // JDK
        }
        if (name.startsWith("org.bukkit.") || name.startsWith("net.kyori.")
                || name.startsWith("io.papermc.")) {
            return true;                            // Paper 平台原语(Plugin/Material/Component)
        }
        return WHITELIST.contains(type);
    }

    // ── 断言 ②:白名单公开签名快照只增不改(★44 后半;首建基线 2026-10-25) ──

    /** 首建快照文本(2026-10-25);各版本快照重录沿革见 24/25/26/30/31/32/33 号修正案;
     *  本次 = ★v1.15/33 号(ADR-0021):三法迁 SessionHandle(3 行删)、createSession
     *  返回句柄(1 行重录)、SessionHandle 公开面 5 行新增(接口无 equals/hashCode
     *  合成公开行);sessionOf/session/sessions 泛型实参变化不显于快照行(getReturnType
     *  归一盲区,HydrokarbsApiImplTest 补断言),行面不动。SessionInfo 行不动。
     *  ★v1.16/34 号增量:HydrokarbsApi#leaveSession(UUID):boolean 1 行追加。
     *  ★v1.17/35 号增量:模式配置面退场——MatchPhaseConfig 出册(4 行删)、
     *  MatchPhaseInstanceView#cfg()/MatchPhaseInstancePort#cfg() 2 行删、
     *  checkMap/createInstance/build 无参化或单参化 3 行重录、
     *  ComponentEntry#mapCheck() 返回 BiFunction→Function 1 行重录。
     *  ★v1.18/36号增量(ADR-0024):模式注册机制整链退场——HydrokarbsApi 模式注册
     *  4 行删(注册/摘除/目录两查,15 法 → 11 法)、模式快照视图整类出册(10 行删)、
     *  工厂自报 id 法 1 行删、实例级切换入口法 1 行删(实例组件切换口退场)、
     *  拒绝码「目标不在册」1 行删(码表恰 2 个)、
     *  SessionRecipe#initialPhase/of 与 MatchPhaseSelection#provider/of 工厂直传
     *  4 行重录、SessionCreated#initialPhaseId/of 2 行删改(事件载荷瘦身)、
     *  聚合根地图标签判据法 1 行追加(31 号决策 B 谓词迁入聚合根,基线 9 法 → 10 法)、
     *  模式模板只读端口随词根清零更名 → Access#/Services#phaseInfo 返回类型 2 行重录
     *  (原名含已退场 api 视图快照同词根,门禁违禁词根清零;终审钦点,端口存活仅更名)。
     *  重录背书 = ADR-0024/36号修正案。
     *  ★v1.19/37号增量(ADR-0025):会话组件贡献通道(通道一)退场——HydrokarbsApi
     *  注册/摘除两法 2 行删(11 法 → 9 法)、SessionHandle#addSessionComponent
     *  附着口 1 行追加(句柄 5 → 6 法)。重录背书 = ADR-0025/37号修正案。
     *  ★v1.20 词料退场增量(地图显式 id 与词料退场):MapInfo#tags 1 行删
     *  (record 收缩两分量)、聚合根地图标签访问器与判据法 2 行删与
     *  Builder 地图标签装配法 1 行删(模式↔地图标签判据整链退场,聚合根公开面 10 法 → 8 法)、
 *  MapDefinition#TAGS/#metadata/#tags 3 行删(地图词料整体退场;#id 行签名不变,
 *  显式 id 仍是第一分量,原行保留);MapRegistry 不在白名单,无基线行可删
 *  (按标签查表法删除不显于本面)。基线行净删 7。
 *  ★v1.21 懒加载增量(2026-11-23):HydrokarbsApi#launch():boolean 1 行追加
 *  (9 法 → 10 法;懒装配显式首启口,装配闸 = L0 网关 LazyHydrokarbsApi,
 *  返回 boolean = JDK 类型,免扩白名单)。
 *  由 {@code snapshotLines()} 同算法生成后粘贴;须先于 BASELINE 声明。 */
    private static final String BASELINE_TEXT = """
com.hydrokarbs.api.EventSubscription#close():void
com.hydrokarbs.api.HydrokarbsApi#createSession(com.hydrokarbs.api.SessionRecipe):com.hydrokarbs.api.SessionHandle
com.hydrokarbs.api.HydrokarbsApi#launch():boolean
com.hydrokarbs.api.HydrokarbsApi#leaveSession(java.util.UUID):boolean
com.hydrokarbs.api.HydrokarbsApi#maps():java.util.List
com.hydrokarbs.api.HydrokarbsApi#registerMap(org.bukkit.plugin.Plugin,com.hydrokarbs.map.MapDefinition):com.hydrokarbs.api.view.MapInfo
com.hydrokarbs.api.HydrokarbsApi#session(java.lang.String):java.util.Optional
com.hydrokarbs.api.HydrokarbsApi#sessionOf(java.util.UUID):java.util.Optional
com.hydrokarbs.api.HydrokarbsApi#sessions():java.util.List
com.hydrokarbs.api.HydrokarbsApi#subscribeSessionEvents(java.util.function.Consumer):com.hydrokarbs.api.EventSubscription
com.hydrokarbs.api.HydrokarbsApi#unregisterMap(org.bukkit.plugin.Plugin,java.lang.String):void
com.hydrokarbs.api.SessionEventView#tick():long
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#cause():java.lang.String
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#componentId():java.lang.String
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#hashCode():int
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#tick():long
com.hydrokarbs.api.SessionEventView$ComponentQuarantined#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$Created#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$Created#hashCode():int
com.hydrokarbs.api.SessionEventView$Created#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$Created#tick():long
com.hydrokarbs.api.SessionEventView$Created#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$Dissolved#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$Dissolved#hashCode():int
com.hydrokarbs.api.SessionEventView$Dissolved#reason():java.lang.String
com.hydrokarbs.api.SessionEventView$Dissolved#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$Dissolved#tick():long
com.hydrokarbs.api.SessionEventView$Dissolved#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$MemberJoined#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$MemberJoined#hashCode():int
com.hydrokarbs.api.SessionEventView$MemberJoined#player():java.util.UUID
com.hydrokarbs.api.SessionEventView$MemberJoined#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$MemberJoined#tick():long
com.hydrokarbs.api.SessionEventView$MemberJoined#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$MemberLeft#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$MemberLeft#hashCode():int
com.hydrokarbs.api.SessionEventView$MemberLeft#player():java.util.UUID
com.hydrokarbs.api.SessionEventView$MemberLeft#reason():java.lang.String
com.hydrokarbs.api.SessionEventView$MemberLeft#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$MemberLeft#tick():long
com.hydrokarbs.api.SessionEventView$MemberLeft#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$MemberReconnected#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$MemberReconnected#hashCode():int
com.hydrokarbs.api.SessionEventView$MemberReconnected#player():java.util.UUID
com.hydrokarbs.api.SessionEventView$MemberReconnected#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$MemberReconnected#tick():long
com.hydrokarbs.api.SessionEventView$MemberReconnected#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#from():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#hashCode():int
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#ok():boolean
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#tick():long
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#to():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchCompleted#toString():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#from():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#hashCode():int
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#tick():long
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#to():java.lang.String
com.hydrokarbs.api.SessionEventView$PhaseSwitchStarted#toString():java.lang.String
com.hydrokarbs.api.SessionHandle#addSessionComponent(com.hydrokarbs.engine.component.SessionComponent$Specification):void
com.hydrokarbs.api.SessionHandle#info():java.util.Optional
com.hydrokarbs.api.SessionHandle#join(java.util.UUID):com.hydrokarbs.engine.session.JoinResult
com.hydrokarbs.api.SessionHandle#leave(java.util.UUID,com.hydrokarbs.engine.session.LeaveReason):void
com.hydrokarbs.api.SessionHandle#sessionId():java.lang.String
com.hydrokarbs.api.SessionHandle#switchPhase(com.hydrokarbs.engine.session.MatchPhaseSelection,com.hydrokarbs.engine.session.Handoff):java.util.concurrent.CompletableFuture
com.hydrokarbs.api.SessionRecipe#equals(java.lang.Object):boolean
com.hydrokarbs.api.SessionRecipe#extraComponents():java.util.List
com.hydrokarbs.api.SessionRecipe#hashCode():int
com.hydrokarbs.api.SessionRecipe#initialMapId():java.util.Optional
com.hydrokarbs.api.SessionRecipe#initialPhase():com.hydrokarbs.engine.phase.MatchPhaseProvider
com.hydrokarbs.api.SessionRecipe#mapPool():java.util.List
com.hydrokarbs.api.SessionRecipe#of(com.hydrokarbs.engine.phase.MatchPhaseProvider,java.lang.String):com.hydrokarbs.api.SessionRecipe
com.hydrokarbs.api.SessionRecipe#toString():java.lang.String
com.hydrokarbs.api.view.MapInfo#equals(java.lang.Object):boolean
com.hydrokarbs.api.view.MapInfo#hashCode():int
com.hydrokarbs.api.view.MapInfo#id():java.lang.String
com.hydrokarbs.api.view.MapInfo#resetStrategy():java.lang.String
com.hydrokarbs.api.view.MapInfo#toString():java.lang.String
com.hydrokarbs.api.view.SessionInfo#equals(java.lang.Object):boolean
com.hydrokarbs.api.view.SessionInfo#hashCode():int
com.hydrokarbs.api.view.SessionInfo#mapId():java.lang.String
com.hydrokarbs.api.view.SessionInfo#members():java.util.List
com.hydrokarbs.api.view.SessionInfo#phaseId():java.lang.String
com.hydrokarbs.api.view.SessionInfo#sessionId():java.lang.String
com.hydrokarbs.api.view.SessionInfo#state():java.lang.String
com.hydrokarbs.api.view.SessionInfo#toString():java.lang.String
com.hydrokarbs.component.endgate.EndCondition#evaluate(com.hydrokarbs.engine.instance.MatchPhaseInstanceView):java.util.Optional
com.hydrokarbs.component.endgate.EndCondition#priority():int
com.hydrokarbs.component.endgate.EndGateComponent#HANDOFF_OUTCOME:com.hydrokarbs.engine.session.Handoff$Key
com.hydrokarbs.component.endgate.EndGateComponent#onHandoff(com.hydrokarbs.engine.session.Handoff$Builder):void
com.hydrokarbs.component.endgate.EndGateComponent#outcome():java.util.Optional
com.hydrokarbs.component.endgate.EndGateComponent#update():void
com.hydrokarbs.component.endgate.EndGateComponent$Spec#create(java.lang.String,com.hydrokarbs.engine.port.MatchPhaseInstanceServices):com.hydrokarbs.component.endgate.EndGateComponent
com.hydrokarbs.component.endgate.GateVerdict#equals(java.lang.Object):boolean
com.hydrokarbs.component.endgate.GateVerdict#hashCode():int
com.hydrokarbs.component.endgate.GateVerdict#intent():java.util.Optional
com.hydrokarbs.component.endgate.GateVerdict#outcome():com.hydrokarbs.component.endgate.MatchOutcome
com.hydrokarbs.component.endgate.GateVerdict#toString():java.lang.String
com.hydrokarbs.component.endgate.MatchOutcome#equals(java.lang.Object):boolean
com.hydrokarbs.component.endgate.MatchOutcome#hashCode():int
com.hydrokarbs.component.endgate.MatchOutcome#kind():com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome#reason():java.lang.String
com.hydrokarbs.component.endgate.MatchOutcome#toString():java.lang.String
com.hydrokarbs.component.endgate.MatchOutcome#winnerId():java.lang.String
com.hydrokarbs.component.endgate.MatchOutcome$Kind#ABORTED:com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome$Kind#DRAW:com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome$Kind#NEXT:com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome$Kind#WIN:com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome$Kind#valueOf(java.lang.String):com.hydrokarbs.component.endgate.MatchOutcome$Kind
com.hydrokarbs.component.endgate.MatchOutcome$Kind#values():[Lcom.hydrokarbs.component.endgate.MatchOutcome$Kind;
com.hydrokarbs.component.phase.PhaseChanged#elapsedTicks():long
com.hydrokarbs.component.phase.PhaseChanged#equals(java.lang.Object):boolean
com.hydrokarbs.component.phase.PhaseChanged#fromPhaseId():java.lang.String
com.hydrokarbs.component.phase.PhaseChanged#hashCode():int
com.hydrokarbs.component.phase.PhaseChanged#occurredAtMillis():long
com.hydrokarbs.component.phase.PhaseChanged#tick():int
com.hydrokarbs.component.phase.PhaseChanged#toPhaseId():java.lang.String
com.hydrokarbs.component.phase.PhaseChanged#toString():java.lang.String
com.hydrokarbs.component.phase.PhaseComponent#countdown():java.util.Optional
com.hydrokarbs.component.phase.PhaseComponent#currentExpired():boolean
com.hydrokarbs.component.phase.PhaseComponent#currentId():java.lang.String
com.hydrokarbs.component.phase.PhaseComponent#jump(java.lang.String):void
com.hydrokarbs.component.phase.PhaseComponent#start():void
com.hydrokarbs.component.phase.PhaseComponent#update():void
com.hydrokarbs.component.phase.PhaseComponent$PhaseCountdown#equals(java.lang.Object):boolean
com.hydrokarbs.component.phase.PhaseComponent$PhaseCountdown#hashCode():int
com.hydrokarbs.component.phase.PhaseComponent$PhaseCountdown#remainingTicks():int
com.hydrokarbs.component.phase.PhaseComponent$PhaseCountdown#toString():java.lang.String
com.hydrokarbs.component.phase.PhaseComponent$PhaseCountdown#totalTicks():int
com.hydrokarbs.component.phase.PhaseComponent$Spec#create(java.lang.String,com.hydrokarbs.engine.port.MatchPhaseInstanceServices):com.hydrokarbs.component.phase.PhaseComponent
com.hydrokarbs.component.phase.PhaseSpec#durationTicks():java.lang.Integer
com.hydrokarbs.component.phase.PhaseSpec#entryWhen():java.util.function.Predicate
com.hydrokarbs.component.phase.PhaseSpec#equals(java.lang.Object):boolean
com.hydrokarbs.component.phase.PhaseSpec#hashCode():int
com.hydrokarbs.component.phase.PhaseSpec#id():java.lang.String
com.hydrokarbs.component.phase.PhaseSpec#kind():com.hydrokarbs.component.phase.PhaseSpec$Kind
com.hydrokarbs.component.phase.PhaseSpec#toString():java.lang.String
com.hydrokarbs.component.phase.PhaseSpec$Kind#AWAIT:com.hydrokarbs.component.phase.PhaseSpec$Kind
com.hydrokarbs.component.phase.PhaseSpec$Kind#TIMED:com.hydrokarbs.component.phase.PhaseSpec$Kind
com.hydrokarbs.component.phase.PhaseSpec$Kind#valueOf(java.lang.String):com.hydrokarbs.component.phase.PhaseSpec$Kind
com.hydrokarbs.component.phase.PhaseSpec$Kind#values():[Lcom.hydrokarbs.component.phase.PhaseSpec$Kind;
com.hydrokarbs.component.rule.Rule#equals(java.lang.Object):boolean
com.hydrokarbs.component.rule.Rule#hashCode():int
com.hydrokarbs.component.rule.Rule#id():java.lang.String
com.hydrokarbs.component.rule.Rule#then():java.util.function.Consumer
com.hydrokarbs.component.rule.Rule#toString():java.lang.String
com.hydrokarbs.component.rule.Rule#trigger():java.util.function.Predicate
com.hydrokarbs.component.rule.Rule#when():java.util.function.Predicate
com.hydrokarbs.component.rule.RuleBookComponent#onEvent(com.hydrokarbs.engine.event.MatchPhaseInstanceEvent):void
com.hydrokarbs.component.rule.RuleBookComponent$Spec#create(java.lang.String,com.hydrokarbs.engine.port.MatchPhaseInstanceServices):com.hydrokarbs.component.rule.RuleBookComponent
com.hydrokarbs.component.rule.RuleContext#event():com.hydrokarbs.engine.event.MatchPhaseInstanceEvent
com.hydrokarbs.component.rule.RuleContext#eventAs(java.lang.Class):com.hydrokarbs.engine.event.MatchPhaseInstanceEvent
com.hydrokarbs.component.session.EmptyArenaComponent#dissolveRequested():boolean
com.hydrokarbs.component.session.EmptyArenaComponent#emptyTicks():long
com.hydrokarbs.component.session.EmptyArenaComponent#start():void
com.hydrokarbs.component.session.EmptyArenaComponent#stop():void
com.hydrokarbs.component.session.EmptyArenaComponent#update():void
com.hydrokarbs.component.session.EmptyArenaComponent$Spec#afterTicks():long
com.hydrokarbs.component.session.EmptyArenaComponent$Spec#create(java.lang.String,com.hydrokarbs.engine.port.SessionServices):com.hydrokarbs.component.session.EmptyArenaComponent
com.hydrokarbs.engine.AttributeBag#empty():com.hydrokarbs.engine.AttributeBag
com.hydrokarbs.engine.AttributeBag#get(com.hydrokarbs.engine.AttributeBag$Key):java.util.Optional
com.hydrokarbs.engine.AttributeBag#getOrDefault(com.hydrokarbs.engine.AttributeBag$Key,java.lang.Object):java.lang.Object
com.hydrokarbs.engine.AttributeBag#has(com.hydrokarbs.engine.AttributeBag$Key):boolean
com.hydrokarbs.engine.AttributeBag$Builder#build():com.hydrokarbs.engine.AttributeBag
com.hydrokarbs.engine.AttributeBag$Builder#put(com.hydrokarbs.engine.AttributeBag$Key,java.lang.Object):com.hydrokarbs.engine.AttributeBag$Builder
com.hydrokarbs.engine.AttributeBag$Key#equals(java.lang.Object):boolean
com.hydrokarbs.engine.AttributeBag$Key#hashCode():int
com.hydrokarbs.engine.AttributeBag$Key#name():java.lang.String
com.hydrokarbs.engine.AttributeBag$Key#of(java.lang.String,java.lang.Class):com.hydrokarbs.engine.AttributeBag$Key
com.hydrokarbs.engine.AttributeBag$Key#toString():java.lang.String
com.hydrokarbs.engine.AttributeBag$Key#type():java.lang.Class
com.hydrokarbs.engine.component.MatchPhaseComponent#awake():void
com.hydrokarbs.engine.component.MatchPhaseComponent#id():java.lang.String
com.hydrokarbs.engine.component.MatchPhaseComponent#onEvent(com.hydrokarbs.engine.event.MatchPhaseInstanceEvent):void
com.hydrokarbs.engine.component.MatchPhaseComponent#onHandoff(com.hydrokarbs.engine.session.Handoff$Builder):void
com.hydrokarbs.engine.component.MatchPhaseComponent#start():void
com.hydrokarbs.engine.component.MatchPhaseComponent#stop():void
com.hydrokarbs.engine.component.MatchPhaseComponent#update():void
com.hydrokarbs.engine.component.MatchPhaseComponent$Factory#create(java.lang.String,com.hydrokarbs.engine.port.MatchPhaseInstanceServices):com.hydrokarbs.engine.component.MatchPhaseComponent
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#bindId(java.lang.String):void
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#checkMap(com.hydrokarbs.map.MapDefinition):java.util.List
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#create(java.lang.String,com.hydrokarbs.engine.port.MatchPhaseInstanceServices):com.hydrokarbs.engine.component.MatchPhaseComponent
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#freeze():com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#providedType():java.lang.Class
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#requires(java.lang.Class):com.hydrokarbs.engine.component.MatchPhaseComponent$Specification
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification#requiresOptional(java.lang.Class):com.hydrokarbs.engine.component.MatchPhaseComponent$Specification
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#descriptorLabel():java.lang.String
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#equals(java.lang.Object):boolean
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#factory():com.hydrokarbs.engine.component.MatchPhaseComponent$Factory
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#hashCode():int
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#optionalTypes():java.util.List
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#providedType():java.lang.Class
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#requiredTypes():java.util.List
com.hydrokarbs.engine.component.MatchPhaseComponent$Specification$Snapshot#toString():java.lang.String
com.hydrokarbs.engine.component.SessionComponent#awake():void
com.hydrokarbs.engine.component.SessionComponent#id():java.lang.String
com.hydrokarbs.engine.component.SessionComponent#onEvent(com.hydrokarbs.engine.event.SessionEvent):void
com.hydrokarbs.engine.component.SessionComponent#start():void
com.hydrokarbs.engine.component.SessionComponent#stop():void
com.hydrokarbs.engine.component.SessionComponent#update():void
com.hydrokarbs.engine.component.SessionComponent$Factory#create(java.lang.String,com.hydrokarbs.engine.port.SessionServices):com.hydrokarbs.engine.component.SessionComponent
com.hydrokarbs.engine.component.SessionComponent$Specification#create(java.lang.String,com.hydrokarbs.engine.port.SessionServices):com.hydrokarbs.engine.component.SessionComponent
com.hydrokarbs.engine.component.SessionComponent$Specification#freeze():com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot
com.hydrokarbs.engine.component.SessionComponent$Specification#providedType():java.lang.Class
com.hydrokarbs.engine.component.SessionComponent$Specification#requires(java.lang.Class):com.hydrokarbs.engine.component.SessionComponent$Specification
com.hydrokarbs.engine.component.SessionComponent$Specification#requiresOptional(java.lang.Class):com.hydrokarbs.engine.component.SessionComponent$Specification
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#descriptorLabel():java.lang.String
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#equals(java.lang.Object):boolean
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#factory():com.hydrokarbs.engine.component.SessionComponent$Factory
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#hashCode():int
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#optionalTypes():java.util.List
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#providedType():java.lang.Class
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#requiredTypes():java.util.List
com.hydrokarbs.engine.component.SessionComponent$Specification$Snapshot#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent#is(java.lang.Class):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#of(java.lang.String):com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#payload():java.util.Map
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$Custom#type():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceEnded#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceEnded#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceEnded#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceEnded#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceEnded#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceStarted#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceStarted#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceStarted#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceStarted#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$MatchPhaseInstanceStarted#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#player():java.util.UUID
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantJoined#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#cause():org.bukkit.event.entity.EntityDamageEvent$DamageCause
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#killer():java.util.UUID
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantKilled#victim():java.util.UUID
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#player():java.util.UUID
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantLeft#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#hashCode():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#occurredAtMillis():long
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#player():java.util.UUID
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#tick():int
com.hydrokarbs.engine.event.MatchPhaseInstanceEvent$ParticipantSpawned#toString():java.lang.String
com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus#DEFAULT_PRIORITY:int
com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus#clear():void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus#publish(com.hydrokarbs.engine.event.MatchPhaseInstanceEvent):void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus#subscribe(java.lang.Class,int,java.util.function.Consumer):void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventBus#subscribe(java.lang.Class,java.util.function.Consumer):void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort#publish(com.hydrokarbs.engine.event.MatchPhaseInstanceEvent):void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort#subscribe(java.lang.Class,int,java.util.function.Consumer):void
com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort#subscribe(java.lang.Class,java.util.function.Consumer):void
com.hydrokarbs.engine.event.SessionEvent#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#member():java.util.UUID
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#of(com.hydrokarbs.engine.session.SessionId,java.util.UUID):com.hydrokarbs.engine.event.SessionEvent$MemberJoined
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$MemberJoined#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#member():java.util.UUID
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#of(com.hydrokarbs.engine.session.SessionId,java.util.UUID,com.hydrokarbs.engine.session.LeaveReason):com.hydrokarbs.engine.event.SessionEvent$MemberLeft
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#reason():com.hydrokarbs.engine.session.LeaveReason
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$MemberLeft#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#member():java.util.UUID
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#of(com.hydrokarbs.engine.session.SessionId,java.util.UUID):com.hydrokarbs.engine.event.SessionEvent$MemberReconnected
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$MemberReconnected#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#fromPhase():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#of(com.hydrokarbs.engine.session.SessionId,java.lang.String,java.lang.String):com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#toPhase():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchCompleted#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#fromPhase():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#of(com.hydrokarbs.engine.session.SessionId,java.lang.String,java.lang.String):com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#toPhase():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$PhaseSwitchStarted#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#componentId():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#of(com.hydrokarbs.engine.session.SessionId,java.lang.String,java.lang.String):com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#reason():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$SessionComponentQuarantined#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#of(com.hydrokarbs.engine.session.SessionId):com.hydrokarbs.engine.event.SessionEvent$SessionCreated
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$SessionCreated#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#equals(java.lang.Object):boolean
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#hashCode():int
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#occurredAtMillis():long
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#of(com.hydrokarbs.engine.session.SessionId,com.hydrokarbs.engine.session.DissolveReason):com.hydrokarbs.engine.event.SessionEvent$SessionDissolved
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#reason():com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.event.SessionEvent$SessionDissolved#toString():java.lang.String
com.hydrokarbs.engine.event.SessionEventBus#DEFAULT_PRIORITY:int
com.hydrokarbs.engine.event.SessionEventBus#clear():void
com.hydrokarbs.engine.event.SessionEventBus#publish(com.hydrokarbs.engine.event.SessionEvent):void
com.hydrokarbs.engine.event.SessionEventBus#setMirror(java.util.function.Consumer):void
com.hydrokarbs.engine.event.SessionEventBus#subscribe(java.lang.Class,int,java.util.function.Consumer):com.hydrokarbs.engine.event.SessionEventBus$Subscription
com.hydrokarbs.engine.event.SessionEventBus#subscribe(java.lang.Class,java.util.function.Consumer):com.hydrokarbs.engine.event.SessionEventBus$Subscription
com.hydrokarbs.engine.instance.MatchPhaseInstanceView#component(java.lang.Class):com.hydrokarbs.engine.component.MatchPhaseComponent
com.hydrokarbs.engine.instance.MatchPhaseInstanceView#map():com.hydrokarbs.map.MapDefinition
com.hydrokarbs.engine.instance.MatchPhaseInstanceView#session():com.hydrokarbs.engine.port.SessionView
com.hydrokarbs.engine.instance.MatchPhaseInstanceView#tick():long
com.hydrokarbs.engine.instance.Participant#state():com.hydrokarbs.engine.instance.Participant$ParticipantState
com.hydrokarbs.engine.instance.Participant#uuid():java.util.UUID
com.hydrokarbs.engine.phase.MatchPhase#components():java.util.Map
com.hydrokarbs.engine.phase.MatchPhase#createInstance(com.hydrokarbs.engine.session.Session,com.hydrokarbs.map.MapDefinition,com.hydrokarbs.engine.port.WorldHandle,com.hydrokarbs.engine.session.Handoff,com.hydrokarbs.engine.port.EngineServices):com.hydrokarbs.engine.instance.MatchPhaseInstance
com.hydrokarbs.engine.phase.MatchPhase#description():java.util.List
com.hydrokarbs.engine.phase.MatchPhase#displayName():net.kyori.adventure.text.Component
com.hydrokarbs.engine.phase.MatchPhase#icon():org.bukkit.Material
com.hydrokarbs.engine.phase.MatchPhase#id():java.lang.String
com.hydrokarbs.engine.phase.MatchPhase#meta():com.hydrokarbs.engine.AttributeBag
com.hydrokarbs.engine.phase.MatchPhase#verifyDependencies():void
com.hydrokarbs.engine.phase.MatchPhase$Builder#addComponent(java.lang.String,com.hydrokarbs.engine.component.MatchPhaseComponent$Specification):com.hydrokarbs.engine.phase.MatchPhase$Builder
com.hydrokarbs.engine.phase.MatchPhase$Builder#build():com.hydrokarbs.engine.phase.MatchPhase
com.hydrokarbs.engine.phase.MatchPhase$Builder#description(java.util.List):com.hydrokarbs.engine.phase.MatchPhase$Builder
com.hydrokarbs.engine.phase.MatchPhase$Builder#displayName(net.kyori.adventure.text.Component):com.hydrokarbs.engine.phase.MatchPhase$Builder
com.hydrokarbs.engine.phase.MatchPhase$Builder#icon(org.bukkit.Material):com.hydrokarbs.engine.phase.MatchPhase$Builder
com.hydrokarbs.engine.phase.MatchPhase$Builder#metadata(com.hydrokarbs.engine.AttributeBag):com.hydrokarbs.engine.phase.MatchPhase$Builder
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#descriptorType():java.lang.Class
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#equals(java.lang.Object):boolean
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#factory():com.hydrokarbs.engine.component.MatchPhaseComponent$Factory
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#hashCode():int
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#mapCheck():java.util.function.Function
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#optionalTypes():java.util.List
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#providedType():java.lang.Class
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#requiredTypes():java.util.List
com.hydrokarbs.engine.phase.MatchPhase$ComponentEntry#toString():java.lang.String
com.hydrokarbs.engine.phase.MatchPhaseMetadata#DEFAULT_MAX:int
com.hydrokarbs.engine.phase.MatchPhaseMetadata#DEFAULT_MIN:int
com.hydrokarbs.engine.phase.MatchPhaseMetadata#MAX_PARTICIPANTS:com.hydrokarbs.engine.AttributeBag$Key
com.hydrokarbs.engine.phase.MatchPhaseMetadata#MIN_PARTICIPANTS:com.hydrokarbs.engine.AttributeBag$Key
com.hydrokarbs.engine.phase.MatchPhaseMetadata#RECORDS_HISTORY:com.hydrokarbs.engine.AttributeBag$Key
com.hydrokarbs.engine.phase.MatchPhaseMetadata#addTo(com.hydrokarbs.engine.AttributeBag$Builder,boolean,int,int):com.hydrokarbs.engine.AttributeBag$Builder
com.hydrokarbs.engine.phase.MatchPhaseMetadata#maxParticipants(com.hydrokarbs.engine.AttributeBag):int
com.hydrokarbs.engine.phase.MatchPhaseMetadata#minParticipants(com.hydrokarbs.engine.AttributeBag):int
com.hydrokarbs.engine.phase.MatchPhaseMetadata#recordsHistory(com.hydrokarbs.engine.AttributeBag):boolean
com.hydrokarbs.engine.phase.MatchPhaseProvider#build():com.hydrokarbs.engine.phase.MatchPhase
com.hydrokarbs.engine.port.JoinAdmission#admit(java.util.UUID,com.hydrokarbs.engine.port.JoinContext):com.hydrokarbs.engine.port.JoinDecision
com.hydrokarbs.engine.port.JoinContext#equals(java.lang.Object):boolean
com.hydrokarbs.engine.port.JoinContext#hashCode():int
com.hydrokarbs.engine.port.JoinContext#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.port.JoinContext#toString():java.lang.String
com.hydrokarbs.engine.port.JoinContext#trigger():com.hydrokarbs.engine.port.JoinContext$Trigger
com.hydrokarbs.engine.port.JoinDecision#equals(java.lang.Object):boolean
com.hydrokarbs.engine.port.JoinDecision#hashCode():int
com.hydrokarbs.engine.port.JoinDecision#kind():com.hydrokarbs.engine.port.JoinDecision$Kind
com.hydrokarbs.engine.port.JoinDecision#reason():java.lang.String
com.hydrokarbs.engine.port.JoinDecision#toString():java.lang.String
com.hydrokarbs.engine.port.JoinDecision$Kind#ADMIT:com.hydrokarbs.engine.port.JoinDecision$Kind
com.hydrokarbs.engine.port.JoinDecision$Kind#REJECT:com.hydrokarbs.engine.port.JoinDecision$Kind
com.hydrokarbs.engine.port.JoinDecision$Kind#valueOf(java.lang.String):com.hydrokarbs.engine.port.JoinDecision$Kind
com.hydrokarbs.engine.port.JoinDecision$Kind#values():[Lcom.hydrokarbs.engine.port.JoinDecision$Kind;
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#component(java.lang.Class):com.hydrokarbs.engine.component.MatchPhaseComponent
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#components(java.lang.Class):java.util.List
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#id():com.hydrokarbs.engine.instance.MatchPhaseInstanceId
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#phaseId():java.lang.String
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#phaseInfo():com.hydrokarbs.engine.port.PhaseInfoPort
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#participants():java.util.List
com.hydrokarbs.engine.port.MatchPhaseInstanceAccess#tick():long
com.hydrokarbs.engine.port.MatchPhaseInstancePort#end(com.hydrokarbs.engine.session.EndResult):void
com.hydrokarbs.engine.port.MatchPhaseInstancePort#events():com.hydrokarbs.engine.event.MatchPhaseInstanceEventPort
com.hydrokarbs.engine.port.MatchPhaseInstancePort#handoff():com.hydrokarbs.engine.session.HandoffView
com.hydrokarbs.engine.port.MatchPhaseInstancePort#later(int,java.lang.Runnable):void
com.hydrokarbs.engine.port.MatchPhaseInstancePort#map():com.hydrokarbs.map.MapDefinition
com.hydrokarbs.engine.port.MatchPhaseInstancePort#participant(java.util.UUID):java.util.Optional
com.hydrokarbs.engine.port.MatchPhaseInstancePort#participants():java.util.List
com.hydrokarbs.engine.port.MatchPhaseInstancePort#session():com.hydrokarbs.engine.port.SessionView
com.hydrokarbs.engine.port.MatchPhaseInstancePort#tick():long
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#components():com.hydrokarbs.engine.port.ComponentLookupPort
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#equals(java.lang.Object):boolean
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#hashCode():int
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#phaseInfo():com.hydrokarbs.engine.port.PhaseInfoPort
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#self():com.hydrokarbs.engine.port.MatchPhaseInstancePort
com.hydrokarbs.engine.port.MatchPhaseInstanceServices#toString():java.lang.String
com.hydrokarbs.engine.port.SessionEventPort#publish(com.hydrokarbs.engine.event.SessionEvent):void
com.hydrokarbs.engine.port.SessionEventPort#subscribe(java.lang.Class,int,java.util.function.Consumer):java.lang.AutoCloseable
com.hydrokarbs.engine.port.SessionEventPort#subscribe(java.lang.Class,java.util.function.Consumer):java.lang.AutoCloseable
com.hydrokarbs.engine.port.SessionPort#currentInstance():java.util.Optional
com.hydrokarbs.engine.port.SessionPort#events():com.hydrokarbs.engine.port.SessionEventPort
com.hydrokarbs.engine.port.SessionPort#id():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.port.SessionPort#later(int,java.lang.Runnable):void
com.hydrokarbs.engine.port.SessionPort#members():java.util.List
com.hydrokarbs.engine.port.SessionPort#requestDissolve(com.hydrokarbs.engine.session.DissolveReason):void
com.hydrokarbs.engine.port.SessionPort#requestSwitch(com.hydrokarbs.engine.session.MatchPhaseSelection,com.hydrokarbs.engine.session.Handoff):void
com.hydrokarbs.engine.port.SessionPort#tick():long
com.hydrokarbs.engine.port.SessionServices#components():com.hydrokarbs.engine.port.SessionComponentLookupPort
com.hydrokarbs.engine.port.SessionServices#equals(java.lang.Object):boolean
com.hydrokarbs.engine.port.SessionServices#hashCode():int
com.hydrokarbs.engine.port.SessionServices#self():com.hydrokarbs.engine.port.SessionPort
com.hydrokarbs.engine.port.SessionServices#toString():java.lang.String
com.hydrokarbs.engine.port.SessionView#component(java.lang.Class):com.hydrokarbs.engine.component.SessionComponent
com.hydrokarbs.engine.port.SessionView#components(java.lang.Class):java.util.List
com.hydrokarbs.engine.port.SessionView#id():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.port.SessionView#members():java.util.List
com.hydrokarbs.engine.session.DissolveReason#ADMIN:com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.session.DissolveReason#EMPTY:com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.session.DissolveReason#FALLBACK_DISSOLVE:com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.session.DissolveReason#SHUTDOWN:com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.session.DissolveReason#valueOf(java.lang.String):com.hydrokarbs.engine.session.DissolveReason
com.hydrokarbs.engine.session.DissolveReason#values():[Lcom.hydrokarbs.engine.session.DissolveReason;
com.hydrokarbs.engine.session.EndResult#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.EndResult#hashCode():int
com.hydrokarbs.engine.session.EndResult#nowhere():com.hydrokarbs.engine.session.EndResult
com.hydrokarbs.engine.session.EndResult#toString():java.lang.String
com.hydrokarbs.engine.session.EndResult#transition():java.util.Optional
com.hydrokarbs.engine.session.Handoff#empty():com.hydrokarbs.engine.session.Handoff
com.hydrokarbs.engine.session.Handoff#get(com.hydrokarbs.engine.session.Handoff$Key):java.util.Optional
com.hydrokarbs.engine.session.Handoff#has(com.hydrokarbs.engine.session.Handoff$Key):boolean
com.hydrokarbs.engine.session.Handoff#merge(com.hydrokarbs.engine.session.Handoff,com.hydrokarbs.engine.session.Handoff):com.hydrokarbs.engine.session.Handoff
com.hydrokarbs.engine.session.Handoff#of(com.hydrokarbs.engine.session.Handoff$Key,java.lang.Object):com.hydrokarbs.engine.session.Handoff
com.hydrokarbs.engine.session.Handoff#put(com.hydrokarbs.engine.session.Handoff$Key,java.lang.Object):void
com.hydrokarbs.engine.session.Handoff$Builder#build():com.hydrokarbs.engine.session.Handoff
com.hydrokarbs.engine.session.Handoff$Builder#put(com.hydrokarbs.engine.session.Handoff$Key,java.lang.Object):com.hydrokarbs.engine.session.Handoff$Builder
com.hydrokarbs.engine.session.Handoff$Key#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.Handoff$Key#hashCode():int
com.hydrokarbs.engine.session.Handoff$Key#name():java.lang.String
com.hydrokarbs.engine.session.Handoff$Key#namespace():java.lang.String
com.hydrokarbs.engine.session.Handoff$Key#of(java.lang.String,java.lang.String,java.lang.Class):com.hydrokarbs.engine.session.Handoff$Key
com.hydrokarbs.engine.session.Handoff$Key#toString():java.lang.String
com.hydrokarbs.engine.session.Handoff$Key#type():java.lang.Class
com.hydrokarbs.engine.session.HandoffView#get(com.hydrokarbs.engine.session.Handoff$Key):java.util.Optional
com.hydrokarbs.engine.session.HandoffView#has(com.hydrokarbs.engine.session.Handoff$Key):boolean
com.hydrokarbs.engine.session.JoinResult$Joined#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.JoinResult$Joined#hashCode():int
com.hydrokarbs.engine.session.JoinResult$Joined#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.session.JoinResult$Joined#toString():java.lang.String
com.hydrokarbs.engine.session.JoinResult$Rejected#detail():java.lang.String
com.hydrokarbs.engine.session.JoinResult$Rejected#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.JoinResult$Rejected#hashCode():int
com.hydrokarbs.engine.session.JoinResult$Rejected#reason():java.lang.String
com.hydrokarbs.engine.session.JoinResult$Rejected#toString():java.lang.String
com.hydrokarbs.engine.session.LeaveReason#KICK:com.hydrokarbs.engine.session.LeaveReason
com.hydrokarbs.engine.session.LeaveReason#QUIT:com.hydrokarbs.engine.session.LeaveReason
com.hydrokarbs.engine.session.LeaveReason#valueOf(java.lang.String):com.hydrokarbs.engine.session.LeaveReason
com.hydrokarbs.engine.session.LeaveReason#values():[Lcom.hydrokarbs.engine.session.LeaveReason;
com.hydrokarbs.engine.session.MatchPhaseSelection#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.MatchPhaseSelection#force():boolean
com.hydrokarbs.engine.session.MatchPhaseSelection#hashCode():int
com.hydrokarbs.engine.session.MatchPhaseSelection#mapId():java.util.Optional
com.hydrokarbs.engine.session.MatchPhaseSelection#of(com.hydrokarbs.engine.phase.MatchPhaseProvider):com.hydrokarbs.engine.session.MatchPhaseSelection
com.hydrokarbs.engine.session.MatchPhaseSelection#provider():com.hydrokarbs.engine.phase.MatchPhaseProvider
com.hydrokarbs.engine.session.MatchPhaseSelection#toString():java.lang.String
com.hydrokarbs.engine.session.SessionId#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.SessionId#hashCode():int
com.hydrokarbs.engine.session.SessionId#shortCode():java.lang.String
com.hydrokarbs.engine.session.SessionId#toString():java.lang.String
com.hydrokarbs.engine.session.SessionId#value():java.lang.String
com.hydrokarbs.engine.session.SwitchResult$Reason#REJECTED_BY_TARGET_PHASE:com.hydrokarbs.engine.session.SwitchResult$Reason
com.hydrokarbs.engine.session.SwitchResult$Reason#SWITCH_IN_PROGRESS:com.hydrokarbs.engine.session.SwitchResult$Reason
com.hydrokarbs.engine.session.SwitchResult$Reason#valueOf(java.lang.String):com.hydrokarbs.engine.session.SwitchResult$Reason
com.hydrokarbs.engine.session.SwitchResult$Reason#values():[Lcom.hydrokarbs.engine.session.SwitchResult$Reason;
com.hydrokarbs.engine.session.SwitchResult$Rejected#code():com.hydrokarbs.engine.session.SwitchResult$Reason
com.hydrokarbs.engine.session.SwitchResult$Rejected#detail():java.lang.String
com.hydrokarbs.engine.session.SwitchResult$Rejected#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.SwitchResult$Rejected#hashCode():int
com.hydrokarbs.engine.session.SwitchResult$Rejected#toString():java.lang.String
com.hydrokarbs.engine.session.SwitchResult$Succeeded#cause():com.hydrokarbs.engine.session.EndResult
com.hydrokarbs.engine.session.SwitchResult$Succeeded#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.SwitchResult$Succeeded#fromPhase():java.lang.String
com.hydrokarbs.engine.session.SwitchResult$Succeeded#hashCode():int
com.hydrokarbs.engine.session.SwitchResult$Succeeded#session():com.hydrokarbs.engine.session.SessionId
com.hydrokarbs.engine.session.SwitchResult$Succeeded#toPhase():java.lang.String
com.hydrokarbs.engine.session.SwitchResult$Succeeded#toString():java.lang.String
com.hydrokarbs.engine.session.TransitionIntent#equals(java.lang.Object):boolean
com.hydrokarbs.engine.session.TransitionIntent#hashCode():int
com.hydrokarbs.engine.session.TransitionIntent#payload():com.hydrokarbs.engine.session.Handoff
com.hydrokarbs.engine.session.TransitionIntent#target():com.hydrokarbs.engine.session.MatchPhaseSelection
com.hydrokarbs.engine.session.TransitionIntent#toString():java.lang.String
com.hydrokarbs.map.MapDefinition#equals(java.lang.Object):boolean
com.hydrokarbs.map.MapDefinition#hashCode():int
com.hydrokarbs.map.MapDefinition#id():java.lang.String
com.hydrokarbs.map.MapDefinition#resetStrategy():com.hydrokarbs.engine.port.ResetStrategy
com.hydrokarbs.map.MapDefinition#toString():java.lang.String
com.hydrokarbs.map.MapDefinition#worldDirectoryPath():java.nio.file.Path""";

    /** 首建基线(7.5,2026-10-25;由 {@code snapshotLines()} 同算法生成后落盘常量)。 */
    private static final Set<String> BASELINE = Set.of(BASELINE_TEXT.split("\n"));

    @Test
    void whitelistPublicSignaturesOnlyGrow() {
        TreeSet<String> actual = new TreeSet<>(snapshotLines());
        TreeSet<String> expected = new TreeSet<>(BASELINE);
        assertEquals(expected, actual,
                "白名单内类型公开签名与首建快照不符——「只增不改」(★44;07 §7.2)。"
                        + "新增成员 = 追加 BASELINE 行 + PR 说明;删/改 = 破坏冻结面,驳回归位");
    }

    /** 快照算法:白名单每类的 public declared 方法与字段(桥接/合成排除)。 */
    private static List<String> snapshotLines() {
        List<String> lines = new ArrayList<>();
        for (Class<?> type : WHITELIST) {
            String head = type.getName() + "#";
            for (Method method : type.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                lines.add(head + method.getName() + "(" + typeNames(method.getParameterTypes())
                        + "):" + method.getReturnType().getName());
            }
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isPublic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                lines.add(head + field.getName() + ":" + field.getType().getName());
            }
        }
        return lines;
    }

    private static String typeNames(Class<?>[] types) {
        StringBuilder joined = new StringBuilder();
        for (Class<?> type : types) {
            if (joined.length() > 0) {
                joined.append(',');
            }
            joined.append(type.getName());
        }
        return joined.toString();
    }

}
