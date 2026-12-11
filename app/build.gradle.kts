plugins {
        alias(libs.plugins.android.application)
        alias(libs.plugins.kotlin.compose)
        alias(libs.plugins.kotlin.serialization)
}

val debugStoreFile = providers.gradleProperty("DEBUG_STORE_FILE")
    .orElse(providers.systemProperty("user.home").map { "$it/.android/debug.keystore" })
val debugStorePassword = providers.gradleProperty("DEBUG_STORE_CODE").orElse("android")
val debugKeyAlias = providers.gradleProperty("DEBUG_KEY_ALIAS").orElse("androiddebugkey")
val debugKeyPassword = providers.gradleProperty("DEBUG_KEY_CODE").orElse("android")
val hasCustomDebugStore = debugStoreFile.map { file(it).exists() }

android {
        namespace = "com.mjyuttype.ime"
        compileSdk = 37
        defaultConfig {
                applicationId = "com.mjyuttype.ime"
                minSdk = 33
                targetSdk = 37
                // 版本碼必須高於設備上已裝的任何版本，否則無法覆蓋安裝（1.0.0 用過 75）。
                // 同時 DatabasePreparer 用它作資料庫檔名：版本碼一變，首次啟動會重新解壓
                // 一份內置詞庫（約 100MB），所以裝完第一次彈鍵盤會等幾秒，之後恢復正常。
                versionCode = 103
                versionName = "1.0.4"
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                vectorDrawables.useSupportLibrary = true
        }
        signingConfigs {
                if (hasCustomDebugStore.get()) {
                        create("CustomDebug") {
                                storeFile = file(debugStoreFile.get())
                                storePassword = debugStorePassword.get()
                                keyAlias = debugKeyAlias.get()
                                keyPassword = debugKeyPassword.get()
                        }
                }
        }
        buildTypes {
                debug {
                        isMinifyEnabled = false
                        if (hasCustomDebugStore.get()) {
                                signingConfig = signingConfigs.getByName("CustomDebug")
                        }
                }
                release {
                        isMinifyEnabled = true
                        isShrinkResources = true
                        proguardFiles(
                                getDefaultProguardFile("proguard-android-optimize.txt"),
                                "proguard-rules.pro"
                        )
                        // 與測試包用同一把金鑰簽名：已安裝測試包的裝置可直接覆蓋安裝，
                        // 不必卸載（卸載會連詞庫與設定一起清掉）。正式發布時換成正式金鑰。
                        signingConfig = if (hasCustomDebugStore.get()) {
                                signingConfigs.getByName("CustomDebug")
                        } else {
                                signingConfigs.getByName("debug")
                        }
                }
        }
        buildFeatures {
                compose = true
                buildConfig = true
        }
        compileOptions {
                sourceCompatibility = JavaVersion.VERSION_21
                targetCompatibility = JavaVersion.VERSION_21
        }
        androidResources {
                @Suppress("UnstableApiUsage")
                generateLocaleConfig = true
        }
}

java {
        toolchain {
                languageVersion.set(JavaLanguageVersion.of(21))
        }
}
kotlin {
        jvmToolchain(21)
}

dependencies {
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.activity.ktx)
        implementation(libs.androidx.compose.material)
        implementation(libs.androidx.compose.material.icons.extended)
        implementation(libs.androidx.compose.material3)
        implementation(libs.androidx.compose.ui)
        implementation(libs.androidx.compose.ui.tooling.preview)
        implementation(libs.androidx.concurrent.futures)
        implementation(libs.androidx.core.ktx)
        implementation(libs.androidx.lifecycle.runtime.ktx)
        implementation(libs.androidx.lifecycle.service)
        implementation(libs.androidx.navigation.compose)
        implementation(libs.google.material)
        implementation(libs.errorprone.annotations)
        implementation(libs.splitties.systemservices)
        implementation(libs.splitties.views)
        implementation(libs.kotlinx.serialization.json)
        testImplementation(libs.junit.jupiter.api)
        androidTestImplementation(libs.androidx.test.ext.junit)
        androidTestImplementation(libs.androidx.test.espresso.core)
        androidTestImplementation(libs.androidx.compose.ui.test.junit4)
        debugImplementation(libs.androidx.compose.ui.tooling)
        debugImplementation(libs.androidx.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
        enabled = false
}
