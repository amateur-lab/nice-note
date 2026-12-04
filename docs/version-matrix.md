# NiceNote 版本链锁定表

本文件是构建的硬约束。Claude Code 不得自行升级任何版本；遇到冲突先报告，由用户在 Windows 端验证后决定是否调整。

NiceNote 同时使用 Compose、Room、Hilt 和 KSP 四个注解处理器/编译插件组件。这四个组件的版本必须作为一条链一起锁定，任一错位都会导致构建失败，且报错往往指向生成文件而非真实原因。

## 1. 已验证的版本基线

| 组件 | 版本 | 约束来源 |
|---|---|---|
| **Kotlin (KGP)** | **2.2.20** | K2 编译器稳定基线；通过 buildscript classpath 锁定 AGP 内置 Kotlin 使用的版本 |
| **KSP** | **2.3.6** | KSP 采用独立版本号；2.3.6 与 Kotlin 2.2.20、AGP 9.5.1 组合已在 Windows 端完整验证。不得自行升级 |
| **AGP** | **9.5.1** | 使用 AGP 9 内置 Kotlin（默认启用）；支持 compileSdk 37 |
| **Compose 编译器插件** | **2.2.20** | `org.jetbrains.kotlin.plugin.compose`，版本必须等于 Kotlin 版本 |
| **Compose BOM** | **2026.05.01**（Compose 1.11.2） | 与 Kotlin 2.2.20 配套的稳定 BOM |
| **Gradle** | **9.6.0** | 与 AGP 9.5.1 配套，wrapper 固定为 gradle-9.6.0-bin.zip |
| **JDK** | **17** | AGP/Compose 工具链要求，构建必须强制使用 JDK 17 |
| **Room** | **2.7.1** | 支持 KSP2；要求 Kotlin 2.0+ |
| **Hilt** | **2.59.2** | 2.59 起明确要求 AGP 9；v1 直接锁 2.59.2 |

**AGP 9 内置 Kotlin（Windows 端实测结论）**：当前使用 AGP 9 内置 Kotlin（默认启用），因此：

- `gradle.properties` 不设置 `android.builtInKotlin=false`；
- 不应用 `org.jetbrains.kotlin.android` 插件；
- Kotlin 版本通过 `buildscript` classpath 上的 `kotlin-gradle-plugin` 锁定为 2.2.20；
- Compose 依赖 `org.jetbrains.kotlin.plugin.compose` 插件（2.2.20）编译。

此前“关闭内置 Kotlin（`builtInKotlin=false`）+ 应用 `kotlin("android")`”的兼容方案已废弃，不得再启用。

**KSP 版本号说明**：KSP 2.3.6 采用独立版本号，不再要求与 Kotlin 版本号前缀一致。该组合已在 Windows 端通过编译与 `testDebugUnitTest`；升级 KSP、Kotlin 或 Compose 编译器插件必须整体重新验证。

## 2. `libs.versions.toml` 建议

```toml
[versions]
kotlin = "2.2.20"
ksp = "2.3.6"
agp = "9.5.1"
composeBom = "2026.05.01"
room = "2.7.1"
hilt = "2.59.2"
gradle = "9.6.0"
jdk = "17"

[libraries]
kotlin-gradle-plugin = { group = "org.jetbrains.kotlin", name = "kotlin-gradle-plugin", version.ref = "kotlin" }
room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
hilt-android = { group = "com.google.dagger", name = "hilt-android", version.ref = "hilt" }
hilt-compiler = { group = "com.google.dagger", name = "hilt-compiler", version.ref = "hilt" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
compose-compiler = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
# 注意：不应用 kotlin-android 插件，使用 AGP 9 内置 Kotlin
```

## 3. 构建配置要点

```kotlin
// gradle.properties
// 无需设置 android.builtInKotlin=false：使用 AGP 9 内置 Kotlin（默认启用）

// build.gradle.kts (app)
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // 锁定内置 Kotlin 使用的 KGP 版本为 2.2.20
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    // Compose 编译必须应用该插件，版本 = Kotlin 2.2.20
    alias(libs.plugins.compose.compiler)
}

android {
    compileSdk = 37
    defaultConfig {
        minSdk = 34
        targetSdk = 37
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
```

## 4. 验证顺序

1. 先用上述版本链跑通一个空的 Compose + Room + Hilt 工程 `assembleDebug`，确认编译通过、KSP 生成代码、Hilt 聚合无报错，再开始写业务代码。
2. 首次构建失败时，优先排查：
    - 是否误启用了已废弃的 `builtInKotlin=false` / `kotlin("android")` 方案；
    - `org.jetbrains.kotlin.plugin.compose` 是否应用且版本等于 Kotlin 2.2.20；
    - KSP 2.3.6 与 AGP 9.5.1 内置 Kotlin 是否配套；
    - AGP 与 Compose BOM 是否满足最低版本；
    - Hilt 是否 ≥ 2.59（AGP 9 的最低要求）；
    - Gradle wrapper 是否与 AGP 9.5 配套（当前 9.6.0）。
3. 不要逐个依赖追最新版本；版本链变更必须由用户在 Windows 端验证后决定。
