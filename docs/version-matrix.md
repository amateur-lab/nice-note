# NiceNote 版本链锁定表

本文件是构建的硬约束。Claude Code 不得自行升级任何版本；遇到冲突先报告，由用户在 Windows 端验证后决定是否调整。

NiceNote 同时使用 Compose、Room、Hilt 和 KSP 四个注解处理器/编译插件组件。这四个组件的版本必须作为一条链一起锁定，任一错位都会导致构建失败，且报错往往指向生成文件而非真实原因。

## 1. 已验证的版本基线

| 组件 | 版本 | 约束来源 |
|---|---|---|
| **Kotlin (KGP)** | **2.2.20** | K2 编译器默认稳定；2.2.x 是 2026 年多个 Android 项目验证过的基线 |
| **KSP** | **2.2.20-2.0.4** | KSP 版本锁定为 2.2.20-2.0.4，对应 Kotlin 2.2.20。不得自行升级 KSP 后缀；若构建失败，优先检查 Kotlin 与 KSP 前两段是否严格一致 |
| **AGP** | **9.2.0** | Compose 的 `compileSdk 37` 要求 AGP ≥ 9.2.0 |
| **Compose BOM** | **2026.05.01**（Compose 1.11.2） | 与 Kotlin 2.2.20 配套的稳定 BOM |
| **Gradle** | **9.4.1** | AGP 9.2.0 官方要求 Gradle 最低 9.4.1，9.3.0 不兼容 |
| **JDK** | **17** | AGP/Compose 工具链要求 |
| **Room** | **2.7.1** | 支持 KSP2；要求 Kotlin 2.0+ |
| **Hilt** | **2.59.2** | 2.59 起明确要求 AGP 9；2.58 在 AGP 9.2 下兼容性未经确认，v1 直接锁 2.59 |

**为什么不用 Kotlin 2.3+**：Kotlin 2.3 线中 KSP 版本号规则发生变化（后缀消失，KSP 版本 = Kotlin 版本）。如果团队更愿意跟进 Kotlin 2.3/2.4，需要同步确认 Hilt 的 metadata reader 已适配对应版本；在 v1 阶段，Kotlin 2.2.20 是风险最低的稳定选择。

**AGP 9 的关键变化（Windows 端实测结论）**：AGP 9 引入内置 Kotlin 支持并默认启用，但内置 Kotlin 与锁定的 KSP 2.2.20-2.0.4 不兼容（KSP 无法正确识别 Kotlin 版本，导致构建失败）。因此本项目采用以下已验证的强制配置：

- `gradle.properties` 设置 `android.builtInKotlin=false`，关闭 AGP 内置 Kotlin；
- `app/build.gradle.kts` 的 `plugins {}` 中应用 `kotlin("android")` 插件，版本由 `buildscript` classpath 上的 `kotlin-gradle-plugin` 2.2.20 提供，不使用 `plugins { alias(libs.plugins.kotlin.android) }` 声明；
- 构建强制使用 JDK 17。

以上配置已在 Windows 端完整编译验证（包含 Hilt、Room 的 KSP 代码生成），属于硬约束，后续切片不得移除或绕过。若将来升级 KSP/Kotlin，必须先在 Windows 端验证，再由用户决定是否调整。

## 2. `libs.versions.toml` 建议

```toml
[versions]
kotlin = "2.2.20"
ksp = "2.2.20-2.0.4"
agp = "9.2.0"
composeBom = "2026.05.01"
room = "2.7.1"
hilt = "2.59.2"
gradle = "9.4.1"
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
# 注意：kotlin("android") 由 buildscript classpath 上的 KGP 2.2.20 提供，不在此声明别名
```

## 3. 构建配置要点

```kotlin
// gradle.properties
android.builtInKotlin=false

// build.gradle.kts (app)
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // 显式锁定 Kotlin 版本；AGP 9 内置 Kotlin 默认 2.2.10 且与 KSP 不兼容，
        // 必须关闭内置 Kotlin 并应用下方 kotlin("android") 插件
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application)
    // Windows 端验证：builtInKotlin=false 时必须应用 Kotlin Android 插件，KSP 才能工作
    kotlin("android")
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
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
    - `android.builtInKotlin=false` 是否设置、`kotlin("android")` 插件是否应用（否则 KSP 会失败）；
    - KSP 与 Kotlin 是否锁步（前两段一致）；
    - AGP 与 Compose BOM 是否满足最低版本；
    - Hilt 是否 ≥ 2.59（AGP 9 的最低要求）；
    - Gradle wrapper 是否与 AGP 9.2 配套。
3. 不要逐个依赖追最新版本；版本链变更必须由用户在 Windows 端验证后决定。

