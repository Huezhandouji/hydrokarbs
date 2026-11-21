# ADR-0023:模式配置目录 modes/ 框架读取退场与消费方自治(MatchModeConfig 全管线删除)

- 状态:已接受(2026-11-16;经 [35-v1.17修正案](../../35-v1.17修正案-模式配置目录退场与消费方自治.md) 落盘为正式修正案)
- 关联:[35-v1.17修正案-模式配置目录退场与消费方自治.md](../../35-v1.17修正案-模式配置目录退场与消费方自治.md)(本裁决的变更指示与落盘凭据)、[ADR-0009](0009-framework-infrastructure-slimming.md)(v1.3 配置中立化 R3——「框架数据目录不出现玩法内容」的先声;同案 D1 删零消费者 `PersistencePort` 的判据在本案 `ConfigPort` 上复用)、[ADR-0010](0010-api-surface-consolidation.md)(v1.4 地图文件式装载退场——「框架不读消费方内容文件、注册通道交付纯静态值」先例,本案把同构复制到模式侧)、[ADR-0019](0019-shipped-limbo-mode-and-fallback-single-channel.md)(31 号引入 `modes/limbo.yml` 默认资源与 `MatchModeConfig` 管线的出厂消费面——本案收窄其 ★69 命题、模式本体保留)、[ADR-0021](0021-session-handle-api-consolidation.md)(数字轴终结后的破坏性公告四件套形态,本案沿用)
- 验收:本次验收 = 本裁决直涉及守门测试类复跑绿(`gradlew.bat test --tests "com.hydrokarbs.architecture.ModesDirectoryNeutralityTest" --tests "com.hydrokarbs.api.ApiSurfaceTest"`:BUILD SUCCESSFUL、零失败——XML 计数 `ModesDirectoryNeutralityTest` 1 用例、`ApiSurfaceTest` 2 用例);冻结测试处置见 35 号 §5(★19 FROZEN 15 行零触碰;★44 BASELINE 删 6 行重录 4 行——合法重录);验收追加 ★73、★69 就地收窄(计数 72→73 = 框架 65→66)

## 背景

v1.0 以来,框架侧存在一条「模式配置」管线:`bridge/config/MatchModeConfigLoader` 读 `plugins/HydroKarbs/modes/<id>.yml` 产出 `MatchModeConfig` 视图 → `MatchModeRegistry` 经构造注入的 `configSource` 在注册期取配置 → `SessionServiceImpl` 的 `configSource` 在切换期再取一次 → `PendingSwitch` 携带 cfg → `MatchMode#createInstance(..., cfg, ...)` → `MatchModeInstance` 持 cfg 字段 → `MatchModeInstancePort#cfg()`/`MatchModeInstanceView#cfg()` 暴露 → SPI `build(MatchModeConfig cfg)` 造聚合根 → `checkMap(MapDefinition, MatchModeConfig)` 地图适配。三个事实使它成为必须裁决的对象:

1. **框架侧零消费的死管道**:HEAD(`1477d5e`)实况,`MatchModeConfig` 的四个取值方法(`getInt`/`getString`/`getStringList`/`keys`)在全库生产代码中**零调用**——只出现在接口定义、装载器实现与 javadoc 示例里;唯二出厂/示例工厂(`EmptyMatchModeFactory` javadoc 自述「忽略 cfg」、`TheirModeFactory` 未用)与全部通用组件均不消费。十七道工序全通、零个读者:每次切换白取一次配置、白透传一次、白挂一份字段,而「模式参数经框架供给」的假想口径持续诱导新代码往里挂。
2. **配置中立化未收尾**:v1.3(21-R3)砍掉发行配置的玩法缺省,v1.4(22 号)退掉 `maps/*.yml` 文件式装载,15.2 分工注明写「形态 B 下玩法配置随玩法 jar」——但框架仍在启动期扫读 `modes/`、仍释放 `modes/limbo.yml` 默认资源(31 号为消除空模式的「配置缺失」告警而发布)。「框架数据目录只剩自己的会话节律」的分工口径与框架实践分裂,`modes/` 是最后一个「框架读取消费方内容文件」的通道。
3. **§10.2 分工改写**:「模式参数」的存放行写着「配置文件 `modes/*.yml`、权威方 = 配置」——把一个框架从未真正供给、也不该供给的东西登记成框架侧职责;真实分工应是:参数文件的位置与格式归提供方,框架零感知。同案发现的 `engine/port/ConfigPort`(`modeConfig(String)`/`map(String)` 两法)是这条管线的伴生死接口——全库零消费者(`git grep ConfigPort` 仅命中自身定义),`map` 半边自 v1.4 后即无接线,假想接 seam 的判据与 21-D1 删 `PersistencePort` 同源。

## 决策

