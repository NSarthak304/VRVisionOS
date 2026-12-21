import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.nexus.visionos"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.nexus.visionos"
        minSdk = 29
        targetSdk = 36
        ndk {
            abiFilters += "arm64-v8a"
            // Only for emulator tests whose image cannot run ARM code; releases never set it.
            if (project.hasProperty("emulatorAbi")) abiFilters += "x86_64"
        }
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        // Updates are looked for in the repository that built the app, so a copy offers its own releases.
        buildConfigField("String", "UPDATE_REPO", "\"${System.getenv("GITHUB_REPOSITORY") ?: "NSarthak304/VRVisionOS"}\"")
    }
    // A fixed key from the build environment lets updates install over the old app and keep its data.
    // Without secrets the workflow uses the shared key in ci/keys, which is public on purpose.
    val keystore = System.getenv("NEXUS_KEYSTORE_FILE")
    if (!keystore.isNullOrBlank()) {
        signingConfigs {
            create("nexus") {
                storeFile = file(keystore)
                storePassword = System.getenv("NEXUS_KEYSTORE_PASSWORD")
                keyAlias = "nexus"
                keyPassword = System.getenv("NEXUS_KEYSTORE_PASSWORD")
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("nexus") } }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "task" }
    buildFeatures { aidl = true; buildConfig = true }
    packaging { resources { excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF" } }
}
dependencies {
    implementation(project(":audio-engine"))
    implementation(project(":ai-assistant"))
    implementation(project(":xr-engine"))
    // Optional Android app windows: pairing with this phone's own Wireless debugging.
    // Licences are listed in docs/THIRD_PARTY.md.
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation("com.google.mediapipe:tasks-vision:0.10.26")
    implementation("com.google.ar:core:1.57.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
}

// Google's Hand Landmarker model (Apache 2.0) is fetched at build time instead of being committed.
val handModel = layout.projectDirectory.file("src/main/assets/hand_landmarker.task").asFile
val fetchHandModel = tasks.register("fetchHandModel") {
    outputs.file(handModel)
    onlyIf { !handModel.exists() }
    doLast {
        handModel.parentFile.mkdirs()
        val partial = File(handModel.path + ".part")
        uri("https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task")
            .toURL().openStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
        check(partial.length() > 1_000_000) { "Hand model download is incomplete" }
        check(partial.renameTo(handModel))
        println("hand_landmarker.task sha256: " + MessageDigest.getInstance("SHA-256")
            .digest(handModel.readBytes()).joinToString("") { "%02x".format(it) })
    }
}
tasks.named("preBuild") { dependsOn(fetchHandModel) }
tasks.matching { it.name.contains("lint", ignoreCase = true) }.configureEach { dependsOn(fetchHandModel) }
