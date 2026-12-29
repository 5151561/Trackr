plugins {
    `kotlin-dsl`
}

group = "com.trackr.buildlogic"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

// compileOnly：插件本体由根工程 build.gradle.kts 的 `apply false` 放进构建类路径，
// 这里只拿来编译，避免同一个插件出现两个版本。
dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.compiler.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "trackr.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidTest") {
            id = "trackr.android.test"
            implementationClass = "AndroidTestConventionPlugin"
        }
        register("kmpLibrary") {
            id = "trackr.kmp.library"
            implementationClass = "KmpLibraryConventionPlugin"
        }
        register("kmpCompose") {
            id = "trackr.kmp.compose"
            implementationClass = "KmpComposeConventionPlugin"
        }
        register("kmpFeature") {
            id = "trackr.kmp.feature"
            implementationClass = "KmpFeatureConventionPlugin"
        }
    }
}

// 独立源集复用 Gradle 自带的 Kotlin PSI，编译器不会进入约定插件和应用的类路径。
val themeBoundary = sourceSets.create("themeBoundary")
val gradleLib = requireNotNull(gradle.gradleHomeDir).resolve("lib")
dependencies {
    add(themeBoundary.implementationConfigurationName, fileTree(gradleLib) {
        include("kotlin-compiler-embeddable-*.jar", "kotlin-stdlib-*.jar")
    })
    add(themeBoundary.runtimeOnlyConfigurationName, fileTree(gradleLib) {
        include("kotlin-reflect-*.jar", "kotlinx-coroutines-core-*.jar", "annotations-*.jar")
    })
}

tasks.register<JavaExec>("checkThemeBoundary") {
    group = "verification"
    classpath = themeBoundary.runtimeClasspath
    mainClass.set("ThemeBoundaryKt")
    workingDir(rootDir.parentFile)
}
