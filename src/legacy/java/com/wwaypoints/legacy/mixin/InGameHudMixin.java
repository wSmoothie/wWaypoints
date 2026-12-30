package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.fabric.api.client.rendering.v1.HudRenderCallback;
import com.wwaypoints.legacy.gui.GuiGraphics;
import net.minecraft.client.gui.GameGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fires the HUD render callback after 1.8.9 draws the in-game HUD. */
@Mixin(GameGui.class)
public abstract class InGameHudMixin {
	@Inject(method = "render(F)V", at = @At("TAIL"))
	private void wwaypoints$hud(float tickDelta, CallbackInfo ci) {
		String before = com.wwaypoints.legacy.LegacyDevHooks.glState();
		GuiGraphics graphics = new GuiGraphics(net.minecraft.client.Minecraft.getInstance());
		try {
			HudRenderCallback.EVENT.fire(graphics, tickDelta);
		} finally {
			graphics.finish();
		}
		com.wwaypoints.legacy.LegacyDevHooks.glCompare("HUD", before);
	}
}
