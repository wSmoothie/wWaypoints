package com.wwaypoints.client.mixin;

import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.OptionalDouble;

@Mixin(GuiRenderer.class)
public class GuiRendererItemAlphaMixin {
	private static final String WAYPOINT_ICON_ALPHA_PREFIX = "wwaypoints_icon_alpha:";
	private static volatile GpuSampler ICON_SAMPLER = null;

	private static RenderPipeline premulGuiTexturedPipeline() {
		// Use a direct reference so this works in the remapped (intermediary) distributable jar too.
		return RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;
	}

	private static GpuSampler waypointIconSampler() {
		GpuSampler existing = ICON_SAMPLER;
		if (existing != null) {
			return existing;
		}
		synchronized (GuiRendererItemAlphaMixin.class) {
			existing = ICON_SAMPLER;
			if (existing != null) {
				return existing;
			}
			ICON_SAMPLER = new GlSampler(
				AddressMode.CLAMP_TO_EDGE,
				AddressMode.CLAMP_TO_EDGE,
				FilterMode.LINEAR,
				FilterMode.NEAREST,
				1,
				OptionalDouble.empty()
			);
			return ICON_SAMPLER;
		}
	}

	private static int parseAlphaFromName(String name) {
		if (name == null || !name.startsWith(WAYPOINT_ICON_ALPHA_PREFIX)) {
			return -1;
		}
		String payload = name.substring(WAYPOINT_ICON_ALPHA_PREFIX.length());
		int idx = payload.lastIndexOf(':');
		String alphaText = idx >= 0 ? payload.substring(idx + 1) : payload;
		try {
			return Integer.parseInt(alphaText);
		} catch (Exception ignored) {
			return -1;
		}
	}

	@ModifyArgs(
		method = "submitBlitFromItemAtlas",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/state/gui/BlitRenderState;<init>(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/gui/render/TextureSetup;Lorg/joml/Matrix3x2f;IIIIFFFFILnet/minecraft/client/gui/navigation/ScreenRectangle;Lnet/minecraft/client/gui/navigation/ScreenRectangle;)V"
		)
	)
	private void wwaypoints$applyWaypointIconAlpha(Args args, GuiItemRenderState item, GuiItemAtlas.SlotView slotView) {
		if (item == null) {
			return;
		}
		Object identity = item.itemStackRenderState() != null ? item.itemStackRenderState().getModelIdentity() : null;
		String name = identity != null ? String.valueOf(identity) : null;
		int a = parseAlphaFromName(name);
		if (a < 0) {
			return;
		}
		if (a < 0) a = 0;
		if (a > 255) a = 255;

		Object setupObj = args.get(1);
		if (setupObj instanceof TextureSetup setup) {
			GpuSampler sampler = waypointIconSampler();
			if (sampler != null) {
				args.set(1, new TextureSetup(setup.texure0(), setup.texure1(), setup.texure2(), sampler, setup.sampler1(), setup.sampler2()));
			}
		}

		RenderPipeline premulPipeline = premulGuiTexturedPipeline();
		if (premulPipeline != null) {
			args.set(0, premulPipeline);
			// Premultiply the tint since the pipeline expects premultiplied alpha.
			args.set(11, (a << 24) | (a << 16) | (a << 8) | a);
		} else {
			// Fallback: apply fade by alpha only (do not tint RGB).
			args.set(11, (a << 24) | 0xFFFFFF);
		}
	}
}
