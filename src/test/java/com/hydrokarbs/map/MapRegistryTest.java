package com.hydrokarbs.map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.hydrokarbs.engine.port.ResetStrategy;
import com.hydrokarbs.testkit.MapTestKit;

/**
 * 地图目录(施工计划 2.2「测试与验收」;§15.2 引用原子替换;★单注册通道收敛;
 * ★v1.20 词料退场新基准):{@code register}/{@code unregister} 语义——注册保序
 * (目录顺序 = 注册序)、id 查重响亮抛点名先到者(同一 id 再注册必撞;id 显式
 * 声明,不再由目录名派生)、同一规范化绝对路径可在不同 id 下重复注册 = 合法
 * (★用户裁决 2026-11-22:允许同模板不同 id;旧「同模板不可双注册」不变式放弃,
 * 注册唯一性判据只有 id)、世界目录缺失/非目录响亮抛带完整绝对路径、摘除幂等
 * no-op;{@code byId}/{@code all} 查询;摘除后持有旧快照者不受影响(不可变快照
 * 语义);注册保存同一不可变声明实例(record 纯静态值,注册后不存在改动通道);
 * 无参构造为唯一构造口(模板根注入口已随去模板根删除,反射守卫)。
 * 离线:零 Bukkit import,世界目录落盘走 MapTestKit fixture。
 */
class MapRegistryTest {

    @TempDir
    Path tempDir;

    @Test
    void emptyRegistryQueriesReturnEmpty() {
        MapRegistry registry = new MapRegistry();
        assertTrue(registry.all().isEmpty());
        assertTrue(registry.byId("nothing").isEmpty());
    }

    @Test
    void registerKeepsOrderAndQueriesWork() {
        MapRegistry registry = new MapRegistry();
        MapTestKit.registered(registry, tempDir, "m1");
        MapTestKit.registered(registry, tempDir, "m2");
        MapTestKit.registered(registry, tempDir, "m3");

        assertEquals("m1", registry.byId("m1").orElseThrow().id(), "byId 命中(显式 id)");
        assertTrue(registry.byId("ghost").isEmpty());

        assertEquals(3, registry.all().size());
        assertEquals(List.of("m1", "m2", "m3"), registry.all().stream().map(MapDefinition::id).toList(),
                "目录顺序 = 注册序(先注册者在前)");
    }

    @Test
    void worldDirectoryMustExistAndBeDirectoryWithAbsolutePathInMessage() {
        MapRegistry registry = new MapRegistry();
        // 缺失:未落盘即注册 → 响亮抛,消息带完整绝对路径(20-D3 ★v1.8 口径)
        Path missing = tempDir.resolve("ghost_map");
        MapDefinition ghost = MapTestKit.declaration("ghost_map", missing);
        IllegalArgumentException absent = assertThrows(IllegalArgumentException.class,
                () -> registry.register(new Object(), ghost),
                "世界目录缺失 → 响亮抛(20-D3;14.39:注册期校验才有意义)");
        assertTrue(absent.getMessage().contains("ghost_map"), "点名地图 id: " + absent.getMessage());
        assertTrue(absent.getMessage().contains(missing.toAbsolutePath().toString()),
                "带完整绝对路径(★v1.8 detail 口径): " + absent.getMessage());

        // 非目录:同路径是个文件 → 同一响亮闸(路径存在但非目录)
        assertDoesNotThrow(() -> Files.writeString(missing, "not-a-directory"),
                "前置:把同路径写成文件");
        assertTrue(Files.isRegularFile(missing), "前置:路径已存在但为文件");
        IllegalArgumentException notDir = assertThrows(IllegalArgumentException.class,
                () -> registry.register(new Object(), ghost),
                "非目录(文件)→ 响亮抛(20-D3)");
        assertTrue(notDir.getMessage().contains(missing.toAbsolutePath().toString()),
                "非目录拒绝同样带绝对路径: " + notDir.getMessage());

        // 框架照常(★55:拒绝不留半注册态)
        assertTrue(registry.all().isEmpty());
    }

    @Test
    void duplicateIdAgainstRegisteredMapNamesFirstArriver() throws IOException {
        MapRegistry registry = new MapRegistry();
        Object first = new Object();
        MapTestKit.registered(registry, first, tempDir, "shared");

        // 同一 id 再注册 → 必撞查重闸(★v1.20:id 显式声明,撞名与路径无关);
        // 后来者带不同路径与策略以证明目录保留的是先到者声明
        // (路径先落盘以越过存在性闸,专测查重闸——注册期校验先目录后 id)
        Path anotherDir = tempDir.resolve("another_dir");
        Files.createDirectories(anotherDir);
        MapDefinition latecomer = new MapDefinition("shared", anotherDir,
                ResetStrategy.TEMPLATE_RESTORE);

        IllegalStateException duplicate = assertThrows(IllegalStateException.class,
                () -> registry.register(new Object(), latecomer),
                "重复 id → 同一闸响亮抛(同一注册通道,20-D3)");
        assertTrue(duplicate.getMessage().contains("shared")
                && duplicate.getMessage().contains("先到者"), "点名先到者与其来源: " + duplicate.getMessage());
        assertEquals(1, registry.all().size(), "先到者保留,后来者不入目录");
        assertEquals(tempDir.resolve("shared").toAbsolutePath().normalize(),
                registry.byId("shared").orElseThrow().worldDirectoryPath(),
                "先到者声明原样保留(后来者的路径未覆盖)");
        assertEquals(ResetStrategy.REUSE_DIRTY, registry.byId("shared").orElseThrow().resetStrategy(),
                "先到者的策略原样保留(后来者的声明被拒,20-D3 先到者保留)");
    }

