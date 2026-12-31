import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.aerocourt.badminton"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aerocourt.badminton"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "3.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    }

    androidResources {
        noCompress += listOf("task", "tflite")
    }
}

// Automatically download Google MediaPipe Pose Landmarker model into assets/ before build
val downloadPoseModel by tasks.registering {
    val assetDir = file("src/main/assets")
    val modelFile = file("src/main/assets/pose_landmarker_full.task")
    val modelUrl = "https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/1/pose_landmarker_full.task"

    outputs.file(modelFile)
    doLast {
        if (!modelFile.exists() || modelFile.length() < 1_000_000L) {
            assetDir.mkdirs()
            println("Downloading MediaPipe Pose Landmarker model from $modelUrl ...")
            URI(modelUrl).toURL().openStream().use { input ->
                modelFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            println("Saved ${modelFile.absolutePath} (${modelFile.length()} bytes)")
        }
    }
}

tasks.named("preBuild") {
    dependsOn(downloadPoseModel)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    // CameraX (High-FPS Camera2 pipeline)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Google MediaPipe Tasks Vision (33-Landmark 2D + 3D Pose Landmarker)
    implementation(libs.mediapipe.tasks.vision)
}
