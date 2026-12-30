package com.wwaypoints.client;

//? if fabric {
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
//?}
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public final class ChatWaypointIntegration {
	public static final String ADD_COMMAND = "wwp_add";
	private static Supplier<ModConfig> configSupplier;
	private static CreateFromCoordinates coordinateOpener;
	private static SupplyDropCreator supplyDropCreator;

	@FunctionalInterface
	public interface CreateFromCoordinates {
		void open(int x, Integer y, int z, boolean yAsHint);
	}

	@FunctionalInterface
	public interface SupplyDropCreator {
		void create(int x, int z);
	}

	private ChatWaypointIntegration() {
	}

	public static void register(Supplier<ModConfig> config, CreateFromCoordinates createFromCoordinates, SupplyDropCreator supplyDropCreator) {
		configSupplier = config;
		coordinateOpener = createFromCoordinates;
		ChatWaypointIntegration.supplyDropCreator = supplyDropCreator;
		//? if fabric {
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receivedAt) ->
			handleIncomingMessage(message, false));
		ClientReceiveMessageEvents.GAME.register(ChatWaypointIntegration::handleIncomingMessage);
		//?}
	}

	/** @return true when the local command was consumed and must not be sent to the server. */
	public static boolean handleOutgoingMessage(String message) {
		String raw = message != null ? message.trim() : "";
		if (raw.startsWith("/")) raw = raw.substring(1);
		if (!raw.startsWith(ADD_COMMAND)) return false;
		if (!ServerFeaturePolicy.allowsMod()) return false;
		ChatCoordinateService.Coordinates coords = ChatCoordinateService.find(raw.substring(ADD_COMMAND.length()).trim());
		if (coords == null || coordinateOpener == null) return false;
		coordinateOpener.open(coords.x(), coords.y(), coords.z(), coords.y() == null);
		return true;
	}

	public static void handleIncomingMessage(Component message, boolean overlayMessage) {
		ModConfig config = configSupplier != null ? configSupplier.get() : null;
		SupplyDropCreator creator = supplyDropCreator;
		if (creator != null) handleIncomingMessage(message, overlayMessage, config, creator);
	}

	public static boolean handleIncomingMessage(Component message, boolean overlayMessage, ModConfig config, SupplyDropCreator supplyDropCreator) {
		if (message == null || overlayMessage) {
			return true;
		}
		String plain = message.getString().trim();
		ChatCoordinateService.Coordinates coords = ChatCoordinateService.find(plain);
		boolean autoSupply = ServerFeaturePolicy.allowsMod()
			&& config != null && config.hopliteEnabled && config.hopliteAutoSupplyDropWaypoints;
		if (autoSupply && coords != null && !plain.isBlank() && plain.toLowerCase(java.util.Locale.ROOT).contains("supply drop")) {
			supplyDropCreator.create(coords.x(), coords.z());
		}
		return true;
	}

	public static Component withClickableCoords(Component message) {
		if (!ServerFeaturePolicy.allowsChatCoordinates()) return message;
		return ChatCoordinateService.withClickableCoordinates(message, ADD_COMMAND);
	}
}
