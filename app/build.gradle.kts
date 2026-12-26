plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.ecometronome"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = "28.0.13004108"

    defaultConfig {
        applicationId = "dev.ecometronome"
        minSdk = 37
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // 実機(Galaxy S25)はarm64、x86_64はエミュレータ用。
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    installation {
        // 仕事用プロファイルには入れない。
        installOptions += listOf("--user", "0")
    }

    buildFeatures {
        compose = true
    }

    buildTypes {
        debug {
            // テストの実行で、普段使っているリリース版と保存データを消さないように分ける。
            applicationIdSuffix = ".debug"
        }
        release {
            // 配布先は自分の端末だけなので、デバッグ鍵で署名してそのままインストールできるようにする。
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
