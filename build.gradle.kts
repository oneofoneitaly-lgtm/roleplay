// Configurazione comune a tutti i moduli (il plugin java-library è dichiarato in ciascuno).
subprojects {
    apply(plugin = "java-library")

    group = "it.adryh.scirocca"
    version = providers.gradleProperty("releaseVersion")
        .orElse(providers.gradleProperty("projectVersion"))
        .get()

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    }

    tasks.withType<JavaCompile>().configureEach {
        options.release.set(21)
        options.encoding = "UTF-8"
        options.compilerArgs.add("-Xlint:deprecation")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}
