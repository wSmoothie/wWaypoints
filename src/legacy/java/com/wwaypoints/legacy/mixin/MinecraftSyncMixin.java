package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.LegacyClientEvents;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the Mojang-shaped {@code Minecraft} facade current each frame; OSL has no frame event. */
@Mixin(Minecraft.class)
public abstract class MinecraftSyncMixin {
	@Inject(method = "runGame", at = @At("HEAD"))
	private void wwaypoints$startFrame(CallbackInfo ci) {
		LegacyClientEvents.startFrame();
	}
}
