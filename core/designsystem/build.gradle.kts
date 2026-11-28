plugins {
    alias(libs.plugins.maigo.android.library)
    alias(libs.plugins.maigo.android.compose)
}

android {
    namespace = "party.maigo.music.core.designsystem"
}

dependencies {
    api(projects.core.model)
    api(libs.kotlinx.collections.immutable)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)
}
