package com.hydrokarbs.bridge.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 配置仓库(施工计划 2.2「测试与验收」;§15.2):{@code saveDefaults} 幂等
 * (二次调用不覆盖已存在文件);{@code loadAll} 只装 {@code config.yml},
 * {@code ConfigView} 惰性读取(文件换新再装载即读到新值)。
 * 离线:默认资源源以临时目录实现注入,零 Bukkit 触点。
 */
class ConfigRepositoryTest {

    @TempDir
    Path dataDir;

    @TempDir
    Path defaultsDir;

    private ConfigRepository repository;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(defaultsDir.resolve("config.yml"),
                "config-version: 2\nengine:\n  tick-period: 3\n", StandardCharsets.UTF_8);
        // 默认资源源:临时目录直读(替代插件 jar 读取——生产装配的唯一 Bukkit 触点)
        repository = new ConfigRepository(dataDir, name -> {
            Path file = defaultsDir.resolve(name);
            return Files.isRegularFile(file) ? Files.newInputStream(file) : null;
        });
    }

    @Test
    void saveDefaultsIsIdempotentAndNeverOverwrites() throws IOException {
        repository.saveDefaults();
        Path config = dataDir.resolve("config.yml");
        assertTrue(Files.isRegularFile(config), "首次释放默认 config.yml");

        // 用户改过配置 → 二次启动不覆盖
        Files.writeString(config, "config-version: 2\nengine:\n  tick-period: 99\n",
                StandardCharsets.UTF_8);
        repository.saveDefaults();
        assertEquals("99", Files.readAllLines(config, StandardCharsets.UTF_8).stream()
                .filter(line -> line.contains("tick-period")).findFirst().orElse("")
                .split(":")[1].trim(), "已存在的用户配置不得被默认资源覆盖");
    }

    @Test
    void configViewReadsMainConfigLazily() throws IOException {
        repository.saveDefaults();                          // 释放默认(tick-period: 3)
        repository.loadAll();
        assertEquals(3, repository.get("engine.tick-period", 1));
        assertEquals("def", repository.get("absent.key", "def"));

        // /reload 语义:底层文件换新 → 再次 loadAll → get 读到新值(★39 惰性)
        Files.writeString(dataDir.resolve("config.yml"),
                "engine:\n  tick-period: 7\n", StandardCharsets.UTF_8);
        repository.loadAll();
        assertEquals(7, repository.get("engine.tick-period", 1));
    }
}
