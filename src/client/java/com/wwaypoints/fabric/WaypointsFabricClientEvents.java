//? if fabric {
package com.wwaypoints.fabric;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
//? if >=1.20.5
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
//? if <26.1
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;

// Native Fabric API lifecycle and rendering adapter, also consumed through Quilt's Fabric compatibility layer.
public final class WaypointsFabricClientEvents {
	private static boolean registered;

	private WaypointsFabricClientEvents() {
	}

	public static synchronized void register() {
		if (registered) return;
		registered = true;
		registerPolicyReceiver();
		ClientTickEvents.END_CLIENT_TICK.register(WaypointsClient::tickClient);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> WaypointsClient.handleWorldJoin(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> WaypointsClient.handleWorldDisconnect());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> WaypointsClient.stopClient());
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			try {
				WaypointsClient.handleAutoPickUse(player, hitResult);
			} catch (Throwable ignored) {
			}
			return InteractionResult.PASS;
		});
		//? if <26.1
		registerHud();
	}

	//? if >=1.21 && <26.1
	private static void registerHud() { HudRenderCallback.EVENT.register((graphics, tickDelta) -> { WaypointOverlayLabelRenderer.render(graphics, tickDelta, WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig()); com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics); }); }
	//? if <1.21
	//private static void registerHud() { HudRenderCallback.EVENT.register((graphics, partialTick) -> { WaypointOverlayLabelRenderer.render(graphics, partialTick, WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig()); com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics); }); }

	//? if >=1.20.5 && <26.1
	private static void registerPolicyReceiver() { PayloadTypeRegistry.playS2C().register(WaypointsPolicyPayload.TYPE, WaypointsPolicyPayload.CODEC); ClientPlayNetworking.registerGlobalReceiver(WaypointsPolicyPayload.TYPE, (payload, context) -> WaypointsClient.acceptServerPolicy(payload)); }
	//? if >=26.1
	//private static void registerPolicyReceiver() { PayloadTypeRegistry.clientboundPlay().register(WaypointsPolicyPayload.TYPE, WaypointsPolicyPayload.CODEC); ClientPlayNetworking.registerGlobalReceiver(WaypointsPolicyPayload.TYPE, (payload, context) -> WaypointsClient.acceptServerPolicy(payload)); }
	//? if <1.20.5
	//private static void registerPolicyReceiver() { ClientPlayNetworking.registerGlobalReceiver(WaypointsPolicyPayload.CHANNEL, (client, handler, buffer, responseSender) -> { WaypointsPolicyPayload payload = WaypointsPolicyPayload.decode(buffer); client.execute(() -> WaypointsClient.acceptServerPolicy(payload)); }); }
}
//?}
