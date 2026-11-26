# ADR-0027:MatchPhase 纯组件容器与模式元数据机制退场

- 状态:**Proposed(待实施)**
- 拟随修正案:[39 · v1.21 模式元数据退场与 MatchPhase 纯组件容器](../../39-v1.21修正案-模式元数据退场与纯组件容器.md)
- 基线:v1.20 / ADR-0026
- 验收:拟新增 **★76**;就地注 ★22/★25/★44/★66/★75;计数拟 74→75。代码与测试尚未实施。

---

## 背景

`MatchPhase` 当前是“id + 展示数据 + 元数据 + 组件描述符表”的聚合根。元数据经 `AttributeBag` 承载,由 `MatchPhaseMetadata` 解释三个键:

- `records-history`:是否写对局历史/统计;
- `min-participants`:切换目标模式的人数下限;
- `max-participants`:切换目标模式的人数上限。

到 v1.20,这条机制的真实消费面已经明显收缩:

1. **`recordsHistory()` 没有生产消费者**。持久化已迁宿主线,框架没有统计落库行为;该键只剩声明与测试读取。
2. **人数窗只有一条生产消费链**。`SessionServiceImpl` 在切换 A4 预检人数,B 执行前再校验一次;没有其他框架机制读取 min/max。
3. **`AttributeBag` 只剩模式侧消费者**。地图词料已在 ADR-0026 整链退场,模式元数据删除后,该容器将完全没有消费者。
4. **展示数据只是结构性透传**。`displayName/description/icon` 经 `PhaseInfoView` 原样返回,主源码没有业务消费者;`PhaseInfoPort` 与 `svc.phaseInfo()` 只剩服务集和访问面透传。
5. **“纯组件容器”要求更窄边界**。模式声明应只持有身份与组件构成;展示、记史、容量政策不应继续占用聚合根字段。

继续保留元数据会形成“通用容器 + 三个约定键 + 两处切换分支”的完整机制,但其中两个语义没有生产消费者,另一个可以由宿主策略更自然地承接。

---

## 决策

1. **删除模式元数据整链**:
   - 删除 `MatchPhaseMetadata`;
   - 删除 `AttributeBag` 及 `Key`/`Builder`;
   - 删除 `MatchPhase.meta` / `meta()` / `Builder.metadata(...)`;
   - 删除三个约定键与全部帮助方法。

2. **`MatchPhase` 收缩为纯组件容器**:
   - 字段恰为 `id` 与 `components`;
   - 公开方法恰为 `verifyDependencies()`、`createInstance(...)`、`id()`、`components()`;
   - `Builder` 只保留 id、组件表、`addComponent(...)`、`build()`;
   - `ComponentEntry` 形状不变。

3. **删除展示字段与模板信息端口**:
   - 删除 `displayName/description/icon` 及对应 Builder 方法;
   - 删除 `PhaseInfoPort`;
   - 删除 `MatchPhaseInstanceServices.phaseInfo`,服务集由三成员收缩为 `self/components` 二成员;
   - 删除 `MatchPhaseInstanceAccess.phaseInfo()` 与 `PhaseInfoView` 链；
   - 在 `MatchPhaseInstancePort` / `MatchPhaseInstanceView` 增加明确的 `phaseId()` 只读口，避免删除模板信息端口后实例组件失去模式身份读口。

4. **删除人数切换限制**:
   - 删除切换 A4 人数窗预检;
   - 删除 B 段执行前人数重校验;
   - A4 作为历史空号退役,不复用;
   - 引擎不再因目标模式人数过多或过少拒绝切换。

5. **保留并收窄 `force`**:
   - `MatchPhaseSelection` record 形状不变;
   - `force` 只豁免最短驻留;
   - 删除 `PendingSwitch.forced()` 等失去消费者的辅助方法;
   - 回退切换仍使用 `force=true` 豁免驻留,但不再有人数下限豁免语义。

6. **能力迁移归宿主**:
   - 记史由宿主统计组件是否挂载及其自身配置决定;
   - 切换容量由宿主在调用 `SessionHandle.switchPhase(...)` 前检查,或由宿主会话级组件决定是否发起自动切换;
   - 运行中加入仍由 `JoinAdmission` / `JoinControlComponent` 处理;
   - 展示数据由宿主 GUI 或展示组件 `Specification` 持有。

7. **直接删除,不设兼容层**:
   - 不保留 deprecated `metadata(...)`、`meta()`、`phaseInfo()` stub;
   - 不新增 `MatchPhaseMeta` record 或替代键值袋;
   - 按 One-Version Rule 要求消费方重编译。

---

