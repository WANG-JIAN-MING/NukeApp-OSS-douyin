import conventions.catalogVersion
import conventions.registerBoundaryCheck

plugins {
    `java-library`
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(catalogVersion("jvm").toInt()))
    }
}

registerBoundaryCheck()
