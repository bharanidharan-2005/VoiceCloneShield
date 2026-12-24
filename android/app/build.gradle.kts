import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

fun resolveSigningSetting(envKey: String, propKey: String): String {
    val fromEnv = System.getenv(envKey)?.trim().orEmpty()
    if (fromEnv.isNotEmpty()) return fromEnv
    return keystoreProps.getProperty(propKey)?.trim().orEmpty()
}

val releaseKeystorePath = resolveSigningSetting("VOXAEGIS_KEYSTORE_PATH", "storeFile")
val releaseKeystorePassword = resolveSigningSetting("VOXAEGIS_KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = resolveSigningSetting("VOXAEGIS_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = resolveSigningSetting("VOXAEGIS_KEY_PASSWORD", "keyPassword")

val releaseKeystoreFile = releaseKeystorePath.takeIf { it.isNotEmpty() }?.let { path ->
    val candidate = file(path)
    if (candidate.exists()) candidate else rootProject.file(path)
}
val missingReleaseSigningFields = buildList {
    if (releaseKeystorePath.isEmpty()) add("VOXAEGIS_KEYSTORE_PATH / storeFile")
    else if (releaseKeystoreFile == null || !releaseKeystoreFile.isFile) {
        add("Valid keystore file at '$releaseKeystorePath' (file not found)")
    }
    if (releaseKeystorePassword.isEmpty()) add("VOXAEGIS_KEYSTORE_PASSWORD / storePassword")
    if (releaseKeyAlias.isEmpty()) add("VOXAEGIS_KEY_ALIAS / keyAlias")
    if (releaseKeyPassword.isEmpty()) add("VOXAEGIS_KEY_PASSWORD / keyPassword")
}
val hasCompleteReleaseSigning = missingReleaseSigningFields.isEmpty()

android {
    namespace = "com.voxaegis.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.voxaegis.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCompleteReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasCompleteReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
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
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    androidResources {
        noCompress += "onnx"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

gradle.taskGraph.whenReady {
    val requiresReleaseSigning = allTasks.any { task ->
        task.path == ":app:packageRelease" ||
            task.path == ":app:assembleRelease" ||
            task.path == ":app:bundleRelease" ||
            task.path == ":app:signReleaseBundle"
    }
    if (requiresReleaseSigning && !hasCompleteReleaseSigning) {
        throw GradleException(
            "Release signing credentials are missing or invalid: " +
                missingReleaseSigningFields.joinToString(", ") +
                ". Supply VOXAEGIS_KEYSTORE_PATH, VOXAEGIS_KEYSTORE_PASSWORD, " +
                "VOXAEGIS_KEY_ALIAS, and VOXAEGIS_KEY_PASSWORD as environment variables " +
                "or in ignored android/keystore.properties (see android/keystore.properties.example)."
        )
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)
    testImplementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.onnxruntime.android)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp.core)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
