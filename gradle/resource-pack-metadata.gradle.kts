import org.gradle.language.jvm.tasks.ProcessResources

data class PackFormats(val resources: Int, val data: Int)

val resourcePackFormats = mapOf(
	"1.8.9" to PackFormats(1, 1),
	"1.20" to PackFormats(15, 15),
	"1.20.1" to PackFormats(15, 15),
	"1.20.2" to PackFormats(18, 18),
	"1.20.3" to PackFormats(22, 26),
	"1.20.4" to PackFormats(22, 26),
	"1.20.5" to PackFormats(32, 41),
	"1.20.6" to PackFormats(32, 41),
	"1.21" to PackFormats(34, 48),
	"1.21.1" to PackFormats(34, 48),
	"1.21.2" to PackFormats(42, 57),
	"1.21.3" to PackFormats(42, 57),
	"1.21.4" to PackFormats(46, 61),
	"1.21.5" to PackFormats(55, 71),
	"1.21.6" to PackFormats(63, 80),
	"1.21.7" to PackFormats(64, 81),
	"1.21.8" to PackFormats(64, 81),
	"1.21.9" to PackFormats(69, 88),
	"1.21.10" to PackFormats(69, 88),
	"1.21.11" to PackFormats(75, 94),
	"26.1" to PackFormats(84, 101),
	"26.1.1" to PackFormats(84, 101),
	"26.1.2" to PackFormats(84, 101),
	"26.2" to PackFormats(88, 107),
	"26.3" to PackFormats(97, 121),
	"26.4" to PackFormats(104, 129),
	"26.4.1" to PackFormats(104, 129)
)
val resourcePackMinecraftVersion = project.name.substringBeforeLast('-')
val resourcePackLoader = project.name.substringAfterLast('-')
val packFormats = requireNotNull(resourcePackFormats[resourcePackMinecraftVersion]) {
	"No resource-pack format is configured for Minecraft $resourcePackMinecraftVersion"
}
val splitLegacyFormatTransition = resourcePackMinecraftVersion in setOf("1.21.9", "1.21.10", "1.21.11")
val resourcePackFormatMetadata = when {
	// NeoForge deliberately treats a pack section without format fields as supporting every format.
	splitLegacyFormatTransition && resourcePackLoader == "neoforge" -> ""
	// Forge parses the same file as both pack types. A data-format singleton is accepted by both
	// codecs, while Forge folds the component's resources into its current-format mod_resources pack.
	splitLegacyFormatTransition && resourcePackLoader == "forge" -> """
		"pack_format": ${packFormats.data},
		"min_format": ${packFormats.data},
		"max_format": ${packFormats.data}
	""".trimIndent()
	packFormats.resources > 64 -> """
		"min_format": ${packFormats.resources},
		"max_format": ${packFormats.data}
	""".trimIndent()
	packFormats.resources > 15 -> """
		"pack_format": ${packFormats.resources},
		"supported_formats": [${packFormats.resources}, ${packFormats.data}]
	""".trimIndent()
	else -> "\"pack_format\": ${packFormats.resources}"
}
val resourcePackMetadata = buildString {
	append("\"description\": \"wWaypoints resources\"")
	if (resourcePackFormatMetadata.isNotEmpty()) {
		append(",\n")
		append(resourcePackFormatMetadata)
	}
}

tasks.named<ProcessResources>("processResources") {
	inputs.property("resourcePackMetadata", resourcePackMetadata)
	filesMatching("pack.mcmeta") {
		expand("resource_pack_metadata" to resourcePackMetadata)
	}
}
