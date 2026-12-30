package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.commands.LegacyClientCommands;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs wWaypoints' client commands from chat instead of sending them to the server. */
@Mixin(LocalClientPlayerEntity.class)
public abstract class LocalPlayerChatMixin {
	@Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$clientCommand(String message, CallbackInfo ci) {
		if (LegacyClientCommands.handle(message)) ci.cancel();
	}
}
