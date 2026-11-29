import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.maigo.android.application)
    alias(libs.plugins.maigo.android.compose)
    alias(libs.plugins.maigo.android.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.licensee)
}

val keystorePropertiesText =
    providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties")).asText.orNull
val keystoreProperties =
    Properties().apply {
        if (!keystorePropertiesText.isNullOrBlank()) {
            load(StringReader(keystorePropertiesText))
        }
    }

fun signingValue(envKey: String, propertyKey: String): String? =
    providers.environmentVariable(envKey).orNull?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propertyKey)?.takeIf { it.isNotBlank() }

val releaseKeystorePath = signingValue("MAIGO_KEYSTORE_PATH", "storeFile")
val releaseKeystorePassword = signingValue("MAIGO_KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingValue("MAIGO_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = signingValue("MAIGO_KEY_PASSWORD", "keyPassword")

android {
    namespace = "party.maigo.music"

    defaultConfig {
        applicationId = "party.maigo.music"
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "party.maigo.music.HiltTestRunner"
    }

    val releaseSigningConfig =
        if (
            releaseKeystorePath != null &&
            releaseKeystorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null
        ) {
            signingConfigs.create("release") {
                storeFile = rootProject.file(releaseKeystorePath)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = false
            }
        } else {
            null
        }

    androidResources {
        generateLocaleConfig = true
    }

    // The fake OpenSubsonic server is shared: the journeys on a device and its own JVM test compile the same files.
    sourceSets["test"].kotlin.directories.add("src/fakeServer/kotlin")
    sourceSets["androidTest"].kotlin.directories.add("src/fakeServer/kotlin")

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            if (releaseSigningConfig != null) {
                signingConfig = releaseSigningConfig
            }
        }
    }
}

// Open source licenses: the report of every runtime dependency is checked at build time and bundled as an asset
// (assets/app/cash/licensee/artifacts.json), read by the settings licenses screen. No runtime library.
licensee {
    allow("Apache-2.0")
    // Protocol Buffers, bundled by DataStore Preferences.
    allow("BSD-3-Clause")
    allowUrl("https://www.zetetic.net/sqlcipher/license/") {
        because("SQLCipher Community Edition, BSD-style; its notice is shown on the licenses screen")
    }
    bundleAndroidAsset.set(true)
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.security)
    implementation(projects.core.database)
    implementation(projects.core.network)
    implementation(projects.core.media)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)

    implementation(projects.feature.home)
    implementation(projects.feature.search)
    implementation(projects.feature.library)
    implementation(projects.feature.favorites)
    implementation(projects.feature.player)
    implementation(projects.feature.history)
    implementation(projects.feature.radio)
    implementation(projects.feature.server)
    implementation(projects.feature.settings)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)

    testImplementation(projects.core.testing)
    testImplementation(libs.konsist)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit4)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.robolectric)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)

    // Reuses FakeSecretStore: :core:testing brings JUnit Jupiter without a version, so its BOM comes along.
    androidTestImplementation(platform(libs.junit.bom))
    androidTestImplementation(projects.core.testing)
    androidTestImplementation(libs.hilt.android.testing)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.kotlinx.serialization.json)
    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.datastore.preferences)
    androidTestImplementation(libs.sqlcipher.android)
    kspAndroidTest(libs.hilt.compiler)
}

// Detekt only reads src/main and src/test by default: the shared fake server is analysed too.
detekt {
    source.from("src/fakeServer/kotlin")
}

// The JUnit Jupiter jars of :core:testing both ship META-INF/LICENSE-notice.md: drop it from the test APK only.
androidComponents {
    onVariants { variant ->
        variant.androidTest?.packaging?.resources?.excludes?.add("META-INF/LICENSE*.md")
    }
}

// Konsist (ArchitectureTest) reads every module's sources at run time: declare them as inputs so the test
// task is not up to date when another module changes.
tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.fileTree(rootDir) {
            include("**/src/main/**/*.kt", "feature/*/build.gradle.kts")
            exclude("**/build/**", "build-logic/**", ".orchestration/**")
        }
    ).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("konsistSources")
}
