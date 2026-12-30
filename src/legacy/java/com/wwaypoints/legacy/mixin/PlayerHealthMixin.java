package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.LegacyDeathTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.PlayerHealthS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class PlayerHealthMixin {
	@Inject(method = "handlePlayerHealth", at = @At("TAIL"))
	private void wwaypoints$noteDeath(PlayerHealthS2CPacket packet, CallbackInfo ci) {
		LegacyDeathTracker.tick(Minecraft.getInstance(), com.wwaypoints.legacy.client.Minecraft.getInstance().level);
	}
}
