// Modulo di esempio: usa solo l'API pubblica, mai le classi interne del Core.
plugins {
    `java-library`
}

dependencies {
    compileOnly(project(":scirocca-api"))
    compileOnly(libs.paper.api)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.processResources {
    val values = mapOf("version" to project.version.toString())
    inputs.properties(values)
    filesMatching("plugin.yml") {
        expand(values)
    }
}

tasks.jar {
    archiveBaseName.set("Scirocca-Economy")
}
