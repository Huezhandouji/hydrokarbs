# ADR-0024:实例组件切换口退场与 MatchPhase 注册机制删除(工厂直传)

- 状态:已接受(2026-11-21;经 [36-v1.18修正案](../../36-v1.18修正案-实例组件切换口与模式注册机制退场.md) 落盘为正式修正案)
- 关联:[36-v1.18修正案-实例组件切换口与模式注册机制退场.md](../../36-v1.18修正案-实例组件切换口与模式注册机制退场.md)(本裁决的变更指示与落盘凭据)、[ADR-0012](0012-explicit-api-registration.md)(v1.6 显式注册收敛——本案收掉其模式侧两法与全部注册基建,会话组件两法保留)、[ADR-0019](0019-shipped-limbo-mode-and-fallback-single-channel.md)(31 号回退单通道与出厂空模式 limbo——语义原样、载体换:空串 → null 工厂、SPI 注册 → 装配直引、`matchesTags` 静态谓词 → 聚合根实例判据)、[ADR-0021](0021-session-handle-api-consolidation.md)(句柄失效语义——本案 `PHASE_NOT_FOUND` 并入「其余一切拒绝」,33 号同步早失败口径不变)、[ADR-0023](0023-mode-config-reading-removal.md)(v1.17 退「配置供给」——本案同族推进退「注册供给」,`MatchPhaseProvider` 自此 = 纯 `build()` 工厂)、[ADR-0004](0004-session-level-components.md)(两级挂载与端口干预口径——本案实例级行动口收敛为 `end()` 单口)
- 验收:零新增 ★ 编号,计数维持 73 条;冻结测试处置见 36 号 §5——★19 FROZEN 15→**11 行**(模式注册/摘除/目录两查四钉删除)、★44 WHITELIST 删 `MatchPhaseInfo` 行族、BASELINE 删 17 行录 7 行(含 `MatchPhase#matchesMapTags` 1 行追加,基线 9 法 → 10、`PhaseInfoPort` 更名 2 行重录)——合法重录(背书 = 36 号/本 ADR);★66/★69 就地注(SPI 载体 → 装配直引、`fallback-mode` → `fallback-enabled`、`config-version` 4→5);删除 `MatchPhaseRegistryTest`/`ThirdPartyPhaseRegistrationTest`(检验对象随机制消亡;`forMap` 在 HEAD 全库零生产消费者);gradle 未运行(脚本统一门禁),冻结面绿由守门沿革注释与现行实签背书

## 背景

两项长期并存的「注册/命令」结构在 v1.17 收尾后失去了各自的最后理由:

1. **实例级组件的切换命令口(`MatchPhaseInstancePort#switchTo`)与声明式去向通道重复**。EndGate 自 v3.1 起就有 `end(EndResult 携带 TransitionIntent)` 的声明式通道;`switchTo` 是同一能力的命令式直发口——允许任意组件在 `update`/`onEvent` 回调里直接发起切换,绕过 `ENDING` 状态与结束请求队列。14.17 把「判定栈内禁止直接发起切换」立为 EndGate 专属纪律,恰好证明这条口子开在端口面上就是诱惑:任何组件都可以调,守卫只有运行期重入护栏与 min-dwell。同时,`SessionPort#requestSwitch`(会话级行动口)与 EndGate 声明式通道都已覆盖全部真实用例——`switchTo` 在主源集没有非测试消费者发起的真实切换(模式内「打完去哪」走 EndGate,组件协作推进走 `PhaseComponent#jump` 实例内阶段)。
2. **注册机制在 v1.6 收敛后只剩三个职责,且各有更小承接**。①id 查重——查重的消费面是共享目录条目,目录本身无人再需要(调用方手里本就有工厂:建会话方传入、EndGate 判定器构造、命令方持有);②目录查询(`phases()`/`phase(String)` + 切换 A1 `phases.require(target.phaseId())`)——查表是自我拐弯,「未注册 id」失败场景是这条间接层制造的故障面;③摘除回退编排(`unregisterPhase` → force 切回退/解散)——服务对象「目录里突然没了某模式」的运行期故障面随注册消亡:模板来自**切换时点**的 `build()` 产物,不存在「注册期单例被摘走」的窗口。`MatchModeRegistry#forMap`(按图列模式)在 HEAD 全库零生产消费者(仅注册表自身与其测试)。每切换 build 新聚合(不可变数据 + 冻结 spec,廉价)使「注册期一次性 build 单例」的性能理由也不成立。

