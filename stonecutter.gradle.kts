plugins {
    id("dev.kikugie.stonecutter")
}

stonecutter active "1.21.11-fabric"

stonecutter parameters {
    val (minecraft, loader) = current.project.split('-', limit = 2)
	val codeLoader = when {
		loader == "quilt" -> "fabric"
		// Ornithe is Fabric Loader; Fabric API pieces it lacks come from src/legacy
		loader == "ornithe" -> "fabric"
		loader == "neoforge" && minecraft == "1.20.1" -> "forge"
		else -> loader
	}

    properties {
		tags(minecraft, loader, codeLoader)
    }

    constants {
		match(codeLoader, "fabric", "neoforge", "forge")
		match(loader, "quilt", "ornithe")
    }

    swaps["mod_version"] = "\"${properties.get<String>("mod.version")}\";"
    swaps["minecraft_version"] = "\"${node.metadata.version}\";"

    replacements {
        // 1.8.9: the shared code keeps Mojang's names, and these point it at the stand-ins in src/legacy
        string(current.project == "1.8.9-ornithe") {
            replace("net.minecraft.core.BlockPos", "com.wwaypoints.legacy.core.BlockPos")
            replace("net.minecraft.core.Direction", "com.wwaypoints.legacy.core.Direction")
            replace("net.minecraft.util.Mth", "com.wwaypoints.legacy.util.Mth")
            replace("net.minecraft.network.chat.", "com.wwaypoints.legacy.network.chat.")
            replace("net.minecraft.ChatFormatting", "com.wwaypoints.legacy.ChatFormatting")
            replace("net.minecraft.util.FormattedCharSequence", "com.wwaypoints.legacy.util.FormattedCharSequence")
            replace("net.minecraft.util.FormattedCharSink", "com.wwaypoints.legacy.util.FormattedCharSink")
            replace("net.minecraft.util.StringDecomposer", "com.wwaypoints.legacy.util.StringDecomposer")
            replace("net.minecraft.client.gui.navigation.", "com.wwaypoints.legacy.gui.navigation.")
            // the 26.4 rules for these are longer, so they are mirrored here rather than shadowing the ones above
            replace("net.minecraft.util.Mth.clamp(", "com.wwaypoints.legacy.util.Mth.clamp(")
            replace("net.minecraft.commands.SharedSuggestionProvider", "com.wwaypoints.legacy.commands.SharedSuggestionProvider")
            // package only: a rule spelling out "Identifier" would hide the pre-1.21.11 Identifier -> ResourceLocation
            // rename on the other nodes, because Stonecutter matches the longest rule even where it is switched off
            replace("net.minecraft.resources.", "com.wwaypoints.legacy.resources.")
            replace("net.minecraft.client.gui.narration.", "com.wwaypoints.legacy.gui.narration.")
            replace("net.fabricmc.api.EnvType", "com.wwaypoints.legacy.fabric.EnvType")
            replace("net.fabricmc.api.Environment", "com.wwaypoints.legacy.fabric.Environment")
            replace("org.lwjgl.glfw.GLFW", "com.wwaypoints.legacy.glfw.GLFW")
            // the Forge 26.x GuiGraphics rules are longer, so they are mirrored here rather than shadowing this one
            replace("net.minecraft.client.gui.GuiGraphics", "com.wwaypoints.legacy.gui.GuiGraphics")
            replace("import net.minecraft.client.gui.GuiGraphics;", "import com.wwaypoints.legacy.gui.GuiGraphics;")
            replace("net.minecraft.client.gui.GuiGraphics graphics", "com.wwaypoints.legacy.gui.GuiGraphics graphics")
            replace("net.minecraft.client.gui.GuiGraphics guiGraphics", "com.wwaypoints.legacy.gui.GuiGraphics guiGraphics")
            replace("net.minecraft.client.gui.Font", "com.wwaypoints.legacy.gui.Font")
            replace("com.mojang.blaze3d.vertex.PoseStack", "com.wwaypoints.legacy.vertex.PoseStack")
            replace("net.minecraft.world.item.ItemStack", "com.wwaypoints.legacy.world.item.ItemStack")
            replace("com.mojang.blaze3d.platform.InputConstants", "com.wwaypoints.legacy.input.InputConstants")
            replace("net.minecraft.client.KeyMapping", "com.wwaypoints.legacy.input.KeyMapping")
            replace("net.minecraft.client.Minecraft", "com.wwaypoints.legacy.client.Minecraft")
            replace("net.minecraft.client.gui.screens.", "com.wwaypoints.legacy.gui.screens.")
            replace("net.minecraft.client.gui.components.AbstractWidget", "com.wwaypoints.legacy.gui.components.AbstractWidget")
            replace("net.minecraft.client.gui.components.Renderable", "com.wwaypoints.legacy.gui.components.Renderable")
            replace("net.minecraft.client.gui.components.Tooltip", "com.wwaypoints.legacy.gui.components.Tooltip")
            replace("net.minecraft.client.gui.components.events.GuiEventListener", "com.wwaypoints.legacy.gui.components.events.GuiEventListener")
            replace("net.minecraft.world.phys.Vec3", "com.wwaypoints.legacy.world.phys.Vec3")
            replace("net.minecraft.client.player.LocalPlayer", "com.wwaypoints.legacy.client.LocalPlayer")
            replace("net.minecraft.client.multiplayer.ClientLevel", "com.wwaypoints.legacy.client.ClientLevel")
            replace("net.minecraft.client.multiplayer.ClientPacketListener", "com.wwaypoints.legacy.client.ClientPacketListener")
            replace("net.minecraft.client.multiplayer.ServerData", "com.wwaypoints.legacy.client.ServerData")
            replace("net.minecraft.client.User", "com.wwaypoints.legacy.client.User")
            replace("net.minecraft.client.Options", "com.wwaypoints.legacy.client.Options")
            replace("net.minecraft.client.gui.components.EditBox", "com.wwaypoints.legacy.gui.components.EditBox")
            replace("net.minecraft.client.gui.components.AbstractSliderButton", "com.wwaypoints.legacy.gui.components.AbstractSliderButton")
            replace("net.minecraft.client.gui.components.Button", "com.wwaypoints.legacy.gui.components.Button")
            replace("net.minecraft.Util", "com.wwaypoints.legacy.Util")
            replace("net.minecraft.world.phys.AABB", "com.wwaypoints.legacy.world.phys.AABB")
            replace("net.minecraft.world.phys.shapes.VoxelShape", "com.wwaypoints.legacy.world.phys.shapes.VoxelShape")
            replace("net.minecraft.world.phys.shapes.Shapes", "com.wwaypoints.legacy.world.phys.shapes.Shapes")
            replace("net.minecraft.world.phys.shapes.BooleanOp", "com.wwaypoints.legacy.world.phys.shapes.BooleanOp")
            replace("net.minecraft.util.RandomSource", "com.wwaypoints.legacy.util.RandomSource")
            replace("net.minecraft.world.entity.player.Player", "com.wwaypoints.legacy.client.Player")
            replace("net.minecraft.world.phys.HitResult", "com.wwaypoints.legacy.world.phys.HitResult")
            replace("net.minecraft.world.phys.BlockHitResult", "com.wwaypoints.legacy.world.phys.BlockHitResult")
            replace("net.minecraft.world.item.Items", "com.wwaypoints.legacy.world.item.Items")
            replace("net.minecraft.world.item.Item", "com.wwaypoints.legacy.world.item.Item")
            replace("net.minecraft.world.item.BlockItem", "com.wwaypoints.legacy.world.item.BlockItem")
            replace("net.minecraft.core.registries.BuiltInRegistries", "com.wwaypoints.legacy.world.item.BuiltInRegistries")
            replace("net.minecraft.world.level.", "com.wwaypoints.legacy.world.level.")
            replace("net.minecraft.tags.", "com.wwaypoints.legacy.tags.")
            replace("net.minecraft.commands.", "com.wwaypoints.legacy.commands.")
            replace("com.mojang.blaze3d.vertex.VertexConsumer", "com.wwaypoints.legacy.vertex.VertexConsumer")
            replace("com.mojang.blaze3d.vertex.BufferBuilder", "com.wwaypoints.legacy.vertex.BufferBuilder")
            replace("net.minecraft.client.renderer.MultiBufferSource", "com.wwaypoints.legacy.vertex.MultiBufferSource")
            replace("net.minecraft.client.Camera", "com.wwaypoints.legacy.client.Camera")
            replace("net.minecraft.client.gui.components.CycleButton", "com.wwaypoints.legacy.gui.components.CycleButton")
            replace("com.mojang.math.Axis", "com.wwaypoints.legacy.math.Axis")
            replace("FriendlyByteBuf", "PacketByteBuf")
            replace("net.minecraft.world.InteractionHand", "com.wwaypoints.legacy.world.InteractionHand")
            replace("net.minecraft.client.server.IntegratedServer", "com.wwaypoints.legacy.client.IntegratedServer")
            replace("net.minecraft.network.protocol.game.ClientboundOpenScreenPacket", "com.wwaypoints.legacy.network.ClientboundOpenScreenPacket")
            replace("net.minecraft.client.renderer.GameRenderer", "com.wwaypoints.legacy.client.GameRenderer")
            replace("net.minecraft.client.multiplayer.PlayerInfo", "com.wwaypoints.legacy.client.PlayerInfo")
            replace("net.minecraft.client.resources.DefaultPlayerSkin", "com.wwaypoints.legacy.client.DefaultPlayerSkin")
            replace("net.minecraft.client.resources.SkinManager", "com.wwaypoints.legacy.client.SkinManager")
            replace("net.minecraft.client.gui.components.PlayerFaceRenderer", "com.wwaypoints.legacy.gui.components.PlayerFaceRenderer")
            replace("import net.minecraft.client.gui.components.PlayerFaceRenderer;", "import com.wwaypoints.legacy.gui.components.PlayerFaceRenderer;")
            replace("net.minecraft.nbt.CompoundTag", "com.wwaypoints.legacy.nbt.CompoundTag")
            replace("net.minecraft.client.renderer.RenderStateShard", "com.wwaypoints.legacy.vertex.RenderStateShard")
            replace("com.mojang.blaze3d.platform.NativeImage", "com.wwaypoints.legacy.texture.NativeImage")
            replace("net.minecraft.client.renderer.texture.DynamicTexture", "com.wwaypoints.legacy.texture.DynamicTexture")
            replace("net.minecraft.client.renderer.texture.TextureManager", "com.wwaypoints.legacy.texture.TextureManager")
            replace("com.mojang.blaze3d.systems.RenderSystem", "com.wwaypoints.legacy.render.RenderSystem")
            replace("org.lwjgl.system.", "com.wwaypoints.legacy.lwjgl.system.")
            replace("org.lwjgl.PointerBuffer", "com.wwaypoints.legacy.lwjgl.PointerBuffer")
            replace("org.lwjgl.util.tinyfd.", "com.wwaypoints.legacy.lwjgl.tinyfd.")
            replace("net.minecraft.core.GlobalPos", "com.wwaypoints.legacy.core.GlobalPos")
            replace("net.minecraft.world.entity.Pose", "com.wwaypoints.legacy.world.entity.Pose")
            replace("net.minecraft.world.InteractionResult", "com.wwaypoints.legacy.world.InteractionResult")
            replace("net.minecraft.SharedConstants", "com.wwaypoints.legacy.SharedConstants")
            replace("net.minecraft.sounds.", "com.wwaypoints.legacy.sounds.")
            replace("net.minecraft.client.resources.sounds.SimpleSoundInstance", "com.wwaypoints.legacy.sounds.SimpleSoundInstance")
            replace("net.minecraft.client.gui.components.events.ContainerEventHandler", "com.wwaypoints.legacy.gui.components.events.ContainerEventHandler")
            replace("net.minecraft.client.gui.components.events.AbstractContainerEventHandler", "com.wwaypoints.legacy.gui.components.events.AbstractContainerEventHandler")
            replace("com.mojang.blaze3d.platform.Window", "com.wwaypoints.legacy.client.Window")
            replace("net.minecraft.client.renderer.rendertype.RenderType", "com.wwaypoints.legacy.vertex.RenderType")
            replace("net.minecraft.world.phys.shapes.CollisionContext", "com.wwaypoints.legacy.world.phys.shapes.CollisionContext")
            // Fabric API: prefix only, so the 26.x keybinding/keymapping renames further along the name still apply there;
            // stand-ins live under com.wwaypoints.legacy.fabric.api with Fabric's package names
            replace("net.fabricmc.fabric.api.", "com.wwaypoints.legacy.fabric.api.")
        }

        string(current.parsed < "1.21.11") {
            replace("Identifier", "ResourceLocation")
            replace("net.minecraft.util.Util", "net.minecraft.Util")
            replace(".identifier()", ".location()")
            replace(".yRot()", ".getYRot()")
            replace(".xRot()", ".getXRot()")
        }

		// 1.8.9 maps RenderType to its own stand-in (below), so this rename skips it
		string(current.parsed < "1.21.11" && current.project != "1.8.9-ornithe") {
			replace("net.minecraft.client.renderer.rendertype.RenderType", "net.minecraft.client.renderer.RenderType")
		}

		string(current.parsed < "1.21.9") {
			replace("net.minecraft.world.entity.player.PlayerSkin", "net.minecraft.client.resources.PlayerSkin")
			replace("com.mojang.blaze3d.font.UnbakedGlyph", "com.mojang.blaze3d.font.GlyphInfo")
			replace("UnbakedGlyph", "GlyphInfo")
			replace("glyph.info().getAdvance()", "glyph.getAdvance()")
			replace(".getProfile().name()", ".getProfile().getName()")
			replace(".getWindow().handle()", ".getWindow().getWindow()")
			replace("InputConstants.isKeyDown(client.getWindow(),", "InputConstants.isKeyDown(client.getWindow().getWindow(),")
			replace("InputConstants.isKeyDown(window,", "InputConstants.isKeyDown(window.getWindow(),")
		}

        string(current.parsed >= "26.1") {
            replace("KeyBindingHelper", "KeyMappingHelper")
            replace("client.keybinding.v1", "client.keymapping.v1")
            replace("registerKeyBinding", "registerKeyMapping")
            replace("net.minecraft.client.gui.render.state", "net.minecraft.client.renderer.state.gui")
			replace("com.mojang.blaze3d.platform.DepthTestFunction", "com.mojang.blaze3d.platform.CompareOp")
			replace("DepthTestFunction", "CompareOp")
			replace("DepthTestFunction.NO_DEPTH_TEST", "CompareOp.ALWAYS_PASS")
			replace("DepthTestFunction.LEQUAL_DEPTH_TEST", "CompareOp.LESS_THAN_OR_EQUAL")
			replace("net.fabricmc.fabric.api.client.rendering.v1.world.", "net.fabricmc.fabric.api.client.rendering.v1.level.")
			replace("net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext", "net.fabricmc.fabric.api.client.rendering.v1.level." + if (current.parsed >= "26.4") "LevelSubmitContext" else "LevelRenderContext")
			replace("WorldRenderContext", if (current.parsed >= "26.4") "LevelSubmitContext" else "LevelRenderContext")
			replace("WorldRenderEvents", "LevelRenderEvents")
			replace("context.matrices()", "context.poseStack()")
			replace("context.consumers()", "context.bufferSource()")
			replace("context.commandQueue()", "context.submitNodeCollector()")
        }

		// Keep extractor adapters in our namespace on every loader to avoid collisions with other mods.
		string(current.parsed >= "26.1") {
			replace("import net.minecraft.client.gui.GuiGraphics;", "import com.wwaypoints.client.compat.GuiGraphics26;")
			replace("net.minecraft.client.gui.GuiGraphics graphics", "com.wwaypoints.client.compat.GuiGraphics26 graphics")
			replace("net.minecraft.client.gui.GuiGraphics guiGraphics", "com.wwaypoints.client.compat.GuiGraphics26 guiGraphics")
			replace("GuiGraphics ", "GuiGraphics26 ")
			replace("new GuiGraphics(", "new GuiGraphics26(")
			replace("import net.minecraft.client.gui.components.PlayerFaceRenderer;", "import com.wwaypoints.client.compat.PlayerFaceRenderer26;")
			replace("PlayerFaceRenderer.", "PlayerFaceRenderer26.")
		}

		string(current.parsed < "1.21.9" && (current.project.endsWith("-neoforge") || current.project.endsWith("-forge"))) {
			replace("net.minecraft.client.input.KeyEvent", "com.wwaypoints.client.compat.KeyEvent")
			replace("net.minecraft.client.input.CharacterEvent", "com.wwaypoints.client.compat.CharacterEvent")
			replace("net.minecraft.client.input.MouseButtonEvent", "com.wwaypoints.client.compat.MouseButtonEvent")
		}

		string(current.parsed >= "26.2") {
			replace("com.mojang.blaze3d.vertex.VertexFormat.Mode", "com.mojang.blaze3d.PrimitiveTopology")
			replace("VertexFormat.Mode", "PrimitiveTopology")
			replace(".setScreen(", ".setScreenAndShow(")
			replace(".gui.getChat()", ".gui.hud.getChat()")
			replace(".gui.setOverlayMessage(", ".gui.hud.setOverlayMessage(")
			replace(".gameRenderer.getMainCamera()", ".gameRenderer.mainCamera()")
			replace("client.getToastManager()", "client.gui.toastManager()")
		}

		string(current.parsed >= "26.3") {
			replace("org.lwjgl.glfw.GLFW", "com.wwaypoints.client.compat.GLFW26")
			replace("GLFW.", "GLFW26.")
			replace("InputConstants.Type.KEYSYM", "InputConstants.Type.KEYBOARD")
			replace("InputConstants.isKeyDown(client.getWindow(),", "InputConstants.isKeyDown(")
			replace("event.button()", "com.wwaypoints.client.compat.SdlInputCompat.legacyMouseButton(event)")
			replace("e.button()", "com.wwaypoints.client.compat.SdlInputCompat.legacyMouseButton(e)")
			replace("scaled.button()", "com.wwaypoints.client.compat.SdlInputCompat.legacyMouseButton(scaled)")
			replace("InputConstants.Type.MOUSE.getOrCreate(", "com.wwaypoints.client.compat.SdlInputCompat.mouseKey(")
			replace("Util.getPlatform().openUri", "com.mojang.blaze3d.Blaze3D.openUri")
			replace("Util.getPlatform().openPath", "com.mojang.blaze3d.Blaze3D.openPath")
			replace("InteractionResult.SwingSource.CLIENT", "InteractionResult.SwingSource.PREDICTED")
			replace("com.mojang.blaze3d.pipeline.ColorTargetState", "com.mojang.renderpearl.api.pipeline.ColorTargetState")
			replace("com.mojang.blaze3d.pipeline.DepthStencilState", "com.mojang.renderpearl.api.pipeline.DepthStencilState")
			replace("com.mojang.blaze3d.pipeline.BlendFunction", "com.mojang.renderpearl.api.pipeline.BlendFunction")
			replace("com.mojang.blaze3d.platform.CompareOp", "com.mojang.renderpearl.api.pipeline.CompareOp")
			replace("com.mojang.blaze3d.shaders.UniformType", "com.mojang.renderpearl.api.pipeline.UniformType")
			replace("com.mojang.blaze3d.PrimitiveTopology", "com.mojang.renderpearl.api.pipeline.PrimitiveTopology")
			replace("com.mojang.blaze3d.buffers.GpuBuffer", "com.mojang.renderpearl.api.buffers.GpuBuffer")
			replace("com.mojang.blaze3d.textures.Gpu", "com.mojang.renderpearl.api.textures.Gpu")
			replace("com.mojang.blaze3d.systems.CommandEncoder", "com.mojang.renderpearl.api.commands.CommandEncoder")
			replace("com.mojang.blaze3d.systems.RenderPass", "com.mojang.renderpearl.api.commands.RenderPass")
			replace("com/mojang/blaze3d/textures/GpuTexture", "com/mojang/renderpearl/api/textures/GpuTexture")
			replace("com/mojang/blaze3d/systems/CommandEncoder", "com/mojang/renderpearl/api/commands/CommandEncoder")
		}
		string(current.parsed >= "26.3" && current.parsed < "26.4") {
			replace("com.mojang.blaze3d.pipeline.RenderPipeline", "com.mojang.renderpearl.api.pipeline.RenderPipeline")
			replace("com.mojang.blaze3d.vertex.VertexFormat", "com.mojang.renderpearl.api.vertex.VertexFormat")
			replace("com/mojang/blaze3d/pipeline/RenderPipeline", "com/mojang/renderpearl/api/pipeline/RenderPipeline")
		}
		string(current.parsed >= "26.4") {
			replace("net.minecraft.util.Mth.clamp(", "java.lang.Math.clamp(")
			replace("Mth.clamp(", "Math.clamp(")
			replace("net.minecraft.commands.SharedSuggestionProvider", "net.minecraft.commands.suggestions.SuggestionContext")
			replace("SharedSuggestionProvider", "SuggestionContext")

			replace("net.minecraft.client.renderer.RenderPipelines", "net.minecraft.client.gui.GuiPipeline")
			replace("RenderPipelines.GUI_TEXTURED", "GuiPipeline.TEXTURED")
			replace("net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED", "net.minecraft.client.gui.GuiPipeline.TEXTURED")
			replace("fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER)", "fluid.is(Fluids.WATER)")
			replace("fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA)", "fluid.is(Fluids.LAVA)")
			replace("blit(RenderPipeline pipeline,", "blit(net.minecraft.client.gui.GuiPipeline pipeline,")
			replace("RenderSetup.builder(pipeline)", "RenderSetup.nonOitBuilder(pipeline)")
			replace("isHoveredOrFocused()", "isHighlighted()")
		}
    }
}

