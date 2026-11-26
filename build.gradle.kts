// ═══════════════════════════════════════════════════════════════
// 依赖坐标一次定版(设计案 12-代码骨架 §12;后续阶段不再动构建)
// 版本选型出处(2026-10-24 本会话经 plugins.gradle.org / maven-metadata 复核):
//   org.jetbrains.kotlin.jvm 2.4.21 = 2.4.x 最新正式版(portal latest 2.5.0-Beta2 为预发布,不追)
//   com.gradleup.shadow 9.6.1 = portal release(2026-07-22,施工计划时点最新)
//   xyz.jpenilla.run-paper 3.1.0 = 设计案 §12 钉定 3.0.2,但 3.0.2 与 Gradle 9.8 不兼容
//     (本会话实测 2026-10-24:task ':runServer' Missing annotation ——
//      RunServer.downloadPlugins.elements 缺输入/输出注解,Gradle 9 任务验证按错误处理,构建失败)
//     → 按施工指令回退保留 3.1.0,记偏差
// ═══════════════════════════════════════════════════════════════
import java.util.Properties

plugins {
    id("java-library")
    id("org.jetbrains.kotlin.jvm") version "2.4.21"
    id("xyz.jpenilla.run-paper") version "3.1.0"
    id("com.gradleup.shadow") version "9.6.1"
    id("maven-publish")           // 7.2:发布 java component 到 mavenLocal——第三方 examples 工程
                                  // compileOnly com.hydrokarbs:Hydrokarbs:3.0.0 的编译期来源(§13.4);
                                  // 运行期零新增依赖(§7.2「别的插件不改我们的 jar 就能加模式」)
}

group = "com.hydrokarbs"
version = "3.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // 服务端运行期自己提供 → 一律 compileOnly
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    testCompileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    // 1.3:测试假实现 implements PlatformPort(签名引用 org.bukkit.plugin.Plugin),
    //   JUnit discovery 反射展开测试嵌套类时需加载该类型——testCompileOnly 不进 test
    //   runtime,会 NoClassDefFoundError。补 testRuntimeOnly(同坐标;不降级 compileOnly、
    //   不影响产物依赖;测试仍零 Bukkit import、不碰 Bukkit 静态)。
    testRuntimeOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.3.0")  // 冻结分层/聚合纯度(1.4 用)
    // 1.2:测试运行期需要 Adventure 实现(MatchPhase#build 兜底调 Component.text);
    // 版本 = 4.26.1,对齐 gradle 缓存中 paper-api 1.21.11 POM 的 adventure-bom。
    // 纯 Java 库(无 Bukkit 依赖),不违反离线测试纪律;不把 paper-api 降为 testImplementation。
    testImplementation("net.kyori:adventure-api:4.26.1")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

// 7.2:mavenLocal 发布(java component = 普通 jar,非 shadowJar——第三方 compileOnly
// 只需编译期可见 API 面;shadow 产物不进发布,禁 shade 纪律 14.35 的供给侧配合)
publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
        }
    }
}

tasks {
    test {
        useJUnitPlatform()
    }

    // shadow 打包链路:mergeServiceFiles 保住 META-INF/services(§14.13)
    shadowJar {
        archiveClassifier.set("all")
        mergeServiceFiles()
    }

    build {
        dependsOn(shadowJar)
    }

    // run-paper 自动把 shadowJar 塞进测试服;这里不往本工程 run/ 的 plugins 另拷(Copy 会与 -add-plugin 那份同名冲突,
    // 实测 Paper 报 Ambiguous plugin name)。往外部服务端目录拷贝见文末 copyPluginJar。
    runServer {
        minecraftVersion("1.21.11")
        jvmArgs("-Xms2G", "-Xmx2G")
    }

    // plugin.yml 的 ${version} 插值展开
    processResources {
        val props = mapOf("version" to version)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }
}

