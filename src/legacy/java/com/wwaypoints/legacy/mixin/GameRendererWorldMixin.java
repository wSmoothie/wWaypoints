package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.Camera;
import com.wwaypoints.legacy.fabric.api.client.rendering.v1.WorldRenderContext;
import com.wwaypoints.legacy.fabric.api.client.rendering.v1.WorldRenderEvents;
import com.wwaypoints.legacy.vertex.MultiBufferSource;
import com.wwaypoints.legacy.vertex.PoseStack;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.block.BlockLayer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.texture.TextureAtlas;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fires the world render events on 1.8.9: after the world (translucent terrain and clouds included) but before the
 * hand, which resets the GL matrices, and before the block outline.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererWorldMixin {
	@Inject(method = "render(IFJ)V", at = @At(value = "INVOKE_STRING",
		target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
	private void wwaypoints$afterWorld(int pass, float tickDelta, long nanoTime, CallbackInfo ci) {
		// 1.8.9's modelview ends at the feet; shared code draws relative to the camera (the eye, or the pulled-back
		// third-person view), like Mojang's
		Camera camera = Camera.current();
		com.wwaypoints.legacy.world.phys.Vec3 offset = camera.originOffset();
		GlStateManager.pushMatrix();
		GlStateManager.translated(offset.x, offset.y, offset.z);
		try {
			MultiBufferSource.BufferSource.beforeDepthTested(() -> wwaypoints$waterDepth(pass, tickDelta, offset));
			WorldRenderEvents.fireLast(context(tickDelta));
		} finally {
			MultiBufferSource.BufferSource.beforeDepthTested(null);
			GlStateManager.popMatrix();
		}
	}

	/** F1 stops 1.8.9 from drawing any HUD, while newer versions still draw waypoint labels. */
	@Inject(method = "render(FJ)V", at = @At(value = "INVOKE_STRING",
		target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=gui", shift = At.Shift.AFTER))
	private void wwaypoints$labelsWithHiddenHud(float tickDelta, long startTime, CallbackInfo ci) {
		var minecraft = net.minecraft.client.Minecraft.getInstance();
		if (!minecraft.options.hideGui || minecraft.screen != null) return;
		((GameRenderer) (Object) this).setupGuiState();
		com.wwaypoints.legacy.fabric.api.client.rendering.v1.HudRenderCallback.draw(tickDelta);
	}

	@Inject(method = "shouldRenderBlockOutline", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$blockOutline(CallbackInfoReturnable<Boolean> cir) {
		// no context: the shared listener only answers yes or no, and this runs every frame
		if (!WorldRenderEvents.fireBeforeBlockOutline(null, net.minecraft.client.Minecraft.getInstance().crosshairTarget)) {
			cir.setReturnValue(false);
		}
	}

	/**
	 * Newer versions keep the depth of water, ice and stained glass, so an outline behind them is hidden. 1.8.9 only keeps
	 * their colour; this adds their depth without drawing them again.
	 */
	@Unique
	private static void wwaypoints$waterDepth(int pass, float tickDelta, com.wwaypoints.legacy.world.phys.Vec3 offset) {
		var minecraft = net.minecraft.client.Minecraft.getInstance();
		if (minecraft.options.anaglyph) return; // draws each eye under its own colour mask
		GlStateManager.pushMatrix();
		GlStateManager.translated(-offset.x, -offset.y, -offset.z);
		GlStateManager.colorMask(false, false, false, false);
		GlStateManager.depthMask(true);
		GlStateManager.enableDepthTest();
		GlStateManager.disableAlphaTest();
		minecraft.getTextureManager().bind(TextureAtlas.BLOCKS_LOCATION);
		minecraft.worldRenderer.render(BlockLayer.TRANSLUCENT, tickDelta, pass, minecraft.getCamera());
		GlStateManager.enableAlphaTest();
		GlStateManager.colorMask(true, true, true, true);
		GlStateManager.popMatrix();
	}

	private static WorldRenderContext context(float tickDelta) {
		PoseStack poses = new PoseStack();
		MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(null);
		Camera camera = Camera.current();
		return new WorldRenderContext() {
			@Override
			public PoseStack matrixStack() {
				return poses;
			}

			@Override
			public MultiBufferSource consumers() {
				return buffers;
			}

			@Override
			public Camera camera() {
				return camera;
			}

			@Override
			public float tickDelta() {
				return tickDelta;
			}
		};
	}
}
