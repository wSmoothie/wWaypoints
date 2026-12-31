package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A proxy that moves the player to another server logs in again on the same connection. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientLoginMixin {
	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void wwaypoints$anotherServer(CallbackInfo ci) {
		ClientPlayConnectionEvents.loggedIn((ClientPlayNetworkHandler) (Object) this, Minecraft.getInstance());
	}
}
