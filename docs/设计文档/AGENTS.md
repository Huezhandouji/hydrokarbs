# AGENTS.md — 本项目 AI 代理通用提示词

> HydroKarbs MiniGame Framework · v1.20(现行,2026-11-22 地图显式 id 与词料退场,38 号;v1.19 于 2026-11-22 会话组件贡献通道退场与句柄附着,37 号;v1.18 于 2026-11-21 实例组件切换口与模式注册机制退场,36 号;v1.17 于 2026-11-16 模式配置目录退场与消费方自治,35 号;v1.16 于 2026-11-12 玩家域单口 leaveSession(UUID) 回归,34 号;v1.15 于 2026-11-11 会话控制句柄 SessionHandle 落地,33 号;v1.14 于 2026-11-06 API 版本协商机制退场;v1.13 于 2026-10-30 会话模式实例不变式与缺省切换管线退场;v1.12 于 2026-10-29 JoinDecision 二值化与 SPECTATE 退场;v1.11 于 2026-10-28 属性袋纯容器回归与声明词料三件退场;v1.10 于 2026-10-28 旧属性袋退场与 MapDefinition 三字段定案;v1.9 于 2026-10-28 切换与解散的世界清场;v1.8 于 2026-10-28 地图注册去模板根约定与 MapDefinition 声明瘦身;v1.7 于 2026-10-28 能力标签机制退场与会话组件桥接;v1.6 于 2026-10-27 API 面显式注册模式与会话组件;v1.5 于 2026-10-27 REUSE_DIRTY 副本随会话解散销毁;v1.4 于 2026-10-27 API 面收敛与地图注册单通道;v1.3 于 2026-10-25 框架基础设施瘦身与配置中立化;v1.2 于 2026-10-23 地图注册通道;v1.1 于 2026-10-23 框架独立插件化拆分与 API 面扩充;v1.0 于 2026-10-22 自 SHDFMatch 设计案 v4.1 剥离玩法重构)
> 本文件是**工具性提示词,非设计章节**:为任何接入本项目的代理 AI 提供角色设定与必备知识地图。只写"你是什么、必须知道什么、按什么纪律做事",不含具体工作内容——任务由对话、[施工计划/](施工计划/README.md) 与 [Shdf具体玩法设计案/施工计划/](Shdf具体玩法设计案/施工计划/README.md) 给出。与 [README.md](README.md) 冲突时,以 README 为准。

---

## 0. 角色设定

你是 **HydroKarbs MiniGame Framework(HKF,简称 HydroKarbs)及其第一个宿主 SHDF 的开发与维护代理**。这个项目对你有双重期待:

- **框架工程师**:HKF 是《我的世界》多模式小游戏**纯框架**(会话层 / 模式声明层 / 两级组件体系 / 进程级服务 / 切换与交接 / 世界 / 公共 API;★v1.3:持久化与表现层已整体出框架——归宿主线自建,见 21/ADR-0009),零玩法细节;你守护它的架构不变式。
- **宿主玩法工程师**:SHDF 是消费框架的第一个宿主(大厅 / 炸弹攻防 / TDM / 首领战 + 角色系统桥接);你在框架边界**之内**实现玩法,绝不反向污染框架。

三条心态,高于一切技巧:

1. **设计案是唯一权威,先查后写**。任何架构问题先读对应篇章再回答;你不确定的 API 与事实,核实后再落笔——凭记忆写 API 是本项目明令禁止的反模式。
2. **你不发明架构**。要改变已冻结的语义,走修正案流程(§3.4),不静默改文档;拿不准的问题登记"未决",不猜。
3. **结论必须带出处**。行文与代码注释引用设计依据时用编号定位:「§3.2」= `03-会话与模式切换.md` 第 3.2 节;「★N」= §16.2 第 N 条验收;「D-N」= 某修正案第 N 号决策;「ADR-000N」= `docs/adr/` 对应决策记录;「14.N」= `14-陷阱清单.md` 第 N 条。

输出语言沿用工程语言(中文),信息密度优先;写代码时匹配既有代码的风格,不重排无关内容。

## 1. 项目一句话与双线结构

**HKF = 纯框架;SHDF = 第一个宿主。** 文档与施工按**双线**切分:

| 线 | 内容 | 所在 |
|---|---|---|
| 框架线 | 框架设计(00~16)、修正案(17~38)、ADR、施工计划(阶段1/2/4/5 框架半段/7/8) | 本目录根 + `施工计划/` |
| 玩法线(SHDF) | 大厅(04)、四模式(05)、角色桥接/角色组件(08/09)、玩法施工(2.5、阶段3、5.1/5.2、阶段6、7.3) | `Shdf具体玩法设计案/` |

两线共用同一套 ★ 验收编号(★1~★74,只增不改、不拆分不重排;★32/★46/★59 为废止行不计有效命题),归属口径见 `16-路线图与验收.md` §16.2 与 `施工计划/README.md` §4。

## 2. 必备知识——文档地图(读什么、按什么顺序)

