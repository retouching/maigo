plugins {
    alias(libs.plugins.maigo.android.library)
    alias(libs.plugins.maigo.android.hilt)
}

android {
    namespace = "party.maigo.music.core.database"

    // MigrationTestHelper reads the exported schemas as assets.
    sourceSets["test"].assets.directories.add("$projectDir/schemas")
    sourceSets["androidTest"].assets.directories.add("$projectDir/schemas")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(projects.core.model)
    implementation(projects.core.common)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    // LibraryDao returns PagingSource: its callers compile against paging-common.
    api(libs.androidx.paging.common)
    implementation(libs.sqlcipher.android)
    implementation(libs.kotlinx.coroutines.core)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.androidx.room.testing)
    testImplementation(projects.core.testing)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.paging.testing)
    // Robolectric needs the JUnit 4 runner; the vintage engine runs it on the JUnit Platform.
    testRuntimeOnly(libs.junit.vintage.engine)

    androidTestImplementation(libs.kotlinx.coroutines.core)
    androidTestImplementation(libs.androidx.room.testing)
}