两条结构各自支撑对方的存续假象:注册表使「组件按 id 点名切到某模式」看似可行(`switchTo(MatchPhaseSelection.of("lobby"))`),实例切换口使注册目录看似有第二个消费者。一并裁决,「组件不直接发起切换」与「模板由直传工厂现产」同时成为结构事实。

## 决策

1. **实例级切换口退场(D1)**:`MatchPhaseInstancePort#switchTo(MatchPhaseSelection, Handoff)` 删除,接口 10→9 法;实例组件表达「下一站」的**唯一通道** = `svc().self().end(new EndResult(intent))`(EndGate 声明式去向通道原样);`SessionPort#requestSwitch`/`requestDissolve` 原样保留;`PhaseComponent#jump`(实例内阶段推进)不属本裁决、零触碰。触发来源口径更新:现存来源 = ①外部调用 + ②自动切换(节拍器在 `ENDING` 后下一 tick 驱动),「实例组件经 switchTo 发起的入口」退场。句柄失效码面随动:`SessionHandleImpl#switchPhase` 会话已消亡 → `Rejected(REJECTED_BY_TARGET_PHASE)`(原 `PHASE_NOT_FOUND` 并入,detail 点名会话 id 不变)。
2. **注册机制与查表整链退场(D2)**:`MatchPhaseRegistry`/`PhaseLookup`/`MatchPhaseInfo`/SPI 清单(`META-INF/services`)整文件删除;`HydrokarbsApi` 四法(`registerPhase`/`unregisterPhase`/`phases()`/`phase(String)`)删除;`HydrokarbsApiImpl` 去 `phaseRegistry` 构造参数、`phaseClaims` 簿记与摘除回退编排(`unregisterPhasesOf`/`runRemovalFallback`/`initiateFallback`/`toPhaseInfo`);`HydrokarbsAssembly` 去 `phaseRegistry` 创建、`discover()` 调用与 `Builder.phases` 注入;`ProviderUnloadListener` 收敛两职责块(地图/贡献);切换 A1 = `phase = target.provider().build()`(try/catch → `REJECTED_BY_TARGET_PHASE`「目标模式构建失败」),A5 `verifyDependencies` 保留兜底;`SwitchResult.Reason` 删 `PHASE_NOT_FOUND`(恰 2 个)。**重复 id 防护随注册表消亡**——跨插件各自持同 id 工厂互不干扰,合法(互通需求归字符串域约定自理,36 §6-Q2)。
3. **直传工厂族形状(D3)**:`MatchPhaseProvider` = `@FunctionalInterface` 唯一法 `build()`(`id()` 删,**模式 id 唯一来源 = build() 产出的聚合根自身**);`MatchPhaseSelection(provider, mapId, force)` 携工厂(`of(MatchPhaseProvider)`、紧凑构造器 `requireNonNull(provider)`);`SessionRecipe` 首分量 `String initialPhaseId` → `MatchPhaseProvider initialPhase`(`of(MatchPhaseProvider, String)`,`mapId` null 视同未钉图);`SessionSpec.initialPhase`(null = 初始模式未配置,原「空串」位等价裁决);`SessionServiceImpl#create` 首切 `MatchPhaseSelection.of(spec.initialPhase())`;`HydrokarbsApiImpl#createSession` 前置校验 = `recipe.initialPhase().build()` + `verifyDependencies()` 响亮抛(工厂产出坏模板 = 拒载信号,fail-fast 契约不变,原注册表 `require` 闸同位承接)。
4. **回退位重锚(D4)**:`SessionServiceImpl.Builder` 的 `fallbackPhaseId(String)` → `fallbackPhase(MatchPhaseProvider)`,**null 合法 = 不回退 → 结束即散**(31 号「空串先行即散」语义的等价载体,setter 不做非空校验、`build()` 必填段不查缺失);装配按 `session.fallback-enabled`(默认 true)注入 `new EmptyMatchPhaseFactory()`,false 注入 null——**回退模式 = 装配直引的出厂工厂,无提供方归属、无注册面、天然无摘除口**(31 号 H 防摘语义由装配直引承接;每次切换 build 新聚合);`config.yml` 键 `fallback-mode` → `fallback-enabled`、`config-version` 4→5(老配置残留键不读不炸);匹配判据迁入聚合根:`MatchPhase#matchesMapTags(MapDefinition)`(31 号决策 B 迁移落点,切换 A3 唯一消费)。
5. **按破坏性变更口径处理,经用户裁决不设双轨(第 8 次)**:`HydrokarbsApi` 四法删除 + `MatchPhaseProvider#id()` 删除 + `MatchPhaseInstancePort#switchTo` 删除 + `SessionRecipe`/`SessionSpec` 首分量类型变更 + `PHASE_NOT_FOUND` 删除 + `SessionCreated` 载荷瘦身 = 跨 jar 破坏(与 ★v1.4/★v1.6/★v1.7/★v1.13/★v1.14/★v1.15/★v1.17 先例同构)。无版本常量可升(★v1.14 终结数字轴),公告 = 修正案 + ADR + 版本链文档 + maven 坐标四件套(ADR-0021 形态沿用)。★19 FROZEN 15→11 行、★44 BASELINE 删 17 行录 7 行——合法重录(背书 = 36 号/本 ADR);`MatchPhaseInfoPort` 随 `MatchPhaseInfo` 词根清零更名 `PhaseInfoPort`(端口存活仅更名)。
6. **验收处置**:零新增 ★,计数维持 73;★66 就地注(注册载体 → 装配直引)、★69 就地注(`config-version` 4→5、`fallback-mode` → `fallback-enabled`);删除 `MatchPhaseRegistryTest`/`ThirdPartyPhaseRegistrationTest`;testkit 四件(`FakeSelfPort`/`OfflineApi`/`SwitchHarness`/`OfflineAssembly`)与行为测试族随工厂直传迁移(断言语义不变,修测理由登记于 36 号 §5)。

