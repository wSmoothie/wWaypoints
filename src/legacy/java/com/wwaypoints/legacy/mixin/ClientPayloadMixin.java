package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Delivers plugin-channel packets on wWaypoints' channels to their receivers. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPayloadMixin {
	@Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$receive(CustomPayloadS2CPacket packet, CallbackInfo ci) {
		if (!net.minecraft.client.Minecraft.getInstance().isOnSameThread()) return;
		if (ClientPlayNetworking.receive(packet.getChannel(), packet.getData())) ci.cancel();
	}
}
