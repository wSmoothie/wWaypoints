import org.gradle.language.jvm.tasks.ProcessResources

val generatedMixinMinecraftVersion = project.name.substringBeforeLast('-')
val generatedMixinLoader = if (project.name == "1.20.1-neoforge") "forge"
    else project.name.substringAfterLast('-')
val generatedMixinCompatibilityLevel = when {
	// Forge 50's supplied Mixin knows Java 17 language features, while its ASM
	// can still read this Minecraft target's Java 21 classfiles.
	generatedMixinLoader == "forge" && generatedMixinMinecraftVersion == "1.20.6" -> "JAVA_17"
	// Forge's supplied Mixin accepts Java 21 language features; its ASM still
	// reads Java 25 classfiles. The compatibility level is not the JVM target.
	generatedMixinLoader == "forge" && compareVersion(generatedMixinMinecraftVersion, "26.1") >= 0 -> "JAVA_21"
	compareVersion(generatedMixinMinecraftVersion, "26.1") >= 0 -> "JAVA_25"
	generatedMixinMinecraftVersion.startsWith("1.20")
		&& compareVersion(generatedMixinMinecraftVersion, "1.20.5") < 0 -> "JAVA_17"
	else -> "JAVA_21"
}

// Client sources whose classes the GUI warmup preloads in the background. Mixin classes are
// excluded on purpose: they are applied by the loader and must never be loaded as ordinary
// classes. The generated list is a hint, so an entry a given target does not ship is harmless.
val guiWarmupSourceRoot = rootProject.file("src/client/java")
// Also initialized, on the client thread: the UI packages, whose static state is plain constants
// and lookup tables. These come first so the background load reaches the screens before anything
// else, and so an early open already benefits.
val guiWarmupInitRoots = listOf(
	"com/wwaypoints/client/screen",
	"com/wwaypoints/client/compat",
	"com/wwaypoints/client/label",
	"com/wwaypoints/client/util"
)
// Loaded only. Running a static initializer out here could start a service, an executor, or a
// save queue that this session would otherwise never have needed.
val guiWarmupLoadRoots = listOf("com/wwaypoints/client", "com/wwaypoints/importers")
val guiWarmupExcludedRoots = listOf("com/wwaypoints/client/mixin")
val GUI_WARMUP_LOAD_ONLY_MARKER = "#load-only"

fun guiWarmupScan(roots: List<String>): List<String> {
	if (!guiWarmupSourceRoot.isDirectory) return emptyList()
	return roots
		.map { guiWarmupSourceRoot.resolve(it) }
		.filter { it.isDirectory }
		.flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "java" }.toList() }
		.map { file -> file to guiWarmupSourceRoot.toPath().relativize(file.toPath()).joinToString("/") }
		.filterNot { (_, path) -> guiWarmupExcludedRoots.any { path.startsWith("$it/") } }
		// A file whose very first line opens a Stonecutter condition is commented out whole on
		// the targets that do not match it, so its class does not exist there.
		.filterNot { (file, _) -> file.useLines { it.firstOrNull()?.startsWith("//?") == true } }
		.map { (_, path) -> path.removeSuffix(".java").replace('/', '.') }
		.distinct()
		.sorted()
}

fun guiWarmupClassList(): String {
	val initNames = guiWarmupScan(guiWarmupInitRoots)
	val loadOnlyNames = guiWarmupScan(guiWarmupLoadRoots) - initNames.toSet()
	return (initNames + GUI_WARMUP_LOAD_ONLY_MARKER + loadOnlyNames).joinToString("\n", postfix = "\n")
}

fun parsedVersion(value: String): List<Int> = value.split('.').map { it.toIntOrNull() ?: 0 }
fun compareVersion(left: String, right: String): Int {
	val a = parsedVersion(left)
	val b = parsedVersion(right)
	for (index in 0 until maxOf(a.size, b.size)) {
		val result = (a.getOrElse(index) { 0 }).compareTo(b.getOrElse(index) { 0 })
		if (result != 0) return result
	}
	return 0
}