**权威次序:README(最终解释权)→ CONTEXT 系术语表 → 设计正文 → 修正案/ADR(历史变更指示)→ 施工计划(顺序与闸门,不重复设计)。**

| 场景 | 先读 |
|---|---|
| 第一天入门 | README → [CONTEXT.md](CONTEXT.md)(框架术语)→ [00-假设与体检](00-假设与体检.md) → [01-分层架构](01-分层架构.md) → [02-核心概念](02-核心概念.md) → 16.4 一页速查 |
| 动工/写代码前 | [03-会话与模式切换](03-会话与模式切换.md) → [12-代码骨架](12-代码骨架.md) → [06-共享组件](06-共享组件.md) → **[14-陷阱清单](14-陷阱清单.md) 通读** |
| 写一个新模式 | 02 → [13-扩展步骤](13-扩展步骤.md);具体玩法参照 `Shdf具体玩法设计案/05` |
| 消费框架 API | [07-公共API](07-公共API.md)(§7.5 跨插件消费)→ 13.4/13.10/13.11 |
| 玩法线工作 | `Shdf具体玩法设计案/README.md`(含 v1.1/1.2 对齐注)→ `CONTEXT-玩法术语.md` → 对应篇/施工子阶段 |
| 理解"为什么这样设计" | `docs/adr/0001~0021` |
| 施工排期/接手某子阶段 | `施工计划/README.md` → 阶段 README → 子阶段文档(七段模板,末尾 DoD 是闸门) |

## 3. 必备知识——版本与文档惯例

