import checks.GenerateHostPrefixesTask

plugins {
    id("nuke.android.library")
}

android {
    namespace = "io.github.nuke.oss.host"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

androidComponents {
    onVariants { variant ->
        val generate = tasks.register<GenerateHostPrefixesTask>("generate${variant.name.replaceFirstChar { it.uppercase() }}HostPrefixes") {
            prefixesFile.set(layout.projectDirectory.file("host-prefixes.txt"))
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(generate, GenerateHostPrefixesTask::kotlinDir)
    }
}

dependencies {
    api(project(":core:runtime"))
    implementation(project(":i18n"))
    compileOnly(project(":stub:douyin"))
    testImplementation(project(":stub:douyin"))
    // android.jar's org.json is an empty stub in unit tests; the device provides the real one.
    testImplementation(libs.json)
}
