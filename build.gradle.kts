plugins {
    alias(libs.plugins.android.application) apply false
    // :baselineprofile（com.android.test + androidx.baselineprofile）
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
    alias(libs.plugins.kotlin.plugin.compose) apply false
    alias(libs.plugins.kotlin.plugin.serialization) apply false
    // 约定插件 trackr.kmp.* 要用；这里只放进构建类路径
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    // :core:database 使用 Room KMP（KSP 生成代码）
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.androidx.room) apply false
}


val checkThemeBoundary = tasks.register("checkThemeBoundary") {
    group = "verification"
    dependsOn(gradle.includedBuild("build-logic").task(":convention:checkThemeBoundary"))
}

val checkThemeContracts = tasks.register<Exec>("checkThemeContracts") {
    group = "verification"
    dependsOn(checkThemeBoundary)
    commandLine("python3", "tests/theme-contracts/check.py")
}
val checkSuspendRunCatching = tasks.register<Exec>("checkSuspendRunCatching") {
    group = "verification"
    commandLine("python3", "tests/code-checks/check_suspend_runcatching.py")
}
val recordScreenshots = providers.gradleProperty("recordScreenshots").map { it.toBoolean() }.orElse(false)
subprojects {
    tasks.withType<Test>().configureEach {
        if (recordScreenshots.get()) {
            systemProperty("trackr.recordScreenshots", "true")
        } else {
            filter.excludeTestsMatching("com.trackr.ui.ScreenshotGeneratorTest")
        }
    }

    tasks.matching { it.name == "testAndroidHostTest" }.configureEach {
        dependsOn(checkThemeContracts, checkSuspendRunCatching)
    }
}