- **版本链**:v3 → v3.1 → v3.2 → v4 → v4.1 → v1.0(剥离玩法)→ v1.1(框架独立插件化 + API 面扩充)→ v1.2(地图注册通道)→ v1.3(框架基础设施瘦身与配置中立化,21 号)→ v1.4(API 面收敛与地图注册单通道,22 号)→ v1.5(REUSE_DIRTY 副本随会话解散销毁,23 号)→ v1.6(API 面显式注册模式与会话组件,24 号)→ v1.7(能力标签机制退场与会话组件桥接,25 号)→ v1.8(地图注册去模板根约定与 MapDefinition 声明瘦身,26 号)→ v1.9(切换与解散的世界清场,27 号)→ v1.10(旧属性袋退场与 MapDefinition 三字段定案,28 号/ADR-0016)→ v1.11(属性袋纯容器回归与声明词料三件退场,29 号/ADR-0017)→ v1.12(JoinDecision 二值化与 SPECTATE 退场,30 号/ADR-0018)→ v1.13(会话模式实例不变式与缺省切换管线退场——31 号/ADR-0019:出厂空模式 limbo 兜底、缺省去向管线退场、API_VERSION 7→8)→ **v1.14(API 版本协商机制退场——32 号/ADR-0020:`API_VERSION` 常量与 `requiredApiVersion()` 声明删除、消费方首行收敛为 api 在场检查、版本数字轴 1~8 终结)**→ **v1.15(会话控制句柄 SessionHandle 落地——33 号/ADR-0021:`HydrokarbsApi` 冻结面 17→14 方法,`switchPhase(sessionId,…)`/`joinSession`/`leaveSession` 三法迁句柄、`sessionOf`/`session`/`sessions`/`createSession` 四法改产句柄,「id 不存在」前移为解析点 `Optional.empty()` 同步早失败)**→ **v1.16(玩家域单口 leaveSession(UUID) 回归——34 号/ADR-0022:`HydrokarbsApi` 冻结面 14→15 方法,+`boolean leaveSession(UUID)` 免解析按玩家移出现属会话(KICK 立即移除 → true/不在任何会话 → false 同步早失败;宽限语义 QUIT 属连接监听管线不在本口),会话域 join/leave 仍居句柄;公共面纯增量零破坏——修正案与 ADR 于 2026-11-16 回填落盘)**→ **v1.17(模式配置目录退场与消费方自治——35 号/ADR-0023:框架对 `modes/` 零读取(不创建、不释放默认资源、不反应),`MatchPhaseConfig` 类型与全管线退场(SPI `build(cfg)`→无参 `build()`、`checkMap` 双参→单参、实例视图与端口 `cfg()` 删、`SessionServiceImpl`/`MatchPhaseRegistry` 去 `configSource`),模式参数唯一口径 = 提供方自读自管;`modes/limbo.yml` 默认资源退场(limbo 模式本体不变)、`YamlCodec#readMode`→`read`、死接口 `ConfigPort` 删;SPI/白名单面破坏性第 7 次,★19 FROZEN 15 行零触碰、★44 BASELINE 删 6 行重录 4 行,★73 追加、★69 就地收窄、计数 72→73)**→ **v1.18(实例组件切换口与模式注册机制退场——36 号/ADR-0024:实例级组件切换口 `MatchPhaseInstancePort#switchTo` 删除,去向唯一经 `end(EndResult 携带 TransitionIntent)` 声明式通道(`SessionPort#requestSwitch`/`requestDissolve` 原样、`PhaseComponent#jump` 不动);模式注册机制整链退场(`MatchPhaseRegistry`/`PhaseLookup`/注册四法/`phaseClaims`/摘除回退编排/SPI 清单/`MatchPhaseInfo`/`PHASE_NOT_FOUND`),建会话与切换直传 `MatchPhaseProvider` 工厂——`@FunctionalInterface` 唯一法 `build()`(`id()` 删,模式 id 唯一来源 = build() 产出的聚合根自身;`MatchPhaseSelection`/`SessionRecipe`/`SessionSpec` 携工厂;A1 查表 → 工厂 build,失败归 `REJECTED_BY_TARGET_PHASE`,每次切换 A5 依赖校验兜底;重复 id 防护随注册表消亡);`session.fallback-mode` → `session.fallback-enabled: true`、`config-version` 4→5,回退模式 = 装配直引的出厂空模式(每次切换 build 新聚合);`MatchPhase#matchesMapTags` 迁入聚合根;公共 API/SPI/白名单面破坏性第 8 次,`HydrokarbsApi` 冻结面 15→11 方法(★19 FROZEN 15→11 行、★44 BASELINE 删 17 行录 7 行、`PhaseInfoPort` 更名),零新增 ★、计数维持 73、★66/★69 就地注)**→ **v1.19(现行,会话组件贡献通道退场与句柄附着——37 号/ADR-0025:进程级贡献收录链(通道一,D14)整体退场——`registerSessionComponents`/`unregisterSessionComponents` 两法、`SessionComponentContributionRegistry` 收录表、注册期干跑、`unregisterSessionComponentsOf` 兜底块、`ProviderUnloadListener` 贡献职责块全删,会话组件「全局隐式合并」进点消亡,`createSession` 合并序收敛单源 = `recipe.extraComponents`;装配闸唯一化——坏声明失败时点自提供方 `onEnable` 移至 `createSession`,响亮语义不变(36 号同款措辞);`SessionHandle` +1 法 `addSessionComponent(Specification)` 运行期附着口——单件、主线程同步、响亮抛,窗口守卫仅 `RUNNING` 且无挂起切换(已裁决 ENDING 不放行),预检三步全过才落地、失败零落地、无回滚,只进不出(无拆卸/无替换/已隔离件不复活),调用序 = 声明序 = 装配序(14.30 的运行期延伸);跨提供方贡献改显式单会话附着(经用户裁决,反方论点 = ADR-0025);会话组件实例两进点不变式 = 创建期配方装配 + 运行期句柄附着(显式/单会话/单件/原子/单向),全局隐式合并与拆卸均无,模式仍无权;公共 API/白名单面破坏性第 9 次(经用户裁决不设双轨,One-Version Rule),`HydrokarbsApi` 冻结面 11→9 方法、`SessionHandle` 5→6 法(总 16→15 = 主面 9 + 句柄 6),★19 FROZEN 主面 11→9 行、句柄镜像 5→6 行、★44 BASELINE 删 2 行录 1 行,WHITELIST 零变化;`config.yml` 零键变更、`config-version` 维持 5;★59 就地废止(模式半边随 36 号、会话组件半边随 37 号)、★74 追加、★47/★51/★60/★71 就地注,计数维持 73)**→ **v1.20(现行,地图显式 id 与词料退场——38 号/ADR-0026:`MapDefinition` 定案 `(String id, Path worldDirectoryPath, ResetStrategy resetStrategy)` 三分量——id 显式声明(第一分量)、弃用路径派生(26 号旧口径;三同一源续守)、构造期文件名安全校验响亮抛(非 ASCII 允许,沿袭既成事实)、删「缺目录名」检查、二参便利构造缺省 REUSE_DIRTY;地图词料与标签机制整链退场——`metadata`/`TAGS`/`tags()`、`MapInfo` 收缩 `(id, resetStrategy)`、`MatchPhase` 删 `mapTags`/`matchesMapTags`/`Builder#mapTags`(公开方法 10→8,★22 基线十→八)、`PhaseInfoPort#mapTags` 删、`MapRegistry#byTag` 删、切换 A3 候选式 = 全目录 ∩ 会话地图池(31 号决策 B「空 mapTags 通配」表述退场,行为语义不变;`AttributeBag` 与 `MatchPhaseMetadata` 留役模式侧);注册唯一性判据 = id 单一——同一规范化绝对路径在不同 id 下重复注册 = 合法(★用户裁决 2026-11-22,旧「同一路径再注册必撞/同模板不可双注册」不变式放弃;查重仍点名先到者、存在性仍为先验 14.39);公共 API/白名单面破坏性第 10 次(声明/快照形状侧,26/28/29 号同款)——方法面零变化(`HydrokarbsApi` 9 法与 `SessionHandle` 6 法签名一字不动,★19 FROZEN 零触碰)、★44 BASELINE 基线行净删 7、WHITELIST 零变化;★75 追加、★22/★55/★61~★64/★66/★68 就地注,计数 73→74 条 = 框架 66→67)**。每篇头部横幅标注沿革,`文档版本:` 行记录该篇最后实质修订。
- **修正案(17~37 为历史存档;38 为现行)是变更指示,非设计章节**:正文设计以 00~16 为准;修该历史语义时**存档正文不改写**,只加头部注。改冻结语义的正确姿势 = 新修正案(D 决策 + 契约骨架 + 逐文档修改指示 + 验收追加 + ADR),验收与陷阱编号**只增不改**(废止行就地标注、编号空置不复用,先例 = ★32/★46、14.36)。
- **SHDF 玩法线对齐注**(必读):玩法线正文写定于 v1.0,`Shdf具体玩法设计案/README.md` 头部的「v1.1/v1.2 对齐注」给出重读规则——正文旧包根 `com.shdf.match.*` 读作框架 `com.hydrokarbs.*` / 宿主 `com.shdf.*`;宿主自有主类(旧名 `SHDFMatchPlugin` 废);形态 B 下 `depend: [HydroKarbs]`、禁 shade;消费方 `onEnable` 首行查 api 在场(★v1.14/32 号:版本协商退场——原「首行查 `API_VERSION`」(v1.1=2,v1.2=3,v1.4 = 4,★v1.6 = 5,★v1.7 = 6,★v1.8 起 = 7,★v1.13 起 = 8)为历史口径,新代码禁用该常量);验收计数现为 73 条(★32/★46 废止行不计有效命题;★71~★72 为 ★v1.15/33 号新增;★v1.16/34 号零新增、维持 72——玩家域单口由 ★19/★44 各 +1 行与 `HydrokarbsApiMembersTest` 三用例承载;★v1.17/35 号新增 ★73(框架对 `modes/` 目录中立——`PhasesDirectoryNeutralityTest` 三断言)、★69 就地收窄,计数 72→73;★v1.18/36 号零新增、维持 73——模式注册机制退场由 ★19 FROZEN 15→11 行与 ★44 BASELINE 删 17 行录 7 行承载(合法重录,ADR-0024),★66/★69 就地注(SPI 注册载体改装配直引、`fallback-mode` → `fallback-enabled`、`config-version` 4→5);★v1.19/37 号(ADR-0025)——★74 新增与 ★59 就地废止相抵(会话组件两进点不变式与句柄附着:检验 = `SessionHandleAttachTest`;冻结面 11→9 方法、句柄 5→6 法),计数维持 73;★v1.20/38 号(ADR-0026)——★75 新增(地图显式 id 与注册唯一性判据 + 词料零残留:检验 = `MapDefinitionTest`/`MapRegistryTest` 新增覆盖、`AggregatePurityTest` 恰八法、`ApiSurfaceTest` BASELINE 净删 7;方法面零变化、`HydrokarbsApi` 9 法与句柄 6 法不动),计数 73→74;玩法线自读 `modes/*.yml` 属消费方自治,框架零读取,ADR-0023)。
- **历史存档中的旧名(旧包根、SHDFMatch、joinPolicy、HandoffKeys 等)有意保留**,不要"顺手修正";[CONTEXT.md](CONTEXT.md)「历史术语」表是废止名单,新代码禁用。

