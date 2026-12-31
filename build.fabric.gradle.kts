import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import groovy.json.JsonOutput

plugins {
    id("dev.kikugie.loom-back-compat")
    `maven-publish`
}

apply(from = rootProject.file("build.mixin-resources.gradle.kts"))
apply(from = rootProject.file("gradle/resource-pack-metadata.gradle.kts"))
apply(from = rootProject.file("gradle/development-tools.gradle.kts"))
apply(from = rootProject.file("gradle/native-render-test.gradle.kts"))
apply(from = rootProject.file("gradle/version-parity.gradle.kts"))
apply(from = rootProject.file("gradle/compatibility-cohorts.gradle.kts"))
apply(from = rootProject.file("gradle/shared-jar-references.gradle.kts"))
apply(from = rootProject.file("gradle/shared-loader-metadata.gradle.kts"))

val compatibilityMinecraftRange = extra["compatibility.minecraftRange"] as String
val compatibilityArchiveVersion = extra["compatibility.archiveVersion"] as String
val compatibilityReleaseAnchor = extra["compatibility.releaseAnchor"] as Boolean

version = "${property("mod.version")}+${compatibilityArchiveVersion}"
group = property("mod.group") as String
val quiltTarget = sc.current.project.endsWith("-quilt")
// Quilt Loader consumes the Fabric descriptor and intermediary-mapped classes.
base.archivesName = "${property("mod.name")} ${property("mod.version")} Fabric $compatibilityArchiveVersion"

val requiredJava = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}
repositories {
    maven("https://maven.terraformersmc.com/releases/")
    maven("https://maven.nucleoid.xyz/")
    maven("https://maven.quiltmc.org/repository/release/")
    maven("https://pkgs.dev.azure.com/djtheredstoner/DevAuth/_packaging/public/maven/v1") {
        name = "DevAuth"
        content { includeGroup("me.djtheredstoner") }
    }
}

val authenticatedDevClient = providers.gradleProperty("authenticatedDevClient")
    .map(String::toBoolean)
    .getOrElse(false)
val requestedRunDirectory = providers.gradleProperty("wwaypointsRunDirectory").orNull
val oneClientTarget = !quiltTarget && hasProperty("deps.oneconfig")
val oneClientDev = oneClientTarget &&
    providers.gradleProperty("wwaypointsOneClientDev").orNull.toBoolean()
val devAuthConfigDirectory = providers.gradleProperty("wwaypointsDevAuthConfigDirectory").orNull

configurations.configureEach {
    // The optional UI mods require a newer loader in their development profile.
    if (oneClientDev && sc.current.parsed < "26.3") resolutionStrategy.force("net.fabricmc:fabric-loader:0.19.5")
    if (quiltTarget) {
        exclude(group = "net.fabricmc", module = "fabric-loader")
    }
    if (sc.current.parsed >= "26.3" && name.endsWith("compileClasspath", ignoreCase = true)) {
        // Fabric's newer Mixin changes Redirect.at/slice to arrays. Quilt's
        // MixinExtras still reads scalar annotations, so compile the shared JAR
        // against their common ABI without changing either loader's runtime.
        resolutionStrategy.force("net.fabricmc:sponge-mixin:0.17.2+mixin.0.8.7")
    }
}

loom {
    splitEnvironmentSourceSets()
    // Quilt joins grouped classpath directories, not the contents of split jars.
    // Keep dependency jars intact so their Fabric descriptors remain discoverable.
    if (quiltTarget) splitModDependencies.set(false)
	if (sc.current.parsed < "1.21.5") {
		accessWidenerPath = rootProject.file("src/main/resources/wwaypoints.accesswidener")
	}

    mods {
        register("wwaypoints") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets["client"])
        }
    }

    runConfigs.all {
        preferGradleTask = true
        generateRunConfig = true
        runDirectory = requestedRunDirectory?.let(rootProject::file)
            ?: rootProject.file(providers.gradleProperty("wwaypointsParityRun").getOrElse("run/${sc.current.project}"))
        if (name == "client" && authenticatedDevClient) {
            vmArg("-Ddevauth.enabled=true")
            vmArg("-Ddevauth.account=main")
            devAuthConfigDirectory?.let { vmArg("-Ddevauth.configDir=${rootProject.file(it).absolutePath}") }
        }
		project.findProperty("wwaypoints.quickPlayWorld")?.toString()?.takeIf { it.isNotBlank() }?.let {
			programArgs("--quickPlaySingleplayer", it)
		}
    }
}

