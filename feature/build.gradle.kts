plugins {
    id("nuke.android.library")
    id("nuke.ksp")
}

android {
    namespace = "io.github.nuke.oss.feature"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":feature:api"))
    implementation(libs.silk)
    // android.jar's org.json is an empty stub in unit tests.
    testImplementation(libs.json)
}
