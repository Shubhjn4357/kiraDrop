plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
}

// Convenience wrapper tasks so `gradle test fatJar --no-daemon` keeps producing build/libs/kiradrop-desktop-all.jar
tasks.register("test") {
    group = "verification"
    dependsOn(":composeApp:desktopTest")
}

tasks.register<Copy>("fatJar") {
    group = "distribution"
    dependsOn(":composeApp:desktopFatJar")
    from(project(":composeApp").layout.buildDirectory.dir("libs"))
    include("kiradrop-desktop-*-all.jar")
    into(layout.buildDirectory.dir("libs"))
}
