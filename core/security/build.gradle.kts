plugins {
    alias(libs.plugins.maigo.android.library)
    alias(libs.plugins.maigo.android.hilt)
}

android {
    namespace = "party.maigo.music.core.security"
}

dependencies {
    api(projects.core.common)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(projects.core.testing)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)

    androidTestImplementation(libs.kotlinx.coroutines.core)
}
