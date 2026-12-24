import java.util.Base64
import java.util.Properties
import org.gradle.api.GradleException

plugins {
    id("com.android.application")
}

val releaseSigningFile = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}

fun releaseSecret(name: String): String? =
    providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
        ?: providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
        ?: releaseSigningFile.getProperty(name)?.takeIf { it.isNotBlank() }

val releaseStoreBase64 = releaseSecret("RELEASE_STORE_BASE64")
val releaseStorePath = releaseSecret("RELEASE_STORE_FILE")
val releaseStorePassword = releaseSecret("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSecret("RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSecret("RELEASE_KEY_PASSWORD")

val releaseStoreFile = when {
    releaseStoreBase64 != null -> {
        val file = layout.buildDirectory.file("signing/release.keystore").get().asFile
        file.parentFile.mkdirs()
        file.writeBytes(Base64.getMimeDecoder().decode(releaseStoreBase64))
        file
    }
    releaseStorePath != null -> rootProject.file(releaseStorePath)
    else -> null
}

val releaseSigningValues = listOf(
    "RELEASE_STORE_BASE64 or RELEASE_STORE_FILE" to (releaseStoreBase64 ?: releaseStorePath),
    "RELEASE_STORE_PASSWORD" to releaseStorePassword,
    "RELEASE_KEY_ALIAS" to releaseKeyAlias,
    "RELEASE_KEY_PASSWORD" to releaseKeyPassword
)
val missingReleaseSigning = releaseSigningValues.filter { it.second == null }.map { it.first }
if (missingReleaseSigning.isNotEmpty() && missingReleaseSigning.size < releaseSigningValues.size) {
    throw GradleException(
        "Release signing is incomplete. Missing: ${missingReleaseSigning.joinToString()}. " +
            "Set all release signing values, or none to get an unsigned release APK."
    )
}
val hasReleaseSigning = missingReleaseSigning.isEmpty()

android {
    namespace = "com.mechboard"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mechboard"
        minSdk = 26
        targetSdk = 37
        versionCode = 11
        versionName = "1.5.0"
        manifestPlaceholders["appLabel"] = "MechBoard"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // Same application id as earlier debug builds, so the APK installs as an update.
            manifestPlaceholders["appLabel"] = "MechBoard Debug"
        }
        create("debugStandalone") {
            // Standalone debug build: installs next to the main app as a second keyboard.
            initWith(getByName("debug"))
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "MechBoard Debug v1.5.0"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            manifestPlaceholders["appLabel"] = "MechBoard"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
