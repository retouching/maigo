plugins {
    alias(libs.plugins.maigo.jvm.library)
}

dependencies {
    api(projects.core.model)
    api(projects.core.common)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)
    implementation(platform(libs.junit.bom))
    api(libs.junit.jupiter.api)
}
