//? if forge && >=1.21.6 {
/*package com.wwaypoints.forge;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ChatWaypointIntegration;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.21.8
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkProtocol;

// Native Forge adapter for the typed static event buses introduced by modern Forge.
final class WaypointsForgeClientEvents {
	private static boolean registered;

	private WaypointsForgeClientEvents() {
	}

	public static synchronized void register(FMLJavaModLoadingContext context) {
		if (registered) return;
		registered = true;
		//? if <1.21.9 {
		/^RegisterKeyMappingsEvent.getBus(context.getModBusGroup()).addListener(WaypointsForgeClientEvents::registerKeyBindings);
		^///?} else {
		RegisterKeyMappingsEvent.BUS.addListener(WaypointsForgeClientEvents::registerKeyBindings);
		//?}
		TickEvent.ClientTickEvent.Post.BUS.addListener(WaypointsForgeClientEvents::clientTick);
		ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(WaypointsForgeClientEvents::playerJoined);
		ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(WaypointsForgeClientEvents::playerQuit);
		GameShuttingDownEvent.BUS.addListener(WaypointsForgeClientEvents::gameStopping);
		PlayerInteractEvent.RightClickBlock.BUS.addListener(WaypointsForgeClientEvents::rightClickBlock);
		RegisterClientCommandsEvent.BUS.addListener(WaypointsForgeClientEvents::registerCommands);
		ClientChatEvent.BUS.addListener(WaypointsForgeClientEvents::outgoingChat);
		ClientChatReceivedEvent.BUS.addListener(WaypointsForgeClientEvents::incomingChat);
		//? if >=1.21.8 && <26.1 {
		//? if <1.21.9 {
		/^AddGuiOverlayLayersEvent.getBus(context.getModBusGroup()).addListener(WaypointsForgeClientEvents::addHudLayer);
		^///?} else {
		AddGuiOverlayLayersEvent.BUS.addListener(WaypointsForgeClientEvents::addHudLayer);
		//?}
		//?}
		registerPolicyReceiver();
	}

	private static void registerKeyBindings(RegisterKeyMappingsEvent event) {
		WaypointsClient.getAllKeyMappings().forEach(event::register);
	}

	private static void clientTick(TickEvent.ClientTickEvent.Post event) {
		WaypointsClient.tickClient(Minecraft.getInstance());
	}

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

	private static boolean outgoingChat(ClientChatEvent event) {
		return ChatWaypointIntegration.handleOutgoingMessage(event.getMessage());
	}

	private static void incomingChat(ClientChatReceivedEvent event) {
		//? if <26.1 {
		boolean overlay = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
		//?} else
		//boolean overlay = false;
		ChatWaypointIntegration.handleIncomingMessage(event.getMessage(), overlay);
	}

	private static void registerPolicyReceiver() {
		ChannelBuilder.named(WaypointsPolicyPayload.CHANNEL)
			.networkProtocolVersion(WaypointsPolicyPayload.PROTOCOL_VERSION)
			.optional()
			.payloadChannel()
			.protocol(NetworkProtocol.PLAY)
			.flow(PacketFlow.CLIENTBOUND)
			.add(WaypointsPolicyPayload.TYPE, WaypointsPolicyPayload.CODEC,
				(payload, context) -> context.enqueueWork(() -> WaypointsClient.acceptServerPolicy(payload)))
			.build();
	}

	//? if >=1.21.8 && <26.1 {
	/^private static void addHudLayer(AddGuiOverlayLayersEvent event) {
		event.getLayeredDraw().add(
			Identifier.fromNamespaceAndPath("wwaypoints", "waypoint_overlay"),
			(graphics, delta) -> {
				WaypointOverlayLabelRenderer.render(graphics, delta, WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
				com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics);
			}
		);
	}
	^///?}
}
*///?}
