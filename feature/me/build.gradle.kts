// :feature:me：我的、定时提醒列表与编辑、高德 Key、数据来源与规则导入、主题设置/自定义配色/导入导出、备份与恢复、关于；
// 页面全部在 commonMain，androidMain/iosMain 放后台定位权限申请与 JSON 文件选择/导出。
// 共用依赖由约定插件 trackr.kmp.feature 提供。
plugins {
    alias(libs.plugins.trackr.kmp.feature)
}

kotlin {
    android {
        // Compose 资源（页面文案）在 Android 上走 Android 资源 / assets 打进 APK。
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
    packageOfResClass = "com.trackr.feature.me.resources"
}
