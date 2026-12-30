package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.client.ServerData;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen;
import net.minecraft.client.options.ServerListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.8.9 forgets the address when it joins without a server list entry, which would mix those servers' waypoints. */
@Mixin(ConnectScreen.class)
public class ConnectScreenMixin {
	@Inject(method = "<init>(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/options/ServerListEntry;)V", at = @At("RETURN"))
	private void wwaypoints$joinFromList(Screen parent, net.minecraft.client.Minecraft minecraft, ServerListEntry entry, CallbackInfo ci) {
		Minecraft.setDirectServer(null);
	}

	@Inject(method = "<init>(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/Minecraft;Ljava/lang/String;I)V", at = @At("RETURN"))
	private void wwaypoints$joinByAddress(Screen parent, net.minecraft.client.Minecraft minecraft, String address, int port, CallbackInfo ci) {
		Minecraft.setDirectServer(ServerData.direct(address, port));
	}
}