if (quiltTarget) {
    // Loom writes Fabric's property names; Quilt 0.30 reads these development
    // settings under loader.* even when it consumes Fabric mod descriptors.
    tasks.matching { it.name == "configureClientLaunch" }.configureEach {
        outputs.upToDateWhen { false }
        doLast {
            val launchConfig = rootProject.file(".gradle/loom-cache/projects/${project.name}/launch.cfg")
            val quiltProperties = setOf("development", "classPathGroups", "remapClasspathFile",
                "gameJarPath", "gameJarPath.client", "gameJarPath.server", "defaultMixinRemapType")
            val lines = launchConfig.readLines().filterNot { line ->
                quiltProperties.any { line.trimStart().startsWith("loader.$it=") }
            }
            launchConfig.writeText(lines.flatMap { line ->
                val property = line.trimStart().substringBefore('=')
                if (property.startsWith("fabric.") && property.removePrefix("fabric.") in quiltProperties) {
                    listOf(line, line.replaceFirst("fabric.", "loader."))
                } else listOf(line)
            }.joinToString("\n", postfix = "\n"))
        }
    }
}

tasks.register("prepareFastClient") {
    group = "fabric"
    description = "Compiles the client and writes a local direct-launch cache for local launch scripts."
    dependsOn(tasks.named("clientClasses"), tasks.named("configureClientLaunch"))

    doLast {
        val runTask = tasks.named<JavaExec>("runClient").get()
        val cacheFile = rootProject.layout.buildDirectory.file("fast-client/${sc.current.project}.json").get().asFile
        cacheFile.parentFile.mkdirs()

        val portableJvmArgs = runTask.allJvmArgs.filterNot { it.startsWith("-Ddevauth.") }
        val payload = mapOf(
            "oneClientDev" to oneClientDev,
            "java" to runTask.javaLauncher.get().executablePath.asFile.absolutePath,
            "mainClass" to runTask.mainClass.get(),
            // Empty source sets (such as Kotlin main) have no output directory to launch from.
            "classpath" to runTask.classpath.filter { it.exists() }.asPath,
            "jvmArgs" to portableJvmArgs,
            "programArgs" to runTask.args.orEmpty()
        )
        cacheFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(payload)))
        logger.lifecycle("Fast client launch cache written to {}", cacheFile)
    }
}

if (oneClientTarget) apply(from = rootProject.file("gradle/oneclient-compose.gradle.kts"))

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    loomx.applyMojangMappings()

    if (quiltTarget) {
        modImplementation("org.quiltmc:quilt-loader:${property("deps.quilt_loader")}")
        implementation("net.fabricmc:sponge-mixin:0.17.2+mixin.0.8.7")
        implementation("io.github.llamalad7:mixinextras-fabric:0.5.4")
        implementation("org.quiltmc:quilt-json5:1.0.4+final")
        implementation("org.quiltmc:quilt-config:1.3.3")
    } else {
        modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    }
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    modImplementation("com.terraformersmc:modmenu:${property("deps.modmenu")}")
    if (authenticatedDevClient) {
        // Development-only Microsoft authentication. This is never bundled in release jars.
        modRuntimeOnly("me.djtheredstoner:DevAuth-fabric:${property("deps.devauth")}")
    }

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(sourceSets["client"].output)
}

sourceSets.test {
    compileClasspath += sourceSets["client"].output
    runtimeClasspath += sourceSets["client"].output
}

java {
    withSourcesJar()
    sourceCompatibility = requiredJava
    targetCompatibility = requiredJava
    toolchain.languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = requiredJava.majorVersion.toInt()
}

tasks.withType<AbstractArchiveTask>().configureEach {
    archiveVersion.set("")
}

tasks.test {
    useJUnitPlatform()
    workingDir = rootProject.projectDir
}

tasks.processResources {
    exclude("META-INF/neoforge.mods.toml", "META-INF/mods.toml")
    // Generated from the expanded Fabric descriptor by shared-loader-metadata.gradle.kts.
    exclude("quilt.mod.json")
    val props = mapOf(
        "version" to project.property("mod.version"),
        "minecraft_version" to compatibilityMinecraftRange,
        "java_version" to requiredJava.majorVersion,
        // 26.4 Fabric API requires 0.20.0 even on loaders exposing Fabric compatibility.
        "fabric_loader_version" to when {
            sc.current.parsed >= "26.4" -> "0.20.0"
            sc.current.parsed >= "26.1" -> "0.19.2"
            else -> project.property("deps.fabric_loader")
        },
        "modmenu_version" to project.property("deps.modmenu")
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        if (sc.current.parsed >= "1.21.5") {
            filter { line: String ->
                if (line.contains("\"accessWidener\"") || line.contains("\"access_widener\"")) null else line
            }
        }
        expand(props)
    }
}

// The version-specific mixin config is generated into main resources. Do not also
// package the Stonecutter source template from the split client resource set.
tasks.named<ProcessResources>("processClientResources") {
    exclude("wwaypoints.client.mixins.json")
    if (sc.current.parsed < "1.21.6") {
        exclude("assets/wwaypoints/shaders/core/rendertype_item_entity_translucent_cull_nofog.fsh")
    }
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    description = "Builds the combined Fabric+Quilt jar and collects it at the repository root."
    dependsOn(loomx.modJar)
    onlyIf { compatibilityReleaseAnchor }
    from(loomx.modJar.flatMap { it.archiveFile })
    into(rootProject.layout.buildDirectory.dir("cohorts"))
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifactId = property("mod.name") as String
            from(components["java"])
        }
    }
}