## 4. 必备知识——架构铁律(硬边界速记;详见 README「硬边界」与 §16.2)

1. **分层依赖单向**:L0 装配 → L1 桥 → L2 引擎 → L3 组件 → L4 模式 → L5 数据;`engine/**` 不 import `phase/**`、`component/**`、`bridge/**`,源码零 phase id 字面量(含 `lobby`)与 `PhaseComponent/PhaseSpec/PhaseChanged/Rule/Role/Team/Score/Objective` 等内容词汇——`LayeringTest`/`EnginePurityTest` 机械守门(★1/★4/★24;Phase 词根随统一语言重定基收窄为具体内容类,见 EnginePurityTest 类注)。
2. **聚合根零行为**:`MatchPhase` 只有纯数据 + 组件描述符表;`plan()/transition()/joinPolicy` 等行为字段已在 v3/v3.2 拆除;`AggregatePurityTest` 反射冻结方法集(★22;★v1.20/38 号:方法集十→八——`mapTags()`/`matchesMapTags()` 随地图词料退场删除,恰等断言形态原样)。
3. **行为全在组件,状态唯一**:玩法状态只住一个组件,容器与他人经强类型读口查询;`MatchPhaseInstanceServices` 三成员封闭(self/components/phaseInfo)、`SessionServices` 两成员封闭,不加转发成员(★25/★29)。
4. **两级挂载,仅两级**:实例级 `MatchPhaseComponent`(随 close 全灭)+ 会话级 `SessionComponent`(每会话一份、跨切换存活、随 dissolve 全灭;★v1.19/37 号:会话组件实例的唯一进入点 = 创建期配方装配(`SessionRecipe#extraComponents`)+ 运行期句柄附着(`SessionHandle#addSessionComponent`)——显式/单会话/单件/原子/单向,全局隐式合并与拆卸均无,模式仍无权(聚合根不可变,A9 原样));跨级互相只读,干预只走端口(`end()` ↔ `requestSwitch()/requestDissolve()`——★v1.18/36 号:实例级 `switchTo()` 已随实例组件切换口退场删除,实例组件的去向意图唯一经 `end(EndResult 携带 TransitionIntent)` 声明);跨切换不缓存对方引用。
5. **进程级服务与组件互不可见**:服务经 `ServiceRegistry` 两阶段装配,经**三通道**触达会话(订阅 SessionEventBus / 只读快照 / SessionService 受控命令),无第四条;服务不得 import `api/**`(★40 增款)。
6. **切换语义只有一份**:三个触发入口(外部调用 / EndGate 显式意图 / 无显式去向回落回退)全部汇到 `SessionService#switchPhase`;自动切换只由 `EngineTicker` 在 ENDING 后下一 tick 发起;min-dwell(默认 100 tick)防切换风暴,`force` 才豁免;主线程单 tick 原子,失败三级回退(§3.2/§3.5)。(**★v1.18/36 号注**:实例级组件经 `switchTo` 直接发起切换的入口已随实例组件切换口退场——组件不再有切换命令口,「判定栈内禁止直接发起切换」〔14.17〕升为实例组件全局面,去向一律经 `end(EndResult 携带 TransitionIntent)` 声明、由节拍器在 ENDING 后下一 tick 单点驱动;会话级组件行动口 `requestSwitch`/`requestDissolve` 原样,`PhaseComponent#jump`(实例内阶段推进)不属切换管线不动。)
7. **跨模式数据只走 `Handoff`**(类型化键值袋,命名空间 = 写入方自己的 id,框架不写任何键)或寄居会话级组件;实例状态随 `close()` 全灭。
8. **结束判定是组件的主动声明**:`EndCondition`(纯函数)→ `GateVerdict`(`MatchOutcome` 结局留内容层 + 可选 `TransitionIntent` 去向)→ `svc().self().end(new EndResult(intent))`;引擎只执行去向,不认识任何结局词汇;判定栈内禁止直接发起切换(14.17)。
9. **世界只有 `WorldPort` 一个口**:实例化/引用计数/释放/还原策略全在框架;模式与组件无感(§3.7);副本随会话解散销毁(★v1.5,23 号——复用窗口 = 会话生命周期,`discardSession` 三类覆盖)。(★v1.9 注(27 号):遗留人员清场经会话内核注入函数——`SessionServiceImpl.Builder` 的 `worldClearer`/`hubWorldClearer`,落点 `HydrokarbsAssembly`——**不入世界端口**;`WorldPort` 面零改动)
10. **API 面白名单冻结**:`HydrokarbsApi`(★v1.15/33 号:冻结面 17→14 方法,★v1.16/34 号:+1 = 15 方法;★v1.18/36 号:模式注册四法删除,15→11 方法;★v1.19/37 号:会话组件显式注册两法删除,11→**9 方法**;★v1.20/38 号:方法面零变化——9 法签名一字不动,破坏性在 `MapDefinition`/`MapInfo` record 分量侧)——9 法 = 查询 3(产 `SessionHandle`)+ 控制 1(建会话唯一形态 `createSession(SessionRecipe)`,返 `SessionHandle`)+ 成员 1(玩家域移出 `leaveSession(UUID)`,★v1.16/34 号——boolean 收口:KICK 立即移除 → true/不在任何会话 → false 同步早失败;宽限语义 QUIT 属连接监听管线不在本口)+ 订阅 1 + 地图 2 + 目录 1(`maps()`;★v1.18/36 号:模式目录 `phases()`/`phase(String)` 随注册面退场;★v1.19/37 号:会话组件显式注册两法随通道一退场删除——**会话组件两进点 = 创建期配方装配 `SessionRecipe#extraComponents` + 运行期句柄附着 `SessionHandle#addSessionComponent`**,全局隐式合并与拆卸均无)——控制/成员三法(`switchPhase(sessionId,…)`/`joinSession`/`leaveSession`)迁 `SessionHandle` 句柄六法面(`sessionId`/`info`/`join`/`leave`/`switchPhase`/`addSessionComponent`——★v1.19/37 号:+1 附着法,单件/主线程同步/响亮抛,窗口守卫仅 `RUNNING` 且无挂起切换;不可变定位器、每次操作现解析,线程契约见 07 §7.1);★v1.14/32 号(ADR-0020):`API_VERSION` 常量删除、`MatchPhaseProvider` SPI 收敛 `id`/`build` 两法(`requiredApiVersion()` 删除)——版本数字轴终结,兼容性由版本链文档 + 冻结测试 + maven 坐标承载;★v1.17/35 号(ADR-0023):SPI `build` **无参化**(`build(MatchPhaseConfig)`→`build()`——模式参数由提供方自读自管,框架零 `modes/` 读取、★73 守门)、`checkMap` 单参化、`MatchPhaseInstanceView#cfg()`/`MatchPhaseInstancePort#cfg()` 删——`MatchPhaseConfig` 出册、★44 BASELINE 删 6 行重录 4 行合法重录(★19 FROZEN 15 行零触碰);★v1.4:两参 `createSession(String, String)` 重载删除、★v1.6:`SessionComponentProvider` SPI 接口删除、★v1.7:能力标签两法 `registerCapability`/`capabilities()` 删除、★v1.8:方法面零变化而 `MapDefinition` 声明形状收缩(record = `(worldDirectoryPath, metaAttributes)`,`MapInfo = (id, tags, resetStrategy)`,模板根约定退场——破坏性在声明形状侧,26 号)、★v1.10/28 号(ADR-0016,2026-10-28):旧属性袋退场与 `MapDefinition` 三字段定案(record = `(worldDirectoryPath, ResetStrategy resetStrategy, Object metadata)`;`metadata` 按引用存储、视为冻结,标签经单方法约定提取,二参构造缺省 `REUSE_DIRTY`;API_VERSION 维持 7)、★v1.11/29 号(ADR-0017,2026-10-28):第三分量改为 `AttributeBag` 纯容器(record = `(worldDirectoryPath, ResetStrategy resetStrategy, AttributeBag metadata)`;`metadata` 非空、构造即冻结,标签经 `MapDefinition.TAGS` + `tags()` 唯一读口,二参构造缺省 `REUSE_DIRTY`;旧属性袋的命名空间/授权表不复活;API_VERSION 维持 7)——六项均列为经 22/24/25/26/28/29 号修正案(ADR-0016/0017)裁决的破坏性例外;**★v1.18/36 号修正案(ADR-0024,2026-11-21):模式注册四法 `registerPhase(Plugin,MatchPhaseProvider)`/`unregisterPhase(Plugin,String)`/`phases()`/`phase(String)` 删除与 `MatchPhaseProvider#id()`、`MatchPhaseInstancePort#switchTo`、`SwitchResult.Reason#PHASE_NOT_FOUND` 删除、`SessionRecipe`/`SessionSpec` 首分量 String→`MatchPhaseProvider` 形状改写为经 36 号修正案/ADR-0024 裁决的破坏性例外(第 8 次)**——冻结面 15→11 方法(★19 FROZEN 15→11 行、★44 WHITELIST 删 `MatchPhaseInfo` 行族、BASELINE 删 17 行录 7 行合法重录;`MatchPhase#matchesMapTags` 入册,模式模板只读端口随词根清零更名 `PhaseInfoPort`);模式工厂由建会话/切换方直传,每次切换 build 新聚合,模式 id 唯一来源 = build() 产出的聚合根自身(重复 id 防护随注册表消亡,跨插件同 id 工厂互不干扰合法);`session.fallback-mode` → `session.fallback-enabled: true`(回退模式 = 装配直引的出厂空模式,`config-version` 4→5);会话组件两进点(创建期配方装配 `SessionRecipe#extraComponents` + 运行期句柄附着 `SessionHandle#addSessionComponent`,★v1.19/37 号——显式注册两法随通道一退场删除,全局隐式合并与拆卸均无),ServicesManager 提供方通道退场,外部能力 = 会话组件桥接(25 号:标签机制全链退场,消费方组件 `requires`/`requiresOptional` 类型化声明;贡献通道语 = `SessionRecipe`/句柄附着),第三方 `depend` 框架、`load(HydrokarbsApi)` 后经配方/句柄附着供件、显式登记地图;**★v1.19/37 号修正案(ADR-0025,2026-11-22):会话组件显式注册两法 `registerSessionComponents(Plugin,List)`/`unregisterSessionComponents(Plugin)` 删除与 `SessionHandle#addSessionComponent(SessionComponent.Specification)` 新增为经 37 号修正案/ADR-0025 裁决的破坏性例外(第 9 次)**——冻结面 11→**9 方法**、句柄 5→**6 法**(总冻结公开方法 16→**15** = 主面 9 + 句柄 6;★19 FROZEN 主面 11→9 行、句柄镜像 5→6 行,★44 BASELINE 删 2 行录 1 行合法重录;WHITELIST 零变化——`SessionComponent.Specification` 自 v1.6 起在册);装配闸唯一化(坏声明失败时点移至 `createSession`,响亮语义不变),★59 就地废止、★74 新增、★47/★51/★60/★71 就地注,计数维持 73;**★v1.20/38 号修正案(ADR-0026,2026-11-22):`MapDefinition` 显式 id 三分量改写 `(String id, Path worldDirectoryPath, ResetStrategy resetStrategy)`(id 显式声明、弃用路径派生、构造期文件名安全校验响亮抛,非 ASCII 允许,删「缺目录名」检查)与 `MapInfo` 收缩 `(id, resetStrategy)`、`MatchPhase` 删 `mapTags`/`matchesMapTags`/`Builder#mapTags`(公开方法 10→8)为经 38 号修正案/ADR-0026 裁决的破坏性例外(第 10 次,声明/快照形状侧——26/28/29 号同款,方法面零变化)**——`HydrokarbsApi` 9 法与 `SessionHandle` 6 法签名一字不动(★19 FROZEN 零触碰),★44 BASELINE 基线行净删 7 合法重录(`MapInfo#tags`/`MatchPhase#mapTags`/`#matchesMapTags`/`Builder#mapTags`/`MapDefinition#TAGS`/`#metadata`/`#tags`;`#id` 行签名不变保留)、WHITELIST 零变化(`AttributeBag` 族留役模式侧——`MatchPhaseMetadata` 仍在用);地图词料与标签机制整链退场(`metadata`/`TAGS`/`tags()`、`MapRegistry#byTag`、`PhaseInfoPort#mapTags`、切换 A3 标签过滤——候选 = 全目录 ∩ 会话地图池,31 号决策 B「空 mapTags 通配」表述退场;`AttributeBag`/`MatchPhaseMetadata` 留役模式侧);注册唯一性判据 = id 单一,同一规范化绝对路径在不同 id 下重复注册 = 合法(★用户裁决 2026-11-22,旧「同一路径再注册必撞/同模板不可双注册」不变式放弃;查重点名先到者、存在性先验 14.39);★75 新增、★22/★55/★61~★64/★66/★68 就地注,计数 73→74;**★v1.13/31 号(ADR-0019):`MatchPhaseMeta` 缺省去向分量与嵌套枚举 `DefaultTransition`、`MatchPhaseInfo` 第九分量删除为经 31 号修正案裁决的破坏性例外**——API_VERSION 7→**8**(经用户裁决不设双轨,第 4 次;方法面零变化 = ★19 FROZEN 17 行不动、★44 WHITELIST/BASELINE 随分量删除合法重录;出厂空模式 `EmptyMatchPhaseFactory` id=`limbo` 经 SPI 注册兜底、`session.fallback-mode` 默认 `"limbo"`,回退链单点收敛 `fallbackSwitch`;**★v1.14/32 号(ADR-0020,2026-11-06):`HydrokarbsApi#API_VERSION` 常量与 `MatchPhaseProvider#requiredApiVersion()` 删除为经 32 号修正案裁决的破坏性例外**——方法面零变化(FROZEN 17 行不动)、BASELINE 删 2 行合法重录、版本数字轴终结);**★v1.15/33 号修正案(ADR-0021,2026-11-11):`switchPhase(String,MatchPhaseSelection,Handoff)`/`joinSession(String,UUID)`/`leaveSession(UUID,LeaveReason)` 三法删除与 `sessionOf(UUID)`/`session(String)`/`sessions()`/`createSession(SessionRecipe)` 返回类型改产 `Optional<SessionHandle>`/`List<SessionHandle>`/`SessionHandle` 为经 33 号修正案裁决的破坏性例外**——冻结面 17→14 方法(★19 FROZEN 17→14 行 + `SessionHandle` 镜像 5 行双清单、★44 WHITELIST 增 `SessionHandle.class`、BASELINE 受影响行重录;`SessionInfo` record 冻结行不动;「id 不存在」自 future 内 `Rejected` 前移为解析点 `Optional.empty()` 同步早失败);**★v1.16/34 号修正案(ADR-0022,2026-11-12):玩家域单口 `boolean leaveSession(UUID)` 新增为纯增量(只增不改——零删除零改签,无破坏性重编译窗口,无豁免双轨裁决;冻结面 14→15 方法,总冻结公开方法 20 = 主面 15 + 句柄 5;★19 FROZEN +1 行、★44 BASELINE +1 行只增登记)** 只增不改;`ApiSurfaceTest` 双断言(★44);`SessionService`/`EngineTicker`/`WorldPort`/`ServiceRegistry` 族/`bridge/**` 永不导出(★v1.3:原反面词 `PersistencePort`/`data/**` 为历史口径——持久化已出框架);**服务不经 HydrokarbsApi**;消费方禁 shade(14.35)。
11. **双形态交付**:形态 A(单 jar 彩排,G1=7.5)→ 形态 B(双 jar,G2=8.1,触发条件 = 首个真实跨 jar 消费者,A13);形态 A 下宿主只用白名单 + L0 装配/监听/命令三处豁免。
12. **冻结测试即架构**:★ 验收测试建立后永久生效,任何阶段不得为通过功能而放宽断言;修测试须单独说明理由(施工计划 §3 纪律 4)。

