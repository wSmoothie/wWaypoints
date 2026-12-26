//? if forge && <1.21.6 {
/*package com.wwaypoints.forge;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ChatWaypointIntegration;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.client.Minecraft;
//? if >=1.20.5
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;
//? if >=1.20.5 && !=1.21
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
//? if <1.20.5
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
//? if >=1.20.5
import net.minecraft.network.protocol.PacketFlow;
//? if >=1.20.2
import net.minecraftforge.network.ChannelBuilder;
//? if >=1.20.5
import net.minecraftforge.network.NetworkProtocol;
//? if >=1.20.2 && <1.20.5
import net.minecraftforge.event.network.CustomPayloadEvent;
//? if <1.20.2
import net.minecraftforge.network.NetworkEvent;
//? if <1.20.2
import net.minecraftforge.network.NetworkRegistry;

// Native Forge event adapter for the classic Forge event bus.
final class WaypointsForgeClientEvents {
	private static boolean registered;

	private WaypointsForgeClientEvents() {
	}

	public static synchronized void register(IEventBus modBus) {
		if (registered) return;
		registered = true;
		modBus.addListener(WaypointsForgeClientEvents::registerKeyBindings);
		//? if >=1.20.5 && !=1.21
		modBus.addListener(WaypointsForgeClientEvents::addHudLayer);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::clientTick);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::playerJoined);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::playerQuit);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::gameStopping);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::rightClickBlock);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::registerCommands);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::outgoingChat);
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::incomingChat);
		//? if <1.20.5
		MinecraftForge.EVENT_BUS.addListener(WaypointsForgeClientEvents::renderHud);
		registerPolicyReceiver();
	}

	private static void registerKeyBindings(RegisterKeyMappingsEvent event) {
		WaypointsClient.getAllKeyMappings().forEach(event::register);
	}

	private static void clientTick(TickEvent.ClientTickEvent event) {
		if (event.phase == TickEvent.Phase.END) WaypointsClient.tickClient(Minecraft.getInstance());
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

	private static void outgoingChat(ClientChatEvent event) {
		if (ChatWaypointIntegration.handleOutgoingMessage(event.getMessage())) event.setCanceled(true);
	}

	private static void incomingChat(ClientChatReceivedEvent event) {
		boolean overlay = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
		ChatWaypointIntegration.handleIncomingMessage(event.getMessage(), overlay);
	}

	//? if >=1.20.5 {
	/^private static void registerPolicyReceiver() {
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
	^///?} else if >=1.20.2 {
	/^private static void registerPolicyReceiver() {
		ChannelBuilder.named(WaypointsPolicyPayload.CHANNEL)
			.networkProtocolVersion(WaypointsPolicyPayload.PROTOCOL_VERSION)
			.optional()
			.eventNetworkChannel()
			.addListener((CustomPayloadEvent event) -> {
				CustomPayloadEvent.Context context = event.getSource();
				if (!context.isClientSide()) return;
				WaypointsPolicyPayload payload = WaypointsPolicyPayload.decode(event.getPayload());
				context.enqueueWork(() -> WaypointsClient.acceptServerPolicy(payload));
				context.setPacketHandled(true);
			});
	}
	^///?} else {
	private static void registerPolicyReceiver() {
		var channel = NetworkRegistry.newEventChannel(
			WaypointsPolicyPayload.CHANNEL,
			() -> Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION),
			NetworkRegistry.acceptMissingOr(Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION)),
			NetworkRegistry.acceptMissingOr(Integer.toString(WaypointsPolicyPayload.PROTOCOL_VERSION))
		);
		channel.addListener((NetworkEvent.ServerCustomPayloadEvent event) -> {
			WaypointsPolicyPayload payload = WaypointsPolicyPayload.decode(event.getPayload());
			NetworkEvent.Context context = event.getSource().get();
			context.enqueueWork(() -> WaypointsClient.acceptServerPolicy(payload));
			context.setPacketHandled(true);
		});
	}
	//?}

	//? if <1.20.5 {
	/^private static void renderHud(RenderGuiEvent.Post event) {
		WaypointOverlayLabelRenderer.render(event.getGuiGraphics(), event.getPartialTick(), WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
		com.wwaypoints.client.addon.HotbarNoticeRenderer.render(event.getGuiGraphics());
	}
	^///?} else if !=1.21 {
	private static void addHudLayer(AddGuiOverlayLayersEvent event) {
		event.getLayeredDraw().add(
			Identifier.fromNamespaceAndPath("wwaypoints", "waypoint_overlay"),
			(graphics, delta) -> {
				WaypointOverlayLabelRenderer.render(graphics, delta, WaypointsClient.getRenderWaypointManager(), WaypointsClient.getConfig());
				com.wwaypoints.client.addon.HotbarNoticeRenderer.render(graphics);
			}
		);
	}
	//?}
}
*///?}