tasks.named<ProcessResources>("processResources") {
	// Every distributed jar carries its license terms.
	from(rootProject.files("LICENSE", "NOTICE.md")) { into("META-INF/wwaypoints") }
	inputs.property("generatedMixinMinecraftVersion", generatedMixinMinecraftVersion)
	inputs.property("generatedMixinLoader", generatedMixinLoader)
	inputs.property("activityReleaseVersion", project.property("mod.version"))
	inputs.files((guiWarmupInitRoots + guiWarmupLoadRoots)
		.map { fileTree(guiWarmupSourceRoot.resolve(it)) { include("**/*.java") } })
		.withPropertyName("guiWarmupSources")
	doLast {
		// A unique resource avoids looking up another mod's metadata on a shared classloader.
		val releaseFile = destinationDir.resolve("assets/wwaypoints/release-version.txt")
		releaseFile.parentFile.mkdirs()
		releaseFile.writeText(project.property("mod.version").toString())
		val warmupFile = destinationDir.resolve("assets/wwaypoints/gui-warmup-classes.txt")
		warmupFile.writeText(guiWarmupClassList())
		val mixins = mutableListOf(
			"AbstractWidgetAccessor",
			"BiomeManagerAccessor",
			"BitmapProviderGlyphAccessor",
			"ChatListenerCoordsMixin",
			"HopliteCaptureCommandsMixin",
			"HopliteMenuScanMixin",
			"SignTextPrivacyMixin",
			"AnvilTextPrivacyMixin",
			"EditBoxAccessor",
			"FontSetAccessor",
			"GameRendererAccessor",
			"MinecraftFpsAccessor",
			"KeyMappingClickModifierMixin",
			"KeyMappingCompareToMixin",
			"OptionsKeyMappingsAccessor",
			"ToastOverlayMixin"
		)
		if (compareVersion(generatedMixinMinecraftVersion, "1.20.5") >= 0) {
			mixins += listOf(
				"FontManagerAccessor",
				"MinecraftFontManagerAccessor"
			)
		} else {
			mixins += "LegacyFontAccessor"
		}

		if (compareVersion(generatedMixinMinecraftVersion, "1.21.6") < 0) {
			mixins += "LegacyItemRenderTargetMixin"
		}
		if (compareVersion(generatedMixinMinecraftVersion, "1.21.4") < 0) {
			val needsSyntheticFreeScissor = (generatedMixinLoader == "neoforge"
				&& compareVersion(generatedMixinMinecraftVersion, "1.20.2") >= 0
				&& compareVersion(generatedMixinMinecraftVersion, "1.20.4") < 0)
				|| (generatedMixinLoader == "forge"
					&& compareVersion(generatedMixinMinecraftVersion, "1.21") < 0)
			mixins += if (needsSyntheticFreeScissor) {
				"GuiGraphicsScissorRedirectMixin"
			} else {
				"GuiGraphicsScissorMixin"
			}
		}
		if (compareVersion(generatedMixinMinecraftVersion, "1.21.6") >= 0) {
			mixins += "GameRendererPostCompositeFillMixin"
			mixins += "GuiItemAlphaCaptureMixin"
		}
		if (compareVersion(generatedMixinMinecraftVersion, "1.21.6") >= 0
			&& compareVersion(generatedMixinMinecraftVersion, "26") < 0) {
			mixins += listOf(
				"GuiGraphicsAccessor",
				"GuiRendererItemAlphaMixin"
			)
		}
		if (compareVersion(generatedMixinMinecraftVersion, "26.1") >= 0) {
			mixins += "GuiWaypointOverlayMixin"
			if (compareVersion(generatedMixinMinecraftVersion, "26.4") >= 0) mixins += "GuiMouseAccessor"
			mixins += "GuiRendererItemAlphaMixin"
		}
		if (generatedMixinLoader == "forge" && generatedMixinMinecraftVersion in listOf("1.21.6", "1.21.7")) {
			mixins += listOf("ForgeLevelRendererFrameGraphMixin", "ForgeGuiWaypointOverlayMixin")
		}
		if (generatedMixinLoader == "forge" && generatedMixinMinecraftVersion in listOf("1.21.3", "1.21.5")) {
			mixins += "ForgeLevelRendererWorldMixin"
		}
		if (generatedMixinLoader == "forge" && generatedMixinMinecraftVersion == "1.21") {
			mixins += "ForgeGuiOverlayMixin"
		}
		if (generatedMixinLoader == "forge" && compareVersion(generatedMixinMinecraftVersion, "26.2") >= 0) {
			mixins += "ForgeLevelRendererSubmitMixin"
		}
		if (generatedMixinMinecraftVersion == "26.2") {
			mixins += "LevelRendererLateWaypointMixin"
		}
		if (compareVersion(generatedMixinMinecraftVersion, "1.21.5") < 0) {
			mixins += "LegacyRenderStateShardAccessor"
			if (generatedMixinLoader == "fabric" || generatedMixinLoader == "quilt") {
				mixins += "LegacyRenderTypeInvoker"
			}
		}
		if (generatedMixinMinecraftVersion == "1.21.9"
			&& (generatedMixinLoader == "fabric" || generatedMixinLoader == "quilt")) {
			mixins += "LevelRendererWorldRenderMixin"
		}
		if (generatedMixinLoader == "fabric" && project.hasProperty("deps.oneconfig")) {
			mixins += "MinecraftNativeScreenRouteMixin"
			if (compareVersion(generatedMixinMinecraftVersion, "1.21.6") < 0) mixins += "MinecraftLateGuiMixin"
		}
		if (compareVersion(generatedMixinMinecraftVersion, "1.21.11") >= 0) {
			mixins += listOf(
				"RenderSetupAccessor",
				"RenderSetupTextureBindingAccessor",
				"RenderTypeAccessor",
				"RenderTypeInvoker"
			)
		}

		val entries = mixins.distinct().joinToString(",\n") { "    \"$it\"" }
		val generated = """{
  "required": true,
  "minVersion": "0.8",
  "package": "com.wwaypoints.client.mixin",
  "compatibilityLevel": "$generatedMixinCompatibilityLevel",
  "client": [
$entries
  ],
  "injectors": {
    "defaultRequire": 1
  }
}
"""
		destinationDir.resolve("wwaypoints.client.mixins.json").writeText(generated)
	}
}
