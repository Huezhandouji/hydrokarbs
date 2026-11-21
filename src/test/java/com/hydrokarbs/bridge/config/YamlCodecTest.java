package com.hydrokarbs.bridge.config;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * YAML 编解码器(15-适配 §15.2;施工计划 2.2「测试与验收」):read 单口
 * (唯一读口 = config.yml)——格式错误 → {@link ConfigException} 带文件名与
 * 解析器行号;空文件 → 空映射可用(铁律 1)。离线:零 Bukkit import。
 */
class YamlCodecTest {

    @TempDir
    Path tempDir;

    private final YamlCodec codec = new YamlCodec();

    private Path write(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    @Test
    void malformedYamlFailsWithFileNameAndLine() throws IOException {
        Path file = write("bad-syntax.yml", """
                rounds:
                 oops: [unclosed
                """);
        ConfigException e = assertThrows(ConfigException.class, () -> codec.read(file));
        assertTrue(e.getMessage().contains("bad-syntax.yml"),
                "异常消息必须带文件名: " + e.getMessage());
        assertTrue(e.getMessage().contains("line"),
                "格式错误消息应含解析器定位(行号): " + e.getMessage());
    }

    @Test
    void emptyFileYieldsUsableEmptyMapping() throws IOException {
        Path file = write("empty.yml", "");
        Map<String, Object> root = codec.read(file);
        assertTrue(root.isEmpty(), "空文件 → 空映射(铁律 1)");
    }
}
