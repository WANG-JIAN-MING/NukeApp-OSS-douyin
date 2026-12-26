plugins {
    id("nuke.android.library")
}

android {
    namespace = "io.github.nuke.oss.protocol.transport"
}

dependencies {
    api(project(":protocol:codec"))
    implementation(project(":core:runtime"))
    implementation(project(":core:host"))
    implementation(project(":query"))
}