## 备选方案

### 1. 只删 metadata,保留展示字段与 PhaseInfoPort

**否决**。这只能得到“id + 展示数据 + 组件表”,仍不是严格纯组件容器;展示字段没有生产消费者,保留会让容器继续承载与组件装配无关的职责。

### 2. 用强类型 `MatchPhaseMeta` record 替代 AttributeBag

**否决**。强类型可以改善键拼写,但仍把记史与人数政策留在模式聚合根;`recordsHistory` 无生产消费者,人数窗将由宿主策略承接,替代 record 只会保留一层没有框架消费者的数据形状。

### 3. 把人数窗移入目标模式组件

**否决**。目标模式组件在切换通过后才创建,无法在切换前阻止自身;`JoinAdmission` 只决定成员进入实例,不能阻止切换。若强行支持,需要新增通用切换准入端口,重新扩大引擎机制,违背本次删除目标。

### 4. 保留 AttributeBag 作为宿主通用扩展袋

**否决**。地图侧退场后它只剩模式元数据一个消费者;删除该消费者后继续保留类,只得到一个零框架消费的“免检行李位”,与 21-D1 删除测试和 ADR-0026 的“声明 = 真实消费面”判据相悖。

### 5. 保留 deprecated 兼容方法一个版本

**否决**。项目已确立 One-Version Rule;兼容 stub 会长期保留死词汇,并让 `AggregatePurityTest` 与 API 基线继续携带已退场概念。

---

## 影响

### 正面

- `MatchPhase` 边界更窄:身份 + 组件构成 + 装配期方法;
- 删除一个容器类、一个元数据帮助类、一个模板信息端口;
- 切换管线少两处人数分支,异步准备后不再重校验人数;
- 记史与容量政策回到真正需要它们的宿主层;
- 展示数据不再污染模式聚合根;
- 架构冻结更简单:四方法、两字段、两成员。

### 负面

- 公共契约破坏:旧插件调用 `metadata(...)`、`meta()`、`displayName()`、`svc().phaseInfo()` 会断编译或运行期失败;
- 删除类会导致旧编译物 `NoClassDefFoundError`;
- 依赖人数窗的宿主必须自行迁移切换策略;
- 依赖框架展示字段的宿主必须把展示数据迁到 GUI 或组件 Spec;
- `MatchPhaseInstanceServices` 与 `AggregatePurityTest` 的冻结基数需要正式重录。

### 不变项

- `HydrokarbsApi` 9 方法与 `SessionHandle` 6 法签名;
- `MatchPhaseProvider#build()`;
- `MatchPhaseSelection(provider, mapId, force)` 形状;
- `ComponentEntry` 形状与组件依赖校验算法;
- `JoinAdmission` / `JoinControlComponent`;
- `Handoff`、地图解析、世界生命周期、回退单通道;
- `config.yml` 与 `config-version=5`。

---

## 与既有决策的关系

- **强化 ADR-0002**:聚合根零行为原则不变,本决策进一步删除与组件装配无关的数据字段。
- **部分取代 ADR-0017 的现役容器留存结论**:`AttributeBag` 不再有模式侧消费者,整类退场;旧命名空间属性袋机制继续废止,不复活。
- **部分取代 ADR-0026 的“AttributeBag / MatchPhaseMetadata 留役模式侧”**:地图显式 id、注册唯一性判据、地图词料退场结论不变,只删除模式侧留存。
- **部分更新 ADR-0019**:limbo 仍是零组件回退模式,但 meta `(false, 0, MAX)` 形状随元数据机制删除;回退本体与 `fallback-enabled` 不变。
- **★22 / ★25 / ★44**:在实施时按新契约重录,不是放宽断言;新增字段冻结断言防止元数据重新长回。

---

## 验收(拟)

1. `MatchPhaseMetadata` 与 `AttributeBag` 类不存在;
2. `MatchPhase` 非静态字段恰为 `id/components`,公开方法恰为四法;
3. `PhaseInfoPort` 与 `phaseInfo()` 在源码和 API 基线零残留;
4. `SessionServiceImpl` 无 A4 人数窗与 B 人数重校验;
5. `force` 仍能豁免最短驻留,非 force 仍受驻留限制;
6. 空名册与较大名册均可切入无元数据模式;
7. 回退、JoinAdmission、组件依赖校验、地图检查和世界释放行为不回退;
8. `AggregatePurityTest`、`MatchPhaseInstanceServicesMembersTest`、`ApiSurfaceTest` 全绿;
9. `.\gradlew.bat build` 与 `.\gradlew.bat runServer` 通过,插件 enable 成功。