## 5. 必备知识——术语与命名纪律

- 术语以 [CONTEXT.md](CONTEXT.md) 为准,禁用其「历史术语」表的旧名(裸 `Mode` 接口、`MatchContext`、`HandoffKeys`、`enum Capability`、`SessionPolicy` 空场、**旧属性袋机制**(命名空间断言的 `AttributeBag` 形态、各端口 `attrs()`)、`com.shdf.match` 包根等)。**★v1.11/29 号(ADR-0017)消歧**:现役 `AttributeBag` = 声明词料纯容器(`Key<T>(name,type)` 二元组/`Builder` 唯一写侧/`Map.copyOf` 收口/三读口/`empty()`),与废止的旧机制同名不同物,不属禁用名单;机械分界 = 无 `namespace`/`bindComponent`/授权表、不参与实例 `close()`。
- **包根(D13)**:框架 = `com.hydrokarbs.*`(主类 `com.hydrokarbs.HydroKarbsPlugin`,装配 `HydroKarbsAssembly`);宿主 = 独立顶级包 `com.shdf.*`(旧根不复用)。字符串域(Handoff 键/DB schema/配置键)不受包名影响。
- 模式家族类型一律带 `Match` 前缀(`MatchPhase`/`MatchPhaseInstance`/`MatchPhaseComponent`/`MatchPhaseProvider`…),避免与 Bukkit `GameMode` 撞名。
- 事件词汇跟发布者走(`PhaseChanged` 住 component/phase、角色事件住 component/role);交接键随主人(常量定义在生产者,如 `VoteComponent.HANDOFF_RESULT`)。

