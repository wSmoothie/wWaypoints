//? if forge && =1.21 {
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

// Forge 51 has neither the old RenderGuiEvent nor the later layered HUD event.
@Mixin(Gui.class)
public final class ForgeGuiOverlayMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void wwaypoints$renderOverlay(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		WaypointOverlayLabelRenderer.render(graphics, delta,
			WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
		com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics);
	}
}
*///?}
