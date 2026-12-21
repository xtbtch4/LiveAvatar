import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.liveavatar"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.liveavatar"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures { viewBinding = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val camerax = "1.4.1"
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.mediapipe:tasks-vision:0.10.21")
}

val faceLandmarkerFile = file("$projectDir/src/main/assets/face_landmarker.task")
tasks.register("downloadFaceLandmarkerModel") {
    outputs.file(faceLandmarkerFile)
    doLast {
        if (!faceLandmarkerFile.exists() || faceLandmarkerFile.length() < 1_000_000L) {
            faceLandmarkerFile.parentFile.mkdirs()
            val tempFile = file("$projectDir/src/main/assets/face_landmarker.task.download")
            try {
                URL("https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task")
                    .openStream().use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    }
                check(tempFile.length() > 1_000_000L) {
                    "Downloaded MediaPipe model is incomplete"
                }
                check(tempFile.renameTo(faceLandmarkerFile)) {
                    "Could not move downloaded MediaPipe model into assets"
                }
            } finally {
                tempFile.delete()
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn("downloadFaceLandmarkerModel")
}
