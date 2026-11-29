plugins {
    alias(libs.plugins.maigo.android.library)
    alias(libs.plugins.maigo.android.compose)
    alias(libs.plugins.maigo.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "party.maigo.music.feature.library"
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.androidx.paging.compose)
    testImplementation(projects.core.testing)
    testImplementation(libs.androidx.paging.testing)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)
}
