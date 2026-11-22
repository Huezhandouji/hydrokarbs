package com.hydrokarbs.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.hydrokarbs.engine.port.ResetStrategy;
import com.hydrokarbs.map.MapDefinition;
import com.hydrokarbs.map.MapRegistry;

/**
 * 地图注册造数器(★单注册通道收敛后的 testkit 共享 fixture,2026-10-27;
 * ★v1.8 按新基准改写:声明按路径直交,无模板根——落盘即声明目录本体;
 * ★v1.20 词料退场:声明改显式 id 形态,标签/TAGS 词料键随机制删除):
 * 为地图落盘世界目录({@code <parent>/<id>/},14.39「先落盘后注册」的离线代偿;
 * 目录名与 id 同名是本 kit 的造数惯例,非框架约束——id 是显式声明的唯一性来源)
 * + 构造显式 id 新形状声明(缺省策略 {@link ResetStrategy#REUSE_DIRTY})+ 以假
 * provider(身份键)调 {@link MapRegistry#register},与 api 注册通道同一入口。
 *
 * <p>临时目录自理:{@link #newMapsDir()} 建系统临时目录下唯一父目录,进程退出时
 * 统一递归清理;能用 JUnit {@code @TempDir} 的调用点优先传 {@code @TempDir} 下目录
 * (框架自身的 per-test 清理)。离线:零 Bukkit import,provider 身份键用普通对象
 * (身份比较,7.2 要点 4 同款;生产 = org.bukkit.plugin.Plugin)。
 */
public final class MapTestKit {

    /** 本类造出的全部临时父目录(进程退出时统一递归清理)。 */
    private static final List<Path> ROOTS = new ArrayList<>();

    /** 便捷版假 provider(身份键;身份比较语义,toString 可读便于诊断)。 */
    private static final Object PROVIDER = new Object() {
        @Override
        public String toString() {
            return "map-testkit-provider";
        }
    };

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            for (Path root : ROOTS) {
                deleteRecursively(root);
            }
        }, "map-testkit-temp-cleanup"));
    }

    private MapTestKit() {
    }

    /**
     * 自理临时父目录(系统临时目录下唯一子目录;声明目录落盘的挂点)。
     * 无 JUnit {@code @TempDir} 可用的装配点(SwitchHarness 等自足基座)用本口。
     */
    public static Path newMapsDir() {
        try {
            Path root = Files.createTempDirectory("hydrokarbs-map-declarations");
            synchronized (ROOTS) {
                ROOTS.add(root);
            }
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException("临时地图目录创建失败", e);
        }
    }

    /** 声明构造(★v1.20 显式 id;目录不必存在——存在性是注册期/获取期校验的事;
     *  缺省策略 REUSE_DIRTY 走两参便利构造)。 */
    public static MapDefinition declaration(String id, Path worldDirectoryPath) {
        return new MapDefinition(id, worldDirectoryPath);
    }

    /** 声明构造(带副本处置策略;★v1.20 显式 id 第一参,策略走三参构造)。 */
    public static MapDefinition declaration(String id, Path worldDirectoryPath,
                                            ResetStrategy resetStrategy) {
        return new MapDefinition(id, worldDirectoryPath, resetStrategy);
    }

    /**
     * 落盘 {@code <parent>/<id>} 世界目录并以 {@code provider} 身份注册
     * (id 显式声明;返回注册的同一声明实例)。
     *
     * @param registry 目标目录;parent 落盘父目录(@TempDir 或自理临时目录);
     *                  provider 身份键(任意对象);id 地图 id(显式声明,
     *                  亦是本 kit 的落盘目录名——造数惯例,非框架约束)
     */
    public static MapDefinition registered(MapRegistry registry, Object provider, Path parent,
                                           String id) {
        Path dir = parent.resolve(id);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException("世界目录落盘失败: " + dir, e);
        }
        return registry.register(provider, declaration(id, dir));
    }

    /** 全声明便捷版(身份键 = 本类专用 PROVIDER;世界目录落盘自理)。 */
    public static MapDefinition registered(MapRegistry registry, Path parent, String id) {
        return registered(registry, PROVIDER, parent, id);
    }

    /** 已备好世界目录与声明的直录口(调用方自理落盘与声明构造)。 */
    public static MapDefinition registered(MapRegistry registry, Object provider,
                                           MapDefinition map) {
        return registry.register(provider, map);
    }

    /** 已备好声明的直录便捷版(身份键 = 本类专用 PROVIDER)。 */
    public static MapDefinition registered(MapRegistry registry, MapDefinition map) {
        return registered(registry, PROVIDER, map);
    }

    /** 递归删除(进程退出清理专用;目录树浅,不追求原子性)。 */
    private static void deleteRecursively(Path root) {
        try (var paths = Files.walk(root)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (IOException ignored) {
                    // 退出清理尽力而为:删除失败不阻断其余根的清理
                }
            });
        } catch (IOException ignored) {
            // 同上:退出清理尽力而为
        }
    }
}
