plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.lighttodo.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lighttodo.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.3.6"
    }

    buildFeatures {
        // 生成 BuildConfig：AppLog 用 BuildConfig.DEBUG 做编译期日志门控，
        // release 里 R8 会把被门控的调用整段删掉。不打开的话 app 模块默认不生成 BuildConfig。
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // 详情页的拖拽排序用 ItemTouchHelper，必须配 RecyclerView
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    // 待办数据的存储层：Room（SQLite），替代 v1.3.2 及更早的 SharedPreferences + JSON。
    implementation("androidx.room:room-runtime:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // 2026-12：移除 glance-appwidget / compose runtime。运行时一直走 RemoteViews，
    // 全仓已无 androidx.glance / androidx.compose 的 import（task-17 回执第 11 条「依赖是否可清理」）。
    // 留着它们会拖慢构建、把 Compose 编译器塞进构建链，包体也更大。
}