val fabricReleaseAnchors = listOf(
	"1.20", "1.20.2", "1.20.3", "1.20.5",
	"1.21", "1.21.2", "1.21.4", "1.21.5", "1.21.6", "1.21.9", "1.21.11",
	"26.1", "26.2", "26.3", "26.4", "26.4.1"
)
val neoForgeReleaseAnchors = listOf("1.20.1") + fabricReleaseAnchors.filterNot { it == "1.20" }
    .flatMap { if (it == "1.20.3") listOf(it, "1.20.4") else listOf(it) }
val forgeVersions = listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.6", "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.2", "26.3", "26.4", "26.4.1")

tasks.register<Delete>("cleanCohorts") {
	group = "build"
	description = "Deletes collected compatibility-cohort jars."
	delete(layout.buildDirectory.dir("cohorts"))
}

tasks.register<Delete>("cleanVersionBuilds") {
	group = "build"
	description = "Deletes generated build outputs under versions without touching collected cohort jars."
	delete(provider {
		layout.projectDirectory.dir("versions").asFile.listFiles()
			?.filter { it.isDirectory }
			?.map { it.resolve("build") }
			.orEmpty()
	})
}

tasks.register("buildCohorts") {
	group = "build"
	description = "Builds and collects Fabric+Quilt, NeoForge, and native Forge jars."
	dependsOn(fabricReleaseAnchors.map { ":${it}-fabric:buildAndCollect" })
	dependsOn(neoForgeReleaseAnchors.map { ":${it}-neoforge:buildAndCollect" })
	dependsOn(forgeVersions.map { ":${it}-forge:buildAndCollect" })
}
