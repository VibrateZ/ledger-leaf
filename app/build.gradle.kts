import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use(::load)
}
val signingPath = providers.environmentVariable("LEDGERLEAF_SIGNING_PROPERTIES").orNull
    ?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("ledgerleaf.signing.properties")?.takeIf { it.isNotBlank() }
val signingFile = signingPath?.let(::file)
val releaseSigning = Properties()
if (signingFile != null && signingFile.isFile) signingFile.inputStream().use(releaseSigning::load)
val hasReleaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !releaseSigning.getProperty(it).isNullOrBlank() }

android {
    namespace = "com.ledgerleaf.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ledgerleaf.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.2.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        if (hasReleaseSigning && signingFile != null) {
            create("projectRelease") {
                val path = File(releaseSigning.getProperty("storeFile"))
                storeFile = if (path.isAbsolute) path else signingFile.parentFile.resolve(path)
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("projectRelease")
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst {
        check(hasReleaseSigning) {
            "Release signing is not configured. Set LEDGERLEAF_SIGNING_PROPERTIES or ledgerleaf.signing.properties in local.properties."
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