    @Test
    void registeredDeclarationIsTheSameImmutableInstance() throws IOException {
        MapRegistry registry = new MapRegistry();
        Path dir = tempDir.resolve("frozen");
        Files.createDirectories(dir);                   // 注册期校验要求目录先落盘
        MapDefinition declared = new MapDefinition("frozen", dir, ResetStrategy.TEMPLATE_RESTORE);

        MapDefinition returned = registry.register(new Object(), declared);

        MapDefinition stored = registry.byId("frozen").orElseThrow();
        assertSame(declared, returned, "register 返回同一声明实例(交成品不交工厂,20-D1)");
        assertSame(declared, stored, "目录保存同一声明实例(record 纯静态值,注册后不存在改动通道)");
        assertEquals(ResetStrategy.TEMPLATE_RESTORE, stored.resetStrategy(), "声明值原样可读");
    }

    /** 同一规范化绝对路径在两个不同 id 下重复注册 = 合法(★用户裁决 2026-11-22):
     *  两条目并存、各自可被 byId 选中、注册序保持;同一模板双注册是显式支持形态。 */
    @Test
    void sameTemplateRegistersUnderDifferentIdsAndBothSelectable() throws IOException {
        MapRegistry registry = new MapRegistry();
        Path template = tempDir.resolve("template_world");
        Files.createDirectories(template);             // 同一世界目录(同模板)两个 id 共用

        MapDefinition first = registry.register(new Object(),
                new MapDefinition("arena_a", template, ResetStrategy.REUSE_DIRTY));
        MapDefinition second = registry.register(new Object(),
                new MapDefinition("arena_b", template, ResetStrategy.TEMPLATE_RESTORE));

        assertEquals(2, registry.all().size(), "两条目并存(id 是唯一性判据,路径不是)");
        assertEquals(List.of("arena_a", "arena_b"), registry.all().stream()
                        .map(MapDefinition::id).toList(),
                "目录顺序 = 注册序(后注册者居后)");
        assertSame(first, registry.byId("arena_a").orElseThrow(), "id=arena_a 选中先注册条目");
        assertSame(second, registry.byId("arena_b").orElseThrow(), "id=arena_b 选中后注册条目");
        assertEquals(template.toAbsolutePath().normalize(),
                registry.byId("arena_a").orElseThrow().worldDirectoryPath(),
                "两 id 指向同一规范化模板路径");
        assertEquals(template.toAbsolutePath().normalize(),
                registry.byId("arena_b").orElseThrow().worldDirectoryPath(),
                "同模板双注册,路径各自可读");
        assertEquals(ResetStrategy.REUSE_DIRTY, registry.byId("arena_a").orElseThrow().resetStrategy(),
                "各条目声明独立(策略各自保留)");
        assertEquals(ResetStrategy.TEMPLATE_RESTORE, registry.byId("arena_b").orElseThrow().resetStrategy(),
                "同模板不同处置策略也合法(声明是纯静态值)");
    }

    @Test
    void unregisterRemovesAndIsIdempotentNoOp() {
        MapRegistry registry = new MapRegistry();
        Object provider = new Object();
        MapTestKit.registered(registry, provider, tempDir, "m1");

        assertTrue(registry.unregister(provider, "m1"), "注册式摘除成功(20-D4)");
        assertTrue(registry.byId("m1").isEmpty(), "摘除后目录移除");
        assertFalse(registry.unregister(provider, "m1"), "已不在目录 = 幂等 no-op");
        assertFalse(registry.unregister(new Object(), "never_registered"),
                "未知 id = 幂等 no-op");
        assertTrue(registry.all().isEmpty());
    }

    @Test
    void oldSnapshotHolderUnaffectedByUnregister() {
        MapRegistry registry = new MapRegistry();
        MapTestKit.registered(registry, tempDir, "m1");
        MapDefinition oldSnapshot = registry.byId("m1").orElseThrow();

        assertTrue(registry.unregister(new Object(), "m1"));

        // 持有旧快照者不受摘除影响:record 纯静态值,旧引用照常可读(★v1.20 新形状)
        assertEquals("m1", oldSnapshot.id());
        assertEquals(tempDir.resolve("m1").toAbsolutePath().normalize(),
                oldSnapshot.worldDirectoryPath());
    }

    @Test
    void registeredIdsOfReturnsProviderOwnIds() {
        MapRegistry registry = new MapRegistry();
        Object provider = new Object();
        MapTestKit.registered(registry, provider, tempDir, "m1");
        MapTestKit.registered(registry, new Object(), tempDir, "m2");

        assertEquals(Set.of("m1"), registry.registeredIdsOf(provider),
                "按提供方身份键过滤(7.2 要点 4 同款)");
    }

    /** 模板根注入构造口已随去模板根删除(★收敛守卫:单参构造缺席;无参构造 = 唯一构造口)。 */
    @Test
    void rootInjectingConstructorIsGoneWithPathConvention() throws Exception {
        assertThrows(NoSuchMethodException.class,
                () -> MapRegistry.class.getDeclaredConstructor(Path.class),
                "模板根注入构造必须已删除——注册校验直接验声明路径(★v1.8)");
        assertEquals(1, MapRegistry.class.getDeclaredConstructors().length,
                "构造口唯一(无参);其余注入口一律缺席");
    }
}
