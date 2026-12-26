plugins {
    id("nuke.android.library")
}

android {
    namespace = "io.github.nuke.oss.host"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":core:runtime"))
    implementation(project(":i18n"))
    // android.jar's org.json is an empty stub in unit tests; the device provides the real one.
    testImplementation(libs.json)
}
