package com.wwaypoints.client.mixin;

import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Gui.class)
public class GuiHiddenPotionEffectsMixin {
	@Redirect(
		method = "extractEffects(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/effect/MobEffectInstance;showIcon()Z")
	)
	private boolean wwaypoints$showHiddenEffectsOnHud(MobEffectInstance instance) {
		if (wWaypointsClient.getConfig().showHiddenPotionEffectsOnHud) {
			return true;
		}
		return instance.showIcon();
	}
}

