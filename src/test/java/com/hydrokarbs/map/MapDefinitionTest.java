package com.hydrokarbs.map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.hydrokarbs.engine.AttributeBag;
import com.hydrokarbs.engine.phase.MatchPhaseMetadata;
import com.hydrokarbs.engine.port.ResetStrategy;

/**
 * 地图声明构造与 id 校验基准(★v1.20 词料退场新形状):id 显式声明(第一分量,
 * 契约一)——两参便利构造缺省 {@link ResetStrategy#REUSE_DIRTY};id 构造期校验
 * 文件名安全(去首尾空白后为空、路径分隔符/冒号/通配符等响亮抛;非 ASCII 如中文
 * 允许——沿袭目录名派生时代的既成事实);路径仍规范化绝对路径。
 * 附:模式词料容器 {@link AttributeBag} 冻结纪律断言保留(契约十:模式侧
 * {@link MatchPhaseMetadata} 仍在用;★v1.20 起用例改用模式约定键,地图 TAGS
 * 词料键已随机制删除)。离线:零 Bukkit import。
 */
class MapDefinitionTest {

    @Test
    void twoArgConstructorDefaultsToReuseDirty() {
        MapDefinition declaration = new MapDefinition("map_a", Path.of("map_a"));

        assertEquals(ResetStrategy.REUSE_DIRTY, declaration.resetStrategy(),
                "两参构造缺省 REUSE_DIRTY(未声明即复用)");
        assertEquals("map_a", declaration.id(), "id 显式声明(第一分量)");
        assertEquals(Path.of("map_a").toAbsolutePath().normalize(), declaration.worldDirectoryPath(),
                "路径仍规范化绝对路径(路径即权威)");
    }

    @Test
    void threeArgConstructorKeepsDeclaredStrategyAndExplicitId() {
        MapDefinition declaration = new MapDefinition("map_b", Path.of("anywhere_else"),
                ResetStrategy.TEMPLATE_RESTORE);

        assertEquals(ResetStrategy.TEMPLATE_RESTORE, declaration.resetStrategy(),
                "三参构造保留声明策略");
        assertEquals("map_b", declaration.id(), "id 与目录名脱钩(显式声明的唯一性来源)");
    }

    // ── ★v1.20 id 文件名安全校验(响亮抛;id 参与副本目录命名与钉图键) ──

    @Test
    void blankIdIsLoudlyRejected() {
        for (String blank : new String[] {"", "   ", "\t"}) {
            IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                    () -> new MapDefinition(blank, Path.of("map_blank")),
                    "空白 id → 响亮抛: \"" + blank + "\"");
            assertTrue(rejected.getMessage().contains("空白"), "消息点名空白: " + rejected.getMessage());
        }
    }

    @Test
    void illegalIdCharactersAndDotNamesAreLoudlyRejected() {
        // 逐类点名:路径分隔符(正斜杠与反斜杠)、冒号、星号、问号、双引号、尖括号、竖线、控制字符
        for (String illegal : new String[] {"a/b", "a\\b", "a:b", "a*b", "a?b",
                "a\"b", "a<b", "a>b", "a|b", "a\nb"}) {
            IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                    () -> new MapDefinition(illegal, Path.of("map_dir")),
                    "含文件名不安全字符 → 响亮抛: \"" + illegal + "\"");
            assertTrue(rejected.getMessage().contains("文件名不安全"),
                    "消息点名不安全字符: " + rejected.getMessage());
        }
        // 目录保留名:「.」「..」构成目录穿越,单独一闸
        for (String reserved : new String[] {".", ".."}) {
            IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                    () -> new MapDefinition(reserved, Path.of("map_dir")),
                    "目录保留名 → 响亮抛: \"" + reserved + "\"");
            assertTrue(rejected.getMessage().contains("不得为"),
                    "消息点名目录保留名: " + rejected.getMessage());
        }
    }

    @Test
    void nonAsciiIdStaysLegalAsLegacyFact() {
        assertDoesNotThrow(() -> new MapDefinition("竞技场", Path.of("arena")),
                "非 ASCII 如中文允许(沿袭目录名派生时代的既成事实)");
    }

    // ── 模式词料容器冻结纪律(契约十:模式侧仍在用;键例改用 MatchPhaseMetadata) ──

    @Test
    void bagHasNoPublicWritePortAfterBuild() {
        Set<String> publicMethods = Arrays.stream(AttributeBag.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> !method.isSynthetic())
                .map(Method::getName)
                .collect(Collectors.toSet());
        assertEquals(Set.of("empty", "get", "getOrDefault", "has"), publicMethods,
                "构造即冻结:公开面只有读口(写只经 Builder)");
        assertTrue(Arrays.stream(AttributeBag.class.getDeclaredFields())
                        .noneMatch(field -> Modifier.isPublic(field.getModifiers())),
                "无公开字段写口");
    }

    @Test
    void builtBagIsDecoupledFromSourceMap() {
        Map<AttributeBag.Key<Integer>, Integer> source = new HashMap<>();
        source.put(MatchPhaseMetadata.MAX_PARTICIPANTS, 7);
        AttributeBag.Builder builder = new AttributeBag.Builder();
        source.forEach(builder::put);
        AttributeBag bag = builder.build();

        source.put(MatchPhaseMetadata.MAX_PARTICIPANTS, 9);
        source.remove(MatchPhaseMetadata.MAX_PARTICIPANTS);

        assertEquals(7, bag.getOrDefault(MatchPhaseMetadata.MAX_PARTICIPANTS, 0),
                "build 即拷贝:来源 Map 后续改动不影响容器读值");
    }

    @Test
    void emptyIsSharedInstanceAndBuilderBuildConvergesToIt() {
        assertSame(AttributeBag.empty(), AttributeBag.empty(),
                "empty() 返回同一共享实例");
        assertSame(AttributeBag.empty(), new AttributeBag.Builder().build(),
                "空 Builder 的 build() 同样收敛到共享实例");
        assertTrue(AttributeBag.empty().get(MatchPhaseMetadata.MIN_PARTICIPANTS).isEmpty(),
                "空词料无约定键(缺席 = 中性缺省,模式侧读法)");
    }
}
