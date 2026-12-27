import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

group = "com.emptysol.kiradrop"
version = System.getenv("KIRADROP_VERSION") ?: "2.0.0"

kotlin {
    jvmToolchain(21)

    // 1. Native Desktop target (Windows, macOS, Linux)
    jvm("desktop") {
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
        }
    }

    // 2. Native iOS targets (ARM64 device & Apple Silicon/Intel simulators)
    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    // 3. WebAssembly target (shared Compose UI compiled to Wasm)
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        moduleName = "composeApp"
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        val desktopMain by getting
        val desktopTest by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.cio)
            implementation(libs.jmdns)
            implementation(libs.zxing.core)
        }

        desktopTest.dependencies {
            implementation(kotlin("test"))
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.emptysol.kiradrop.desktop.MainKt"
        nativeDistributions {
            targetFormats(
                TargetFormat.Dmg,
                TargetFormat.Pkg,
                TargetFormat.Exe,
                TargetFormat.Msi,
                TargetFormat.Deb,
                TargetFormat.Rpm,
            )
            packageName = "kiraDrop"
            packageVersion = version.toString()
            vendor = "kiraDrop (Shubhjn4357)"
            description = "Fast offline local Wi-Fi file sharing and mesh chat"
        }
    }
}

tasks.named<Copy>("desktopProcessResources") {
    from("../web-pwa") {
        include("qr.js", "icon.svg")
    }
    from("../packaging") {
        include("kiradrop.png")
    }
}

tasks.register<Jar>("desktopFatJar") {
    group = "distribution"
    archiveBaseName.set("kiradrop-desktop")
    archiveVersion.set(project.version.toString())
    archiveClassifier.set("all")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "com.emptysol.kiradrop.desktop.MainKt"
    }
    val desktopTarget = kotlin.targets.getByName("desktop") as org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget
    val mainCompilation = desktopTarget.compilations.getByName("main")
    from(mainCompilation.output.allOutputs)
    val runtimeCp = configurations.getByName("desktopRuntimeClasspath")
    dependsOn(runtimeCp)
    from({
        runtimeCp.filter { it.name.endsWith(".jar") }.map { zipTree(it) }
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
