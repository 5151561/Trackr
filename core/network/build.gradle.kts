// 网络层：KMP（Android + iosArm64 + iosSimulatorArm64）。
// Ktor 客户端（Android 用 OkHttp 引擎、iOS 用 Darwin 引擎）、高德 Web API、Trackr 数据源协议客户端（CustomTransitProvider，
// 不内置任何第三方数据源），以及请求合并缓存 SingleFlightCache 和 LRU。重构计划 §2.2、§2.10。
plugins {
    alias(libs.plugins.trackr.kmp.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:domain"))
            api(libs.ktor.client.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.atomicfu)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(kotlin("test-junit"))
            // 兼容层和真正的 org.json 逐个字段对比（JsonCompatParityTest）
            implementation(libs.org.json)
        }
    }
}

// ---- 规则检查：./gradlew :core:network:ruleCheck -Prule=<规则.json> [-Pfixtures=<录制响应.json>] ----
// 用录好的响应把规则完整跑一遍（androidHostTest 里的 RuleCheckRunner），打印每个请求和映射结果，不连真服务器。
// 可选参数：-Ptoken -Pcity（cityId / adcode / 城市名）-Pkeyword -PallLines -PlineId -PtargetOrder -Ptimetable
//          -PstopId -PstopName -PphysicalStId -PnamesakeStId -PstationLat -PstationLng、-PnearbyLat -PnearbyLng。用法见 docs/rule-schema-v1.md「规则检查」。
val ruleCheckProps = listOf(
    "token", "city", "keyword", "allLines", "lineId", "targetOrder", "timetable",
    "stopId", "stopName", "physicalStId", "namesakeStId", "stationLat", "stationLng",
    "nearbyLat", "nearbyLng"
)
val ruleCheckRequested = providers.gradleProperty("rule").isPresent
val ruleCheckReport = layout.buildDirectory.file("reports/ruleCheck/report.txt")
// 相对路径按执行 gradlew 时所在的目录解析
val invocationDir = gradle.startParameter.currentDir
fun resolveFromInvocation(path: String): String =
    File(path).let { if (it.isAbsolute) it else File(invocationDir, path) }.absolutePath

if (ruleCheckRequested) {
    tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
        filter {
            includeTestsMatching("com.trackr.core.network.provider.rule.RuleCheckRunner")
            isFailOnNoMatchingTests = true
        }
        systemProperty("ruleCheck.rule", resolveFromInvocation(providers.gradleProperty("rule").get()))
        providers.gradleProperty("fixtures").orNull?.let { systemProperty("ruleCheck.fixtures", resolveFromInvocation(it)) }
        ruleCheckProps.forEach { name ->
            providers.gradleProperty(name).orNull?.let { systemProperty("ruleCheck.$name", it) }
        }
        systemProperty("ruleCheck.out", ruleCheckReport.get().asFile.absolutePath)
        outputs.upToDateWhen { false }
    }
}

tasks.register("ruleCheck") {
    group = "verification"
    description = "用录好的响应检查一份本地 JSON 规则，打印每个请求和映射结果（-Prule=... -Pfixtures=...）"
    if (ruleCheckRequested) dependsOn("testAndroidHostTest")
    val report = ruleCheckReport
    val requested = ruleCheckRequested
    doLast {
        if (!requested) {
            throw GradleException("用法：./gradlew :core:network:ruleCheck -Prule=<规则.json> [-Pfixtures=<录制响应.json>] [-Pkeyword=...] [-PlineId=...]")
        }
        val file = report.get().asFile
        println(file.readText())
        println("（报告也写在 ${file.absolutePath}）")
    }
}
