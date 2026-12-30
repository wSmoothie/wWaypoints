pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "FabricMC" }
        maven("https://maven.architectury.dev/") { name = "Architectury" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.minecraftforge.net/") { name = "MinecraftForge" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
        maven("https://maven.ornithemc.net/releases") { name = "OrnitheMC" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.9.7"
    id("dev.kikugie.loom-back-compat") version "0.4.2"
    id("dev.architectury.loom") version "1.17.495" apply false
    id("dev.architectury.loom-no-remap") version "1.17.495" apply false
    id("net.minecraftforge.gradle") version "7.0.40" apply false
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    // Ornithe's mappings plugin for the 1.8.9 node; it layers Feather onto Fabric Loom
    id("ploceus") version "1.17.4" apply false
    // Applied only to the OneConfig targets by gradle/oneclient-compose.gradle.kts.
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

stonecutter {
    create(rootProject) {
        // Narrowing the matrix is the single biggest build-time lever: every node applies a
        // loader plugin, so configuring all 97 costs tens of minutes. A comma, semicolon, or
        // space separated list is accepted, from either the CI environment variable or
        // "-Pwwaypoints.targets=", so a local build can name exactly the nodes it needs.
        val requestedTargets = (providers.gradleProperty("wwaypoints.targets").orNull
            ?: providers.environmentVariable("STONECUTTER_CI_TARGET").orNull)
            ?.split(',', ';', ' ')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        // The active and version-control nodes must exist for Stonecutter itself.
        fun include(project: String): Boolean =
            requestedTargets == null ||
                project in requestedTargets ||
                project == "1.20.6-fabric" ||
                project == "1.21.11-fabric"

        fun fabric(minecraft: String) {
            val project = "$minecraft-fabric"
            if (include(project)) {
                version(project, minecraft).buildscript("build.fabric.gradle.kts")
            }
        }

        fun quilt(minecraft: String) {
            val project = "$minecraft-quilt"
            if (include(project)) {
                version(project, minecraft).buildscript("build.fabric.gradle.kts")
            }
        }

        fun neoForge(minecraft: String) {
            val project = "$minecraft-neoforge"
            val buildscript = if (minecraft == "1.20.1") {
                "build.forge.gradle.kts"
            } else if (minecraft.startsWith("26.")) {
                "build.neoforge26.gradle.kts"
            } else {
                "build.neoforge.gradle.kts"
            }
            if (include(project)) {
                version(project, minecraft).buildscript(buildscript)
            }
        }

        fun forge(minecraft: String) {
            val project = "$minecraft-forge"
            val buildscript = if (minecraft == "1.21.11" || minecraft == "1.21.10" || minecraft == "1.21.5") {
                "build.forge2111.gradle.kts"
            } else if (minecraft.startsWith("26.")) {
                "build.forge26.gradle.kts"
            } else {
                "build.forge.gradle.kts"
            }
            if (include(project)) {
                version(project, minecraft).buildscript(buildscript)
            }
        }

        // Minecraft 1.8.9 on Ornithe (Fabric Loader + OSL, Feather mappings), for OneClient
        if (include("1.8.9-ornithe")) {
            version("1.8.9-ornithe", "1.8.9").buildscript("build.ornithe.gradle.kts")
        }

        fabric("1.20")
        fabric("1.20.1")
        fabric("1.20.2")
        fabric("1.20.3")
        fabric("1.20.4")
        fabric("1.20.5")
        fabric("1.20.6")
        fabric("1.21")
        fabric("1.21.1")
        fabric("1.21.2")
        fabric("1.21.3")
        fabric("1.21.4")
        fabric("1.21.5")
        fabric("1.21.6")
        fabric("1.21.7")
        fabric("1.21.8")
        fabric("1.21.9")
        fabric("1.21.10")
        fabric("1.21.11")
        fabric("26.1")
        fabric("26.1.1")
        fabric("26.1.2")
        fabric("26.2")
        fabric("26.3")
        fabric("26.4")
        fabric("26.4.1")

        quilt("1.20")
        quilt("1.20.1")
        quilt("1.20.2")
        quilt("1.20.3")
        quilt("1.20.4")
        quilt("1.20.5")
        quilt("1.20.6")
        quilt("1.21")
        quilt("1.21.1")
        quilt("1.21.2")
        quilt("1.21.3")
        quilt("1.21.4")
        quilt("1.21.5")
        quilt("1.21.6")
        quilt("1.21.7")
        quilt("1.21.8")
        quilt("1.21.9")
        quilt("1.21.10")
        quilt("1.21.11")
        quilt("26.1")
        quilt("26.1.1")
        quilt("26.1.2")
        quilt("26.2")
        quilt("26.3")
        quilt("26.4")
        quilt("26.4.1")

        neoForge("1.20.1")
        neoForge("1.20.2")
        neoForge("1.20.3")
        neoForge("1.20.4")
        neoForge("1.20.5")
        neoForge("1.20.6")
        neoForge("1.21")
        neoForge("1.21.1")
        neoForge("1.21.2")
        neoForge("1.21.3")
        neoForge("1.21.4")
        neoForge("1.21.5")
        neoForge("1.21.6")
        neoForge("1.21.7")
        neoForge("1.21.8")
        neoForge("1.21.9")
        neoForge("1.21.10")
        neoForge("1.21.11")
        neoForge("26.1")
        neoForge("26.1.1")
        neoForge("26.1.2")
        neoForge("26.2")
        neoForge("26.3")
        neoForge("26.4")
        neoForge("26.4.1")

        forge("1.20")
        forge("1.20.1")
        forge("1.20.2")
        forge("1.20.3")
        forge("1.20.4")
        forge("1.20.6")
        forge("1.21")
        forge("1.21.1")
        forge("1.21.3")
        forge("1.21.4")
        forge("1.21.5")
        forge("1.21.6")
        forge("1.21.7")
        forge("1.21.8")
        forge("1.21.9")
        forge("1.21.10")
        forge("1.21.11")
        forge("26.1")
        forge("26.1.1")
        forge("26.1.2")
        forge("26.2")
        forge("26.3")
        forge("26.4")
        forge("26.4.1")

        vcsVersion = "1.21.11-fabric"
    }
}

rootProject.name = "wWaypoints"
