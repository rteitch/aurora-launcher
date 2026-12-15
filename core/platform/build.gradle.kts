plugins {
    id("aurora.android.library")
    id("aurora.android.compose")
    id("aurora.android.hilt")
}

android {
    namespace = "app.aurora.launcher.core.platform"
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    api(libs.androidx.biometric)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
