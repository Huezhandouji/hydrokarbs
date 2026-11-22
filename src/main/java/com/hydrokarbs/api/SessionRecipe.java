package com.hydrokarbs.api;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.hydrokarbs.engine.component.SessionComponent;
import com.hydrokarbs.engine.phase.MatchPhaseProvider;

/**
 * 会话配方:单次贡献的建会话声明(D14 通道二;§7.3「受限开放」)——
 * {@link HydrokarbsApi#createSession} 的唯一参数形态(★v1.4;便捷工厂 {@link #of})。
 *
 * <p><b>会话级组件的创建期进入点(★v1.19/37 号)</b>:
 * {@code extraComponents}(配方直传;贡献通道一整体退场,无收录合并)——与运行期
 * {@code SessionHandle#addSessionComponent} 附着(单件/单向)并称两大进入点;
 * 模式仍无权贡献。统一过装配闸:
 * 组件 id 查重 / 缺必需依赖 → {@code createSession} <b>响亮抛</b>(装配期失败
 * 代价低,§7.3)。
 *
 * <p>{@code initialPhase} 首切换目标模式工厂(★v1.18/36 号,ADR-0024:切换/建会话
 * 时直传工厂,不经注册表查 id;工厂产出坏模板——build 抛 / 缺必需依赖——
 * {@code createSession} 响亮抛,§12.1 口径自「未注册 id」迁移);{@code initialMapId}
 * 钉图(空白 = 未指定;非空白置会话地图池<b>首位</b>,首切换自动挑图按池序,§3.2-A3;
 * 键 = 地图显式 id,★v1.20/38 号,ADR-0026);{@code mapPool} 会话地图池;{@code extraComponents}
 * 单次贡献组件描述符({@code Specification} 在 §7.2 白名单)。
 */
public record SessionRecipe(MatchPhaseProvider initialPhase, Optional<String> initialMapId,
                            List<String> mapPool,
                            List<SessionComponent.Specification<?>> extraComponents) {

    public SessionRecipe {
        Objects.requireNonNull(initialPhase, "initialPhase");
        Objects.requireNonNull(initialMapId, "initialMapId");
        Objects.requireNonNull(mapPool, "mapPool");
        Objects.requireNonNull(extraComponents, "extraComponents");
        mapPool = List.copyOf(mapPool);
        extraComponents = List.copyOf(extraComponents);
    }

    /** 便捷工厂(07 §7.1 骨架):钉图 + 空池 + 零单次贡献;{@code mapId} 为 null 视同未钉图。 */
    public static SessionRecipe of(MatchPhaseProvider phase, String mapId) {
        return new SessionRecipe(phase, Optional.ofNullable(mapId), List.of(), List.of());
    }
}
