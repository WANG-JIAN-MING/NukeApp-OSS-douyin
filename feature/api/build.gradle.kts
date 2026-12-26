plugins {
    id("nuke.android.library")
}

android {
    namespace = "io.github.nuke.oss.feature.api"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    api(project(":capability:api"))
    api(project(":core:runtime"))
    api(project(":core:host"))
    api(project(":query"))
    api(project(":i18n"))
}