// ── 构建后自动拷贝成品 jar（与 ShadowHunterRolesPlugin 同款）───────────────────────────────
// 本机专属项（服务端 plugins 目录等）放在 **gradle.local.properties**：它被 .gitignore 忽略 ⇒ 不入库、
// 不影响别人；**文件不存在时是 no-op**（不报错），任务照常可用。查找顺序 = 本地覆盖 → 入库默认值(gradle.properties)。
// 入库默认值刻意不配（见 gradle.properties 注释）：不要配成本工程 run/ 下的 plugins —— runServer 经 -add-plugin
// 直接加载 build/libs 下的 shadowJar，plugins 目录里再放一份会让 Paper 每次启动报 Ambiguous plugin name。
val localPropertiesFile = layout.projectDirectory.file("gradle.local.properties").asFile
val localProperties = Properties().apply {
    if (localPropertiesFile.isFile) {
        // 必须按 **UTF-8** 读：`Properties.load(InputStream)` 是 ISO-8859-1 ⇒ 值里含 CJK 路径会被解成乱码 ✗
        localPropertiesFile.reader(Charsets.UTF_8).use { load(it) }
    }
}

fun configValue(name: String): String? =
    localProperties.getProperty(name) ?: (project.findProperty(name) as String?)

// 目标目录来自 本地覆盖(gradle.local.properties) → 入库默认值(gradle.properties)。
// 两种"没有可用目标"的情形都给**可诊断提示**并跳过复制（绝不静默指向/创建不存在的目录 ✗）：
//  ① 完全没配置 pluginCopyPath；② 配了但那个目录不存在。
tasks.register<Copy>("copyPluginJar") {
    val localValue = localProperties.getProperty("pluginCopyPath")
    val dest = configValue("pluginCopyPath")?.let { project.file(it) }
    val source = when {
        localValue != null -> "gradle.local.properties（本地覆盖）"
        dest != null -> "gradle.properties / -P（入库默认值或命令行）"
        else -> "(无)"
    }
    val valid = dest != null && dest.isDirectory
    // 直接取 shadowJar 的产物（Hydrokarbs-<version>-all.jar：服务端实际加载的 fat-jar，不是同目录的普通 jar）
    // ⇒ 单独跑 `gradlew copyPluginJar` 也会先打出 shadowJar；产物恒存在 ⇒ 任务不会被判 NO-SOURCE ✓
    from(tasks.named("shadowJar"))
    // 无可用目标时**不写任何真实位置**：只写 build/ 下的占位输出，让诊断提示能被执行到 ✓
    into(if (valid) dest!! else layout.buildDirectory.dir("copyPluginJar-no-target"))
    // 没有可用目标时不受增量检查跳过 ⇒ 下面的诊断提示**每次构建都会打印**（有目标时照常增量）✓
    outputs.upToDateWhen { valid }
    doFirst {
        // 目标与来源在任何一次执行里都先打出来（成功/失败都能看到）✓
        logger.lifecycle("[copyPluginJar] 目标目录 = ${dest ?: "(未配置)"} ；来源 = $source")
    }
    doLast {
        if (dest == null) {
            logger.warn("[copyPluginJar] 未配置 pluginCopyPath ⇒ **本次未复制**（占位输出在 build/copyPluginJar-no-target）。" +
                    "请在 gradle.local.properties（不入库）里写 pluginCopyPath=<服务端 plugins 目录> 后重跑。")
        } else if (!valid) {
            logger.warn("[copyPluginJar] 目标目录不存在：$dest ⇒ **本次未复制**（占位输出在 build/copyPluginJar-no-target，" +
                    "没有自动创建该目录）。请把 pluginCopyPath 指向真实的服务端 plugins 目录后重跑。")
        } else {
            logger.lifecycle("[copyPluginJar] 已复制到 $dest ；来源 = $source")
        }
    }
}

tasks.named("build") {
    finalizedBy("copyPluginJar")
}
