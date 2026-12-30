package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.LegacyText;
import com.wwaypoints.legacy.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires the received-message events for every chat packet, on the client thread, and makes coordinates in chat lines
 * clickable (the newer versions do this in their ChatListener mixin).
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientChatMixin {
	@Inject(method = "handleChatMessage", at = @At("HEAD"))
	private void wwaypoints$received(ChatMessageS2CPacket packet, CallbackInfo ci) {
		if (!net.minecraft.client.Minecraft.getInstance().isOnSameThread()) return;
		ClientReceiveMessageEvents.fire(LegacyText.fromLegacy(packet.getMessage()), packet.getType());
	}

	@ModifyArg(method = "handleChatMessage", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/chat/ChatGui;addMessage(Lnet/minecraft/text/Text;)V"))
	private net.minecraft.text.Text wwaypoints$clickableCoords(net.minecraft.text.Text message) {
		try {
			var original = LegacyText.fromLegacy(message);
			var clickable = com.wwaypoints.WaypointsClient.withClickableCoords(original);
			// only replace the line when coordinates were found, so other servers' text stays exactly as sent
			return clickable == original ? message : LegacyText.toLegacy(clickable);
		} catch (RuntimeException e) {
			return message;
		}
	}
}
