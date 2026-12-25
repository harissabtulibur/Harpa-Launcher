plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

// Versioning Rules:
// - Start at 1.0.0 (versionCode = 1)
// - Increment patch digit per revision: 1.0.0 -> 1.0.1 -> ... -> 1.0.5
// - Max patch digit is 5; after 1.0.5 move to 1.1.0 (1.1.5 -> 1.2.0, etc.)
android {
    namespace = "com.harissabtulibur.harpalauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.harissabtulibur.harpalauncher"
        minSdk = 28
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // Default BuildConfig flags (overridden per productFlavor below)
        buildConfigField("String", "FLAVOR_LABEL", "\"Utama\"")
        buildConfigField("int", "MIN_RAM_GB", "3")
        buildConfigField("int", "REC_RAM_GB", "4")
        buildConfigField("boolean", "IS_LITE", "false")
        buildConfigField("boolean", "IS_ANDROID_GO", "false")
        buildConfigField("boolean", "ALLOW_OVERLAY", "true")
        buildConfigField("int", "MAX_ICON_CACHE_KB", "10240")
        buildConfigField("int", "MAX_OFFICE_IMAGE_DIM", "1100")
    }

    flavorDimensions += "variant"

    productFlavors {
        create("full") {
            dimension = "variant"
            buildConfigField("String", "FLAVOR_LABEL", "\"Utama\"")
            buildConfigField("int", "MIN_RAM_GB", "3")
            buildConfigField("int", "REC_RAM_GB", "4")
            buildConfigField("boolean", "IS_LITE", "false")
            buildConfigField("boolean", "IS_ANDROID_GO", "false")
            buildConfigField("boolean", "ALLOW_OVERLAY", "true")
            buildConfigField("int", "MAX_ICON_CACHE_KB", "10240")
            buildConfigField("int", "MAX_OFFICE_IMAGE_DIM", "1100")
        }
        create("lite") {
            dimension = "variant"
            applicationIdSuffix = ".lite"
            buildConfigField("String", "FLAVOR_LABEL", "\"Lite\"")
            buildConfigField("int", "MIN_RAM_GB", "2")
            buildConfigField("int", "REC_RAM_GB", "3")
            buildConfigField("boolean", "IS_LITE", "true")
            buildConfigField("boolean", "IS_ANDROID_GO", "false")
            buildConfigField("boolean", "ALLOW_OVERLAY", "true")
            buildConfigField("int", "MAX_ICON_CACHE_KB", "4096")
            buildConfigField("int", "MAX_OFFICE_IMAGE_DIM", "800")
        }
        create("go") {
            dimension = "variant"
            applicationIdSuffix = ".go"
            buildConfigField("String", "FLAVOR_LABEL", "\"Android Go\"")
            buildConfigField("int", "MIN_RAM_GB", "2")
            buildConfigField("int", "REC_RAM_GB", "2")
            buildConfigField("boolean", "IS_LITE", "true")
            buildConfigField("boolean", "IS_ANDROID_GO", "true")
            buildConfigField("boolean", "ALLOW_OVERLAY", "false")
            buildConfigField("int", "MAX_ICON_CACHE_KB", "3072")
            buildConfigField("int", "MAX_OFFICE_IMAGE_DIM", "720")
        }
    }

    val releaseStoreFilePath = System.getenv("RELEASE_STORE_FILE")
    val releaseStoreFile = releaseStoreFilePath?.takeIf { it.isNotBlank() }?.let { file(it) }
    val hasReleaseKeystore = releaseStoreFile?.exists() == true

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "harpalauncher"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ""
        }
    }

    applicationVariants.all {
        if (buildType.name == "release") {
            val outName = when (flavorName) {
                "lite" -> "HarpaLauncherLite.apk"
                "go" -> "HarpaLauncherGo.apk"
                else -> "HarpaLauncher.apk"
            }
            outputs.all {
                val apkOutput = this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl
                apkOutput?.outputFileName = outName
            }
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
        viewBinding = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/NOTICE*"
        }
    }
}

dependencies {
    val coreKtxVersion = "1.13.1"
    val appCompatVersion = "1.7.0"
    val materialVersion = "1.12.0"
    val constraintLayoutVersion = "2.1.4"
    val recyclerViewVersion = "1.3.2"
    val viewPager2Version = "1.1.0"
    val lifecycleVersion = "2.8.4"
    val roomVersion = "2.6.1"
    val dataStoreVersion = "1.1.1"
    val coroutinesVersion = "1.8.1"
    val activityKtxVersion = "1.9.1"
    val fragmentKtxVersion = "1.8.2"

    implementation("androidx.core:core-ktx:$coreKtxVersion")
    implementation("androidx.appcompat:appcompat:$appCompatVersion")
    implementation("com.google.android.material:material:$materialVersion")
    implementation("androidx.constraintlayout:constraintlayout:$constraintLayoutVersion")
    implementation("androidx.recyclerview:recyclerview:$recyclerViewVersion")
    implementation("androidx.viewpager2:viewpager2:$viewPager2Version")
    implementation("androidx.activity:activity-ktx:$activityKtxVersion")
    implementation("androidx.fragment:fragment-ktx:$fragmentKtxVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:$lifecycleVersion")

    // Room Database (File Search Index)
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences (Settings)
    implementation("androidx.datastore:datastore-preferences:$dataStoreVersion")

    // WorkManager (Periodic background file indexing & daily 03:00 cache wipe)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Kotlin Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion")

    // Shizuku API (Privileged Read/Write for Android/data, Android/obb & protected paths)
    val shizukuVersion = "13.1.5"
    implementation("dev.rikka.shizuku:api:$shizukuVersion")
    implementation("dev.rikka.shizuku:provider:$shizukuVersion")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
