// Solo contratti: niente database, niente logica di gioco.
plugins {
    `java-library`
}

dependencies {
    compileOnly(libs.paper.api)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
