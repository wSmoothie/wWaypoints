import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.bundling.Jar
import org.gradle.language.jvm.tasks.ProcessResources

// Opt-in game test that opens every window in one Minecraft version and records it for tools/version-parity.
// With -PwwaypointsParity=true, versionParityJar packs it as its own development mod; released jars never contain it.
if (providers.gradleProperty("wwaypointsParity").map(String::toBoolean).getOrElse(false)) {
	val sets = extensions.getByType<JavaPluginExtension>().sourceSets
	val loader = project.name.substringAfterLast('-')
	val minecraft = project.name.substringBeforeLast('-')
	val parity = sets.create("parity") {
		compileClasspath += sets.getByName("main").output + sets.getByName("test").compileClasspath
		// 1.8.9 compiles client code into main and leaves this set's own output empty.
		sets.findByName("client")?.takeIf { loader != "ornithe" }?.let { compileClasspath += it.output }
	}
	tasks.named(parity.compileJavaTaskName) { dependsOn("stonecutterGenerateParity", "classes") }

	val metadata = layout.buildDirectory.dir("generated/version-parity-metadata")
	val generateMetadata = tasks.register("generateVersionParityMetadata") {
		outputs.dir(metadata)
		doLast {
			val root = metadata.get().asFile
			root.deleteRecursively()
			root.mkdirs()
			if (loader == "fabric" || loader == "quilt" || loader == "ornithe") {
				root.resolve("fabric.mod.json").writeText("""
					{"schemaVersion": 1, "id": "wwaypoints_parity", "version": "1.0.0", "name": "wWaypoints Version Parity",
					 "environment": "client", "entrypoints": {"client": ["com.wwaypoints.dev.parity.ParityEntrypoint"]},
					 "depends": {"fabricloader": "*", "minecraft": "*", "wwaypoints": "*"}}
				""".trimIndent())
			} else {
				val modern = loader == "neoforge" && minecraft != "1.20.1" && minecraft != "1.20.2" && minecraft != "1.20.3" && minecraft != "1.20.4"
				val descriptor = root.resolve(if (modern) "META-INF/neoforge.mods.toml" else "META-INF/mods.toml")
				descriptor.parentFile.mkdirs()
				descriptor.writeText("""
					modLoader="javafml"
					loaderVersion="[1,)"
					license="AGPL-3.0-only"
					[[mods]]
					modId="wwaypoints_parity"
					version="1.0.0"
					displayName="wWaypoints Version Parity"
					displayTest="IGNORE_ALL_VERSION"
					[[dependencies.wwaypoints_parity]]
					modId="wwaypoints"
					type="required"
					mandatory=true
					versionRange="[0,)"
					ordering="AFTER"
					side="CLIENT"
				""".trimIndent())
			}
		}
	}

	val jar = tasks.register<Jar>("versionParityJar") {
		group = "verification"
		description = "Packs the opt-in version comparison mod for this Minecraft version."
		dependsOn(parity.classesTaskName, generateMetadata, "processResources")
		archiveFileName.set("wwaypoints-version-parity-${project.name}.jar")
		destinationDirectory.set(rootProject.layout.buildDirectory.dir("version-parity"))
		from(parity.output)
		from(metadata)
		from(tasks.named<ProcessResources>("processResources").map { it.destinationDir }) { include("pack.mcmeta") }
	}

	// tools/version-parity/run.py names an empty game folder, which each buildscript uses as its run folder, and a results folder.
	val gameFolder = providers.gradleProperty("wwaypointsParityRun")
	val results = providers.gradleProperty("wwaypointsParityOut")
	val port = providers.gradleProperty("wwaypointsParityPort")
	tasks.withType<JavaExec>().matching { it.name == "runClient" }.configureEach {
		if (gameFolder.isPresent) {
			args("--width", "1280", "--height", "720")
			// Fabric would try to remap a development jar in the mods folder; run.py puts it there for the other loaders.
			if (loader == "fabric" || loader == "quilt" || loader == "ornithe") classpath(jar)
		}
		results.orNull?.let { systemProperty("wwaypoints.parity.out", it) }
		if (gameFolder.isPresent) systemProperty("fabric.noGui", "true")
		port.orNull?.let { systemProperty("wwaypoints.parity.port", it) }
	}
}
