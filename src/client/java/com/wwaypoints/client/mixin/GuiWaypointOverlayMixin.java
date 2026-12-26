//? if >=26.1 {
/*package com.wwaypoints.client.mixin;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.client.DeltaTracker;
//? if >=26.2 {
/^import net.minecraft.client.gui.Hud;
^///?} else {
import net.minecraft.client.gui.Gui;
//?}
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26.2 {
/^@Mixin(Hud.class)
^///?} else {
@Mixin(Gui.class)
//?}
public class GuiWaypointOverlayMixin {
	@Inject(
		method = "extractRenderState",
		// Forge delegates to ForgeLayeredDraw and returns before the vanilla tail.
		//? if forge {
		/^at = @At("RETURN")
		^///?} else {
		at = @At("TAIL")
		//?}
	)
	//? if >=26.4 {
	/^private void wwaypoints$extractWaypointOverlay(GuiGraphicsExtractor extractor, CallbackInfo ci) {
		DeltaTracker tickDelta = extractor.deltaTracker();
	^///?} else {
	private void wwaypoints$extractWaypointOverlay(GuiGraphicsExtractor extractor, DeltaTracker tickDelta, CallbackInfo ci) {
	//?}
		GuiGraphics graphics = new GuiGraphics(extractor);
		WaypointOverlayLabelRenderer.render(graphics, tickDelta, WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
		com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics);
	}
}
*///?}
