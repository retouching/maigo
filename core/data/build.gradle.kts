plugins {
    alias(libs.plugins.maigo.android.library)
    alias(libs.plugins.maigo.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "party.maigo.music.core.data"
}

dependencies {
    api(projects.core.model)
    // LibraryRepository returns PagingData.
    api(libs.androidx.paging.common)
    implementation(projects.core.common)
    implementation(projects.core.database)
    implementation(projects.core.network)
    implementation(projects.core.media)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    compileOnly(libs.androidx.compose.runtime.annotation)

    testImplementation(projects.core.testing)
    testImplementation(libs.okhttp)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.androidx.room.ktx)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.paging.testing)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)

    androidTestImplementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.room.ktx)
    androidTestImplementation(libs.sqlcipher.android)
    androidTestImplementation(libs.kotlinx.coroutines.core)
}
