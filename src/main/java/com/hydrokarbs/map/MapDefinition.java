package com.hydrokarbs.map;

import java.nio.file.Path;
import java.util.Objects;

import com.hydrokarbs.engine.port.ResetStrategy;

/**
 * 地图声明:不可变 record,两样纯静态值——世界目录路径 + 副本处置策略;
 * id 显式声明(第一分量,★v1.20 词料退场:不再由目录名派生),是目录查重/
 * 副本命名/钉图键的唯一性同一来源。
 *
 * <p><b>路径即权威</b>:入参 {@code toAbsolutePath().normalize()} 规范化为绝对
 * 路径,构造后不再重解析;id 构造期校验文件名安全(id 参与副本目录命名与钉图键,
 * 去空白非空、禁路径分隔符/冒号/通配符等,响亮抛;非 ASCII 如中文允许——沿袭
 * 目录名派生时代的既成事实);世界目录存在性/查重在注册口把关(MapRegistry)。
 *
 * <p>冻结由 record 不可变性结构保证(§2.7);零 Bukkit 依赖,World/Location
 * 换算推迟到消费点。
 */
public record MapDefinition(String id, Path worldDirectoryPath, ResetStrategy resetStrategy) {

    public MapDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(worldDirectoryPath, "worldDirectoryPath");
        Objects.requireNonNull(resetStrategy, "resetStrategy");
        if (id.strip().isEmpty()) {
            throw new IllegalArgumentException("地图 id 为空白(去首尾空白后为空): \""
                    + id + "\"(id 显式声明,★v1.20:目录查重/副本命名/钉图键的唯一性来源)");
        }
        requireFileNameSafe(id);
        worldDirectoryPath = worldDirectoryPath.toAbsolutePath().normalize();
    }

    /**
     * 二参便利构造:{@code resetStrategy} 缺省 {@link ResetStrategy#REUSE_DIRTY}
     * (未声明即复用,缺省语义维持现行为)。id 是第一参——要声明处置策略请用三参构造。
     */
    public MapDefinition(String id, Path worldDirectoryPath) {
        this(id, worldDirectoryPath, ResetStrategy.REUSE_DIRTY);
    }

    /**
     * id 文件名安全校验(id 参与副本目录命名与钉图键,★v1.20):禁路径分隔符
     * (正斜杠与反斜杠)、冒号、星号、问号、双引号、尖括号、竖线、控制字符,
     * 且不得等于 {@code .} 或 {@code ..};非 ASCII 如中文允许——沿袭目录名
     * 派生时代的既成事实。
     */
    private static void requireFileNameSafe(String id) {
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?'
                    || ch == '"' || ch == '<' || ch == '>' || ch == '|'
                    || Character.isISOControl(ch)) {
                throw new IllegalArgumentException("地图 id 含文件名不安全字符: \""
                        + id + "\"(禁止: 路径分隔符/冒号/星号/问号/双引号/尖括号/竖线/"
                        + "控制字符,且不得为 \".\" 或 \"..\")");
            }
        }
        if (id.equals(".") || id.equals("..")) {
            throw new IllegalArgumentException("地图 id 不得为 \".\" 或 \"..\": \""
                    + id + "\"(目录保留名,参与副本目录命名会构成目录穿越)");
        }
    }
}
