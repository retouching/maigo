plugins {
    alias(libs.plugins.maigo.jvm.library)
}

dependencies {
    api(projects.core.model)
    api(libs.javax.inject)
    implementation(libs.kotlinx.coroutines.core)
}
