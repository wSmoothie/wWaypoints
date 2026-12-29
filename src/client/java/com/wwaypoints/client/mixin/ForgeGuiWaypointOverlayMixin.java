//? if forge && (>=1.21.6 && <=1.21.7) {
/*package com.wwaypoints.client.mixin;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Forge omitted its layered-HUD event while adapting the extracted GUI pipeline.
@Mixin(Gui.class)
public final class ForgeGuiWaypointOverlayMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void wwaypoints$renderOverlay(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		WaypointOverlayLabelRenderer.render(graphics, delta,
			WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
		com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics);
	}
}
*///?}
