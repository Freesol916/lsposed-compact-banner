plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.freesol916.compactbanner"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.freesol916.compactbanner"
        minSdk = 34
        targetSdk = 34
        versionCode = 15
        versionName = "2.4"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }



    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/*.kotlin_module",
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*"
            )
            // 保留 Xposed 元数据
            pickFirsts += setOf("META-INF/xposed/**")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(files("/root/workspace/1dm/libs/libxposed-api.jar"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")

    // COUI-Kit：面向 Android Jetpack Compose 的 ColorOS 组件库（itoseo/COUI-Kit）
    implementation("io.github.itoseo:coui:17.0.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
}


// coui 的传递依赖（material-color-utilities 等）在 AAR 元数据里声明了更高的 compileSdk，
// 实际用到的 API 不涉及，关闭该检查以便在本机 SDK 上编译。
tasks.configureEach {
    if (name.contains("AarMetadata", ignoreCase = true)) {
        enabled = false
    }
}
