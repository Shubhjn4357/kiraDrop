plugins {
    kotlin("jvm") version "2.1.20"
    application
}

group = "com.emptysol.kiradrop"
version = System.getenv("KIRADROP_VERSION") ?: "2.0.0"

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.emptysol.kiradrop.desktop.MainKt")
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    from("web-pwa") {
        include("qr.js", "icon.svg")
    }
    from("packaging") {
        include("kiradrop.png")
    }
}

tasks.register<Jar>("fatJar") {
    archiveBaseName.set("kiradrop-desktop")
    archiveClassifier.set("all")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "com.emptysol.kiradrop.desktop.MainKt"
    }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith("jar") }
            .map { zipTree(it) }
    }) {
        exclude(
            "META-INF/*.SF",
            "META-INF/*.DSA",
            "META-INF/*.RSA",
            "META-INF/*.EC",
            "META-INF/MANIFEST.MF",
            "module-info.class",
            "META-INF/versions/*/module-info.class",
        )
    }
}
