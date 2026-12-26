//? if neoforge {
/*package com.wwaypoints.neoforge;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ChatWaypointIntegration;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//? if <26.1
import net.neoforged.neoforge.client.event.RenderGuiEvent;
//? if >=1.20.5
import net.neoforged.neoforge.client.event.ClientTickEvent;
//? if <1.20.5
//import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
//? if <1.20.4
//import net.neoforged.neoforge.network.NetworkEvent;
//? if <1.20.4
//import net.neoforged.neoforge.network.NetworkRegistry;
//? if >=1.20.4 && <1.20.5
//import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
//? if >=1.20.5
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Native NeoForge event adapter. Common waypoint behavior remains loader-neutral.
public final class WaypointsNeoForgeClientEvents {
	private static boolean registered;

	private WaypointsNeoForgeClientEvents() {
	}

	public static synchronized void register(IEventBus modBus) {
		if (registered) return;
		registered = true;
		modBus.addListener(WaypointsNeoForgeClientEvents::registerKeyBindings);
		//? if >=1.20.5
		modBus.addListener(WaypointsNeoForgeClientEvents::registerPayloadHandler);
		//? if >=1.20.4 && <1.20.5
		//modBus.addListener(WaypointsNeoForgeClientEvents::registerTransitionalPayloadHandler);
		//? if <1.20.4
		//registerLegacyPayloadHandler();
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::clientTick);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::playerJoined);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::playerQuit);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::gameStopping);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::rightClickBlock);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::registerCommands);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::outgoingChat);
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::incomingChat);
		//? if <26.1
		NeoForge.EVENT_BUS.addListener(WaypointsNeoForgeClientEvents::renderHud);
	}

	private static void registerKeyBindings(RegisterKeyMappingsEvent event) {
		WaypointsClient.getAllKeyMappings().forEach(event::register);
	}

	//? if >=1.20.5
	private static void clientTick(ClientTickEvent.Post event) { WaypointsClient.tickClient(Minecraft.getInstance()); }
	//? if <1.20.5
	//private static void clientTick(TickEvent.ClientTickEvent event) { if (event.phase == TickEvent.Phase.END) WaypointsClient.tickClient(Minecraft.getInstance()); }

	private static void playerJoined(ClientPlayerNetworkEvent.LoggingIn event) {
		WaypointsClient.handleWorldJoin(Minecraft.getInstance());
	}

	private static void playerQuit(ClientPlayerNetworkEvent.LoggingOut event) {
		WaypointsClient.handleWorldDisconnect();
	}

	private static void gameStopping(GameShuttingDownEvent event) {
		WaypointsClient.stopClient();
	}

	private static void rightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (!event.getLevel().isClientSide()) return;
		try {
			WaypointsClient.handleAutoPickUse(event.getEntity(), new BlockHitResult(
				net.minecraft.world.phys.Vec3.atCenterOf(event.getPos()), event.getFace(), event.getPos(), false));
		} catch (Throwable ignored) {
		}
	}

	private static void registerCommands(RegisterClientCommandsEvent event) {
		WaypointsClient.registerNativeCommands(event.getDispatcher());
	}

	private static void outgoingChat(ClientChatEvent event) {
		if (ChatWaypointIntegration.handleOutgoingMessage(event.getMessage())) event.setCanceled(true);
	}

	private static void incomingChat(ClientChatReceivedEvent event) {
		boolean overlay = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
		ChatWaypointIntegration.handleIncomingMessage(event.getMessage(), overlay);
	}

	//? if <26.1
	private static void renderHud(RenderGuiEvent.Post event) { WaypointOverlayLabelRenderer.render(event.getGuiGraphics(), event.getPartialTick(), WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig()); com.wwaypoints.client.addon.HotbarNoticeRenderer.render(event.getGuiGraphics()); }

	//? if >=1.20.5
	private static void registerPayloadHandler(RegisterPayloadHandlersEvent event) { event.registrar(Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION)).optional().playToClient(WaypointsPolicyPayload.TYPE, WaypointsPolicyPayload.CODEC, (payload, context) -> WaypointsClient.acceptServerPolicy(payload)); }
	//? if >=1.20.4 && <1.20.5
	//private static void registerTransitionalPayloadHandler(RegisterPayloadHandlerEvent event) { event.registrar("wwaypoints").optional().play(WaypointsPolicyPayload.CHANNEL, WaypointsPolicyPayload::decode, handlers -> handlers.client((payload, context) -> context.workHandler().submitAsync(() -> WaypointsClient.acceptServerPolicy(payload)))); }
	//? if <1.20.4
	//private static void registerLegacyPayloadHandler() { var channel = NetworkRegistry.newEventChannel(WaypointsPolicyPayload.CHANNEL, () -> Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION), NetworkRegistry.acceptMissingOr(Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION)), NetworkRegistry.acceptMissingOr(Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION))); channel.addListener((NetworkEvent.ServerCustomPayloadEvent event) -> { WaypointsPolicyPayload payload = WaypointsPolicyPayload.decode(event.getPayload()); event.getSource().enqueueWork(() -> WaypointsClient.acceptServerPolicy(payload)); event.getSource().setPacketHandled(true); }); }
}
*///?}