## 替代方案(已否)

- **保留 `switchTo` 但只允许 EndGate 调用(ArchUnit/运行期守卫限定调用方)**:**否**——守卫只能枚举「谁不许调」,枚举不完组件子类;且同一能力两条口(命令式/声明式)并存,`REJECTED_BY_TARGET_PHASE` 的重入拒绝与 min-dwell 拒绝在两条口上行为不同,测试矩阵翻倍;One-Version Rule:组件发起切换只留一份口径(声明式)。
- **保留注册表但只服务「按 id 切换」(删公共四法、保内部查表)**:**否**——查表的全部调用方(`SessionRecipe` 首分量、`SessionSpec`、A1)都在本窗口改携工厂后,注册表只剩无人调用的 `require`;「按 id 切换」本身是注册层制造的间接(调用方持有工厂,再报 id,引擎再查回工厂)——删中间层即删故障面(「未注册 id」场景消亡)。
- **`MatchPhaseSelection` 改携 id + 工厂双分量(兼容期)**:**否**——双分量需要一致性校验(id 与 build 产物不符时信谁),制造第二个真相源;模式 id 唯一来源收敛到 build() 产物自身后,查表口径无消费者。
- **`fallback-enabled` 保留 id 指针形态(`fallback-mode` 改读但默认 limbo)**:**否**——id 指针指向「他插件注册的模式」的口径随注册表消亡;回退目标单一化 = 出厂占位或不回退,服主自定义回退走宿主装配注入自有工厂(更少的配置面、无注册期耦合);老配置残留键不读不炸已兜底。
- **`MatchPhaseInfo` 快照保留为纯展示类型(无目录,仅 `registerPhase` 返回值)**:**否**——注册法已删,快照无生产者;保留即死类型占白名单一行与 BASELINE 十行(21-D1 判据:零消费者即删)。
- **`matchesMapTags` 判据留注册表静态方法改 `MatchPhase` 静态方法:**否**——谓词只读聚合根自身字段(`mapTags`),实例方法即唯一自然落点;静态方法会诱导「外部按模式表批查」的死查询面(`forMap` 先例,零消费者)复活。

## 权衡

