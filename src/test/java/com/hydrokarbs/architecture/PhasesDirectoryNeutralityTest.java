package com.hydrokarbs.architecture;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * 框架对 {@code modes/} 配置目录保持中立(★73;35 号修正案):框架不读取、
 * 不创建、不反应 {@code plugins/HydroKarbs/modes/} 的任何字段——该目录纯为
 * 消费方插件自读自治的约定位置,模式参数(若有)由提供方自读自管。
 *
 * <p>机械化三断言,扫 main 源集全部 Java 源码(引擎/桥/组件/装配一并中立):
 * (a) 无词元 {@code MatchPhaseConfig}(类型已整体退场,词元形态回潮即红);
 * (b) 无内容含 {@code modes/} 的字符串字面量(字符级扫描区分注释与串,
 * 注释提及不误伤);(c) 无 {@code resolve} 指向 modes 目录的调用。
 * 风格对齐 {@code EngineHasNoPhaseStringsTest};零 Bukkit import。
 */
class PhasesDirectoryNeutralityTest {

    /** 扫描根:main 源集全量(框架任何一角都不得长出 modes 目录触点)。 */
    private static final Path SCAN_ROOT = Path.of("src/main/java");

    /** (a) 判据:词元级匹配(词边界两侧非 Java 标识符字符)。 */
    private static final Pattern MATCH_PHASE_CONFIG_TOKEN =
            Pattern.compile("\\bMatchPhaseConfig\\b");

    /** (c) 判据:resolve 的实参字面量恰为 modes 目录名。 */
    private static final Pattern RESOLVE_PHASES_DIR =
            Pattern.compile("\\.resolve\\(\\s*\"modes\"\\s*\\)");

    @Test
    void mainSourcesStayNeutralToPhasesDirectory() throws IOException {
        List<String> tokenHits = new ArrayList<>();
        List<String> literalHits = new ArrayList<>();
        List<String> resolveHits = new ArrayList<>();
        int scannedFiles = 0;
        if (Files.isDirectory(SCAN_ROOT)) {
            List<Path> files;
            try (Stream<Path> walk = Files.walk(SCAN_ROOT)) {
                files = walk.filter(path -> path.toString().endsWith(".java")).sorted().toList();
            }
            scannedFiles = files.size();
            for (Path file : files) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String where = file + ":" + (i + 1);
                    if (MATCH_PHASE_CONFIG_TOKEN.matcher(line).find()) {
                        tokenHits.add(where + ": " + line.trim());
                    }
                    if (RESOLVE_PHASES_DIR.matcher(line).find()) {
                        resolveHits.add(where + ": " + line.trim());
                    }
                }
                for (String literal : stringLiterals(source)) {
                    if (literal.contains("modes/")) {
                        literalHits.add(file + ": \"" + literal + "\"");
                    }
                }
            }
        }
        assertTrue(scannedFiles > 0,
                "main 源集必须被扫描到文件(零文件 = 扫描哑火)");
        assertTrue(tokenHits.isEmpty(),
                () -> "main 源集出现词元 MatchPhaseConfig(★73;类型已整体退场,禁止回潮)。命中 "
                        + tokenHits.size() + " 处:\n" + String.join("\n", tokenHits));
        assertTrue(literalHits.isEmpty(),
                () -> "main 源集出现内容含 modes/ 的字符串字面量(★73;框架不读取、不创建、"
                        + "不反应 modes 目录)。命中 " + literalHits.size() + " 处:\n"
                        + String.join("\n", literalHits));
        assertTrue(resolveHits.isEmpty(),
                () -> "main 源集出现 resolve 指向 modes 目录的调用(★73;modes 目录纯为消费方"
                        + "插件自读自治的约定位置)。命中 " + resolveHits.size() + " 处:\n"
                        + String.join("\n", resolveHits));
    }

    /**
     * 提取源码里的全部字符串字面量(普通串 + 文本块;注释/字符字面量排除)。
     * 逐字符状态机:注释段直接跳过;普通串到未转义引号收口;文本块按闭合
     * {@code """} 定界(转义三连引号属极端边角,本守门按朴素定界处理)。
     */
    private static List<String> stringLiterals(String source) {
        List<String> literals = new ArrayList<>();
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < n && source.charAt(i + 1) == '/') {
                while (i < n && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(n, i + 2);
            } else if (c == '\'') {
                i++;
                while (i < n && source.charAt(i) != '\'') {
                    i = source.charAt(i) == '\\' ? i + 2 : i + 1;
                }
                i++;
            } else if (c == '"') {
                if (i + 2 < n && source.charAt(i + 1) == '"' && source.charAt(i + 2) == '"') {
                    int end = source.indexOf("\"\"\"", i + 3);
                    int stop = end < 0 ? n : end;
                    literals.add(source.substring(i + 3, stop));
                    i = end < 0 ? n : end + 3;
                } else {
                    StringBuilder literal = new StringBuilder();
                    i++;
                    while (i < n && source.charAt(i) != '"') {
                        if (source.charAt(i) == '\\' && i + 1 < n) {
                            literal.append(source.charAt(i + 1));
                            i += 2;
                        } else {
                            literal.append(source.charAt(i));
                            i++;
                        }
                    }
                    i++;
                    literals.add(literal.toString());
                }
            } else {
                i++;
            }
        }
        return literals;
    }
}