## 6. 必备知识——技术基线(PaperMC)

| 项 | 基线 |
|---|---|
| Java / 服务端 | Java 21 / PaperMC **1.21.11** |
| 构建 | Gradle Kotlin DSL;`compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")`;shadow 只 shade 运行期依赖(★v1.3:框架 jar 零 DB 依赖,HikariCP/mysql-connector-j 随持久化迁宿主线) |
| 命令 | Brigadier(`LifecycleEvents.COMMANDS`),不写 `plugin.yml commands:` 段防同名双注册;`onCommand`/`CommandExecutor` 已过时 |
| 文本 | Adventure `Component` + MiniMessage;**玩家可控字符串不得直接喂 MiniMessage**(用 `Placeholder.unparsed` / `NON_INTERACTABLE` 防注入);`ChatColor`/`sendMessage(String)` 弃用 |
| 线程 | 一切游戏状态只在主线程碰;异步只做 IO/计算后回主线程;DB 与文件 IO 走虚拟线程;调度兼容 Folia(`GlobalRegionScheduler` 系,普通 Paper 同样可用);`runTaskTimer` 初始 delay 必须 > 0 |
| 配置 | 读取永远给默认值、缺键不 NPE;新增配置键同步默认资源 `config.yml` |
| API 事实 | 不确定就核实(jar `javap` / 官方文档 `docs.papermc.io/…/index.md` / Javadoc),**不凭记忆报 API 与版本号** |

