plugins {
    id("nuke.android.library")
    id("nuke.ksp")
}

android {
    namespace = "io.github.nuke.oss.feature"
}

dependencies {
    implementation(project(":feature:api"))
    compileOnly(project(":stub:douyin"))
    testImplementation(project(":stub:douyin"))
}
