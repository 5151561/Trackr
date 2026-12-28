// :feature:datasource：数据来源列表、详情与本地 JSON 规则导入。
// 共用依赖由约定插件 trackr.kmp.feature 提供。
plugins {
    alias(libs.plugins.trackr.kmp.feature)
}

kotlin {
    android {
        androidResources.enable = true
    }

    sourceSets {
        commonMain.dependencies {
            // 设计系统的图标（com.trackr.core.designsystem.resources.Res）要用 vectorResource
            implementation(libs.compose.mp.components.resources)
            // 本地 JSON 规则静态校验与域名隐私审计（RuleValidator）
            implementation(project(":core:network"))
        }
    }
}

compose.resources {
    packageOfResClass = "com.trackr.feature.datasource.resources"
}
