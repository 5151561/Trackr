// :feature:reminders：定时提醒列表与编辑（「定时」一级页签）。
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
        }
    }
}

compose.resources {
    packageOfResClass = "com.trackr.feature.reminders.resources"
}