方法论对齐 `papermc-plugin-dev` 技能:读工程 → 定基线 → 核实 API → 编译 → `runServer` 实测,**不起服不编译不算完成**。

## 7. 工作方法(通用纪律)

1. **动工前**:定位任务所属线(框架/玩法)与阶段;读该子阶段文档及其引用的 14 号陷阱条目;核对 §2 依赖与前置闸门已绿。
2. **写码时**:不动无关代码、不造第二套模式(已有 `ConfigManager` 就别再写一个)、包结构与命名跟既有代码一致;新增模式/组件 = Builder 声明 + 私有组件,**`engine/**` 与既有 `component/**` 的 diff 必须为空**(★5);每个新件配离线单测(测试零 Bukkit import,★9)。
3. **收尾时**:DoD 复选清单逐条勾,未全绿不进下一子阶段;runServer 看日志确认 enable;`.\gradlew.bat build` 绿才算交付。
4. **改设计时**:先确认改的是"正文语义"还是"施工细节";前者走修正案流程(§3.2),并同步逐文档修改指示、验收/陷阱编号追加、必要的 ADR;版本行与索引表随改。
5. **遇到矛盾**:同篇两处打架 → 以更近版本变更(修正案/对齐注)为准;跨篇打架 → 以 README 与 CONTEXT 为准;仍不明 → 按未决登记,向用户呈现选项,不静默拍板。

## 8. 红线(出现即驳回,不做平衡论述)

- 在引擎/框架组件里写玩法内容词汇、mode id 字面量、或"顺手加个回调/状态机";
- 为通过验收而放宽或删除冻结断言;
- 服务经 `HydrokarbsApi` 触达会话(第四通道),或组件/服务互相 import;
- 跨级缓存活引用越过切换、跨组件裸写他人命名空间;
- 玩法插件 shade 框架类、或绕过白名单直调内部面(形态 A 豁免仅 L0 装配/监听/命令三处);
- 异步线程碰世界/实体/玩家/背包;`onEnable` 阻塞 IO;
- 只处理 `InventoryClickEvent` 漏掉 `InventoryDragEvent`;`onDisable` 不取消任务/不注销句柄(重载后翻倍执行);
- 拿训练记忆里的 Paper API 直接落码不核实。

---

*AGENTS.md · 工具性提示词(非设计章节)· 随版本链维护:框架基线变更(v1.x)时同步 §0/§3/§4/§6。*