1. **框架对 `plugins/HydroKarbs/modes/` 保持中立(D1)**:不读取(无任何代码路径打开/解析该目录文件)、不创建(启动不建目录)、不释放默认资源、不反应(无监视线);该目录纯为消费方插件自读自治的**约定位置**——用不用、什么格式、何时重读,全部归消费方;框架不背书其生命周期。守门 = 新增 `ModesDirectoryNeutralityTest`(main 源集全量三断言:零 `MatchModeConfig` 词元、零内容含 `modes/` 的字符串字面量、零 `resolve("modes")` 调用;注释提及不误伤)。
2. **`MatchModeConfig` 类型与全管线整体退场(D2)**:接口、装载器(`MatchModeConfigLoader`/`YamlMatchModeConfig`)、SPI `build(cfg)`→**`build()`**、`checkMap` 双参→**单参**、`createInstance` 去 cfg 参、两端口/视图 `cfg()` 删、`MatchModeRegistry` 构造去 `configSource`、`SessionServiceImpl.Builder` 去 `configSource`、`PendingSwitch`/`MatchModeInstance` cfg 字段删、三通用组件内 View `cfg()` 覆写删。**模式参数的唯一口径 = 提供方自读自管**(build 时静态烧入或组件运行期自读);装配(`HydrokarbsAssembly`)同步为 `new MatchModeRegistry()` 无注入。
3. **`modes/limbo.yml` 默认资源退场(D3)**:`DEFAULT_RESOURCES` 收敛为 `config.yml` 单件;**出厂空模式 limbo 本体经 SPI 注册不变**(★66 零触碰)——退的是为消除告警而发布的注释-only 空文件,告警源已随 D2 不存在,文件只剩「框架对 `modes/` 有生命周期主张」的残留语义,与 D1 直接冲突。
4. **`YamlCodec#readMode`→`read`、死接口 `ConfigPort` 删除(D4)**:编解码点只剩 `config.yml` 一个消费者,读口更名收敛;`ConfigPort` 零消费者即删(21-D1 判据复用)。
5. **按破坏性变更口径处理,经用户裁决不设双轨(第 7 次)**:SPI `build` 签名变更 + `checkMap` 签名变更 + 白名单类型/方法删除 = 跨 jar 破坏(实现 SPI 或覆写 `checkMap` 的第三方断编译),与 ★v1.4/★v1.6/★v1.7/★v1.13/★v1.14/★v1.15 先例同构。无版本常量可升(★v1.14 终结数字轴),公告 = 修正案 + ADR + 版本链文档 + maven 坐标四件套(ADR-0021 形态沿用)。★19 FROZEN 15 行零触碰(`HydrokarbsApi` 主面不动);★44 BASELINE 删 6 行重录 4 行合法重录(背书 = 35 号/本 ADR)。
6. **验收处置**:★69(出厂默认资源)就地收窄——`modes/limbo.yml` 分句废止、`config-version = 4` 与 `fallback-mode` 默认 `"limbo"` 分句存续、编号不删不重排;新增 ★73(框架对 `modes/` 目录中立);计数 72→**73**(框架 65→66);测试面迁移 = 删 `MatchModeConfigLoaderTest`、`ConfigRepositoryTest` 收敛两用例、余者随签名迁移(断言语义不变,修测理由登记于 35 号 §5)。

## 替代方案(已否)

- **保留 `MatchModeConfig` 类型但恒空双轨(类型在册、装载器删、`build()` 无参、`cfg()` 恒返空实现)**:**否**——零读者的类型继续占白名单一行与 ★44 BASELINE 四行,「框架供给模式参数」的假口径原样留传;恒空实现还是第二套空值语义(与 21-R3 的空值语义并存),新消费方调 `cfg().getInt(...)` 拿到的永远是 def——比没有更糟(静默错值优于响亮缺位是反模式);One-Version Rule:同一能力(模式参数)不留两份口径。
- **保留目录读取、仅去管线(装载器与 `modes/` 扫描保留,`MatchModeConfig` 删、`YamlCodec#read` 直读原始映射)**:**否**——保留了「框架读取消费方内容文件」的通道本体,`modes/` 归属口径依旧分裂(15.2 分工注与实践仍打架);且读了之后没有任何框架侧消费者,等于专为「未来某天可能用」保留一条今日即死的 IO 路径;真需要时按 §13 消费方口径自读,恢复成本远低于维护成本。
- **模式参数改公共面注入(`registerMode(Plugin, MatchModeProvider, ModeParams)` 或 `MatchModeProvider#build(ModeParams)` 保留单参)**:**否**——把「框架托管参数的形状」从 yml 换成 record,托管口径本身未退:框架仍要定义参数类型、仍要在注册/切换两处搬运;而参数的语义只有提供方知道,框架定义的只能是 `Map<String,Object>` 式万能袋(旧 `Object metadata` 被两次修正案推翻的同款教训,28/29 号先例)。
- **`modes/limbo.yml` 保留为纯落位文件但不装载(给服主一个可发现的配置位置)**:**否**——limbo 零组件零配置面(31 号自述「请勿写入玩法参数」),「可发现的空文件」没有可配置的东西;保留即框架仍在 `modes/` 下释放默认资源,D1 破洞。
- **`YamlCodec` 同时保留 `readMode` 别名(平滑更名)**:**否**——唯一消费者在自己 jar 内(`ConfigRepository`),别名是死代码;跨 jar 面是 ★44 白名单类型,方法更名本就随 BASELINE 重录公告,无需别名过渡。