- **得**:①端口面收口——实例组件切换能力自「任意回调直发」收为「end 声明意图 + 节拍器单点驱动」,14.17 由纪律升为结构事实,触发来源收敛为两个;②注册基建整链净删(注册表/查表口/快照/SPI 清单/簿记/摘除编排/守门两测试),「未注册 id」故障面消亡,A1 失败 = 工厂 build 抛(同一拒绝码、更短链路);③公共面 15→11 法,全部残留方法都有现役消费者;④模式 id 回到聚合根自身——`PHASE_ID` 常量降为文案,重复 id 不再是框架级错误(跨插件同 id 互不干扰,合法);⑤回退链语义零变化、载体更小(null 工厂/装配直引/布尔开关)。
- **失**:①**公共 API/SPI/白名单破坏窗口(第 8 次)**——四法删除、`id()`/`switchTo`/`PHASE_NOT_FOUND` 删除、`SessionRecipe`/`SessionSpec` 分量类型变更,旧编译物断编译(当前唯一外部消费者 examples/TheirPlugin 已随窗口迁移);②**「按 id 查模式」的公共查询面消亡**——伴随插件不能再枚举服上有哪些模式;需要清单的消费方自持工厂集合或经宿主装配层登记自理;③**同 id 工厂失去查重护栏**——跨插件同 id 模式若经 Handoff 互通会撞命名空间(约定归消费方,36 §6-Q2);④**模式热变更失去「重注册」路径**——变更生效点 = 提供方工厂自身的读取时机(与 v1.17 相同,36 §6-Q1 登记);⑤`SessionCreated` 事件不再携带初始模式 id(工厂未 build 前无 id,消费方经 `session(id)` 现取)。
- **版本轴口径**:无运行期常量可升(★v1.14 终结数字轴);公告形态沿用 ADR-0021 确立的四件套——修正案 + ADR + 版本链文档 + maven 坐标。

## 后果

- 正:`MatchPhaseProvider` = `@FunctionalInterface` `build()` 唯一法;`MatchPhaseSelection`/`SessionRecipe`/`SessionSpec` 携工厂;`HydrokarbsApi` 11 法;`MatchPhaseInstancePort` 9 法(无 `switchTo`);`SwitchResult.Reason` 恰 2 个;`MatchPhase#matchesMapTags` 唯一模式↔地图判据(★22 基线 9→10 法);`fallbackPhase` 工厂注入(null = 即散);`session.fallback-enabled: true` + `config-version: 5`;`EmptyMatchPhaseFactory` 装配直引;`PhaseInfoPort` 现名;★66/★69 就地注、计数维持 73;examples/TheirPlugin 自持工厂直传。
- 负:注册/查询/实例切换口的旧编译物需按 v1.18 面重编译(第 8 次破坏性豁免双轨);`MatchPhaseRegistryTest`/`ThirdPartyPhaseRegistrationTest` 随对象消亡删除、testkit 四件与行为测试族随工厂直传迁移(断言语义不变,修测理由 = 36 号 §5);消费方纪律更新两条——模式工厂直传(无注册时序)、实例组件去向唯一经 `end(EndResult 携带 TransitionIntent)` 声明(14.17 升为全局面);服主自定义回退 = 宿主装配注入自有工厂(不再有配置改指他插件模式的路径)。
- 文档修改点(本裁决同步落盘):`36-v1.18修正案`(本 ADR 的变更指示与凭据);`README.md`(版本链两行、v1.18 版本定位节、索引、阅读路径、硬边界端口行与 API 例外条目);`AGENTS.md`(§0/§1/§3 版本链与范围、§4.4 两级挂载端口、§4.6 触发入口、§4.10 白名单 11 法与破坏性例外);`CONTEXT.md`(MatchPhaseProvider/SessionRecipe/SessionPort/MatchPhaseInstancePort/TransitionIntent/HydrokarbsApi/EmptyMatchPhase/回退/句柄词条、历史术语表一行);`02-核心概念.md`(§2.1 图、§2.2 行、§2.3 骨架与判据、§2.5 端口面、§2.6 检查时机、§2.8 决断四);`03-会话与模式切换.md`(§3.2 码表与 A1 行、触发入口注、§3.4 携工厂、§3.5 回退配置、§3.8 行动口镜像);`07-公共API.md`(§7.1 类注与骨架、§7.2 冻结行与注册模式行);`12-代码骨架.md`(§12.1 树行注、§12.2 注册表段退场改写)。16 §16.2(★66/★69 就地注)与 13 §13.4、15 §15.2 的随版转写登记于 36 号 §4(本窗口范围外,待后续窗口执行)。
