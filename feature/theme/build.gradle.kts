// :feature:theme：主题设置、组件样式、自定义配色库、Token 编辑器与主题 JSON 导入导出。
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
            // 主题 JSON URL 导入复用安全的 RuleUrlFetcher
            implementation(project(":core:network"))
        }
    }
}

compose.resources {
    packageOfResClass = "com.trackr.feature.theme.resources"
}
