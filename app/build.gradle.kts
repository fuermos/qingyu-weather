plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 全平台（Android + Windows/Ubuntu/macOS 桌面组件）共用根目录 VERSION，发版只改这一处。
val qingyuVersionParts = rootProject.file("VERSION").readText().trim().split(".")
val qingyuVersionName = qingyuVersionParts.joinToString(".")
val qingyuVersionCode = (qingyuVersionParts.getOrNull(0)?.toIntOrNull() ?: 0) * 10000 +
    (qingyuVersionParts.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
    (qingyuVersionParts.getOrNull(2)?.toIntOrNull() ?: 0)

android {
    namespace = "com.qingyu.weather"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.qingyu.weather"
        minSdk = 26
        targetSdk = 35
        versionCode = qingyuVersionCode
        versionName = qingyuVersionName
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 自用侧载包：与 debug 共用同一调试签名，保证后续 GitHub Release 可以覆盖升级。
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // GGUF 权重随包压缩意义不大且会增加首次解压/启动成本，保持原样存储。
        noCompress += listOf("gguf")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
    // 农历计算（MIT License，纯 Java 约 220 KB，不增加字体/资源体积）
    implementation("cn.6tail:lunar:1.7.9")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}