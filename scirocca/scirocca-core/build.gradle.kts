// Il jar del Core contiene anche le classi dell'API: i moduli esterni le trovano qui a runtime.
plugins {
    `java-library`
}

val bundled = configurations.create("bundled") {
    isTransitive = false
}

dependencies {
    implementation(project(":scirocca-api"))
    bundled(project(":scirocca-api"))

    compileOnly(libs.paper.api)
    compileOnly(libs.hikari)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.processResources {
    // HikariCP e il driver MariaDB vengono scaricati dal server tramite "libraries" in plugin.yml.
    val values = mapOf(
        "version" to project.version.toString(),
        "hikariVersion" to libs.versions.hikari.get(),
        "mariadbVersion" to libs.versions.mariadb.get(),
    )
    inputs.properties(values)
    filesMatching("plugin.yml") {
        expand(values)
    }
}

tasks.jar {
    archiveBaseName.set("Scirocca-Core")
    from(bundled.elements.map { files -> files.map { zipTree(it) } })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