## 权衡

- **得**:①死管道整体删除(主源集净 -385 行,含三份死类/死接口/死资源)——每次切换少一次白取配置、少一次字段透传,注册表与会话服务构造面更简;②`modes/` 归属定案:消费方自治、框架零感知,15.2/§10.2/§13.1 三处分工口径闭合,与 v1.3/v1.4 两刀合围成「框架不读消费方内容文件」的完整禁则;③SPI 面更简(`build()` 无参——第三方工厂少一个永不使用的参数),`checkMap` 与 `mapCheck` 谓词回归纯函数;④★73 机械守门:三断言(词元/字面量/resolve)把目录中立钉成形态命题,与 ★24「引擎零模式字面量」构成双面;⑤`HydrokarbsApi` 主面 15 法零触碰——本裁决不动任何公共 API 方法签名(★19 零重录),破坏面收窄到 SPI 实现者与组件 Spec 覆写者。
- **失**:①**SPI/白名单破坏窗口(第 7 次)**——实现 `MatchModeProvider#build(MatchModeConfig)` 或覆写双参 `checkMap` 的旧编译物断编译(当前唯一外部消费者 examples/TheirPlugin 已迁移);②**`checkMap` 失去配置输入**——按参数分档的声明式地图适配要改走 Spec 构造数据或组件运行期自读(35 §6-Q3);③**服主热调参无框架级信号**——改参数文件后需提供方插件自己重读/重注册(旧管线同样不通——参数从未进模板;预期管理改在 15.2 注明,35 §6-Q2);④**`MatchModeInstanceView`/`Port` 方法面收缩**——删 `cfg()` 后组件侧「取本局参数」无框架读口(本就无人用;需要参数的组件改持提供方在 Spec 里烧入的构造数据);⑤消费方自读姿势暂无官方口径(35 §6-Q1 登记,首版不裁)。
- **版本轴口径**:无运行期常量可升(★v1.14 终结数字轴);公告形态沿用 ADR-0021 确立的四件套——修正案 + ADR + 版本链文档 + maven 坐标。

## 后果

- 正:`modes/` 纯消费方约定位置(框架不创建/不读取/不释放/不反应);`MatchModeProvider` = `id()`/`build()` 两法无参;`Specification#checkMap(MapDefinition)` 单参;`MatchModeInstanceView` 4 法、`MatchModeInstancePort` 10 法(无 `cfg()`);`MatchModeRegistry` 无参构造;`SessionServiceImpl.Builder` 无 `configSource`;`DEFAULT_RESOURCES = ["config.yml"]`;`YamlCodec#read`;`EmptyMatchModeFactory` 本体不变(经 SPI 注册);★73 新增、★69 收窄(计数 73 条);`ModesDirectoryNeutralityTest` 常驻守门。
- 负:SPI/`checkMap` 覆写者需按 v1.17 面重编译(第 7 次破坏性豁免双轨);`MatchModeConfigLoaderTest` 随对象消亡删除、`ConfigRepositoryTest`/`YamlCodecTest`/注册与实例化测试族随签名迁移(断言语义不变,修测理由 = 35 号 §5);消费方纪律新增一条——模式参数由提供方自读自管,框架零供给(§13.1/§13.3/§15.2 已载);服主参数变更生效点 = 提供方插件重载(15.2 注明)。
- 文档修改点(本裁决同步落盘):`00-假设与体检.md`(头部 v1.17、v1.17 定位行、§0.5.21);`01-分层架构.md`(§1.1 L1 盒子行;L2 盒 `port/` 行删 `ConfigPort`);`02-核心概念.md`(§2.3 createInstance 与 plan 注、§2.4 checkMap、§2.5 cfg() 行);`03-会话与模式切换.md`(§3.2 A3 行 checkMap 单参、B4 伪码 createInstance 去 cfg);`07-公共API.md`(§7.1 registerMode javadoc 归正、头部版本行);`10-数据库.md`(§10.2 模式参数行、§10.5 线程行);`12-代码骨架.md`(§12.1 port/config 行、resources 树 modes/ 节、形态 B 树与分工句、§12.2 各旧签名注);`13-扩展步骤.md`(§13.1 表行、§13.3 行);`15-PaperMC适配.md`(§15.2 分工注/树/解析要点/热重载/两处玩法注);`16-路线图与验收.md`(★73 行、★69 收窄注、★v1.17 修订注、头部沿革);`CONTEXT.md`(EmptyMatchMode 词条、历史术语表一行、版本链);`README.md`/`AGENTS.md`(版本链、v1.17 版本定位节、索引、修正案范围句、§4.10 白名单注);`施工计划/README.md` 与 `Shdf具体玩法设计案/施工计划/README.md`(版本横幅各同步一行);源码 `HydrokarbsApi.java` registerMode javadoc 过时句注释级归正(35 号 §3 末)。
