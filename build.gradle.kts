// 根构建脚本：仅声明插件版本，不在根项目应用。
// 版本链严格按 docs/version-matrix.md 锁定，禁止自行升级。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.compose.compiler) apply false
}
