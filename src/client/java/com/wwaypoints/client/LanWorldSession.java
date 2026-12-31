package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.compat.ClientMessageCompat;
import com.wwaypoints.client.mixin.BiomeManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** Pins storage identity for the connection, including while dimensions and screens change. */
public final class LanWorldSession {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static Token token;
	private static LanWorldIdentity.Identity identity;
	private static String folder;
	private static boolean announce;
	private static boolean registryFailed;

	public record Token(Object connection, String identity) { }
	private LanWorldSession() { }

	public static void begin(Minecraft client) {
		clear();
		if (client == null || client.level == null || client.getConnection() == null
			|| client.getSingleplayerServer() != null || client.getCurrentServer() == null) return;
		var server = client.getCurrentServer();
		if (WorldContextResolver.isRealmServer(server)) return;
		//? if >=26.4 || ornithe {
		/*identity = LanWorldIdentity.withoutSeed(server.isLan(), server.name,
			server.motd != null ? server.motd.getString() : null, server.ip);
		*///?} else {
		long seed = ((BiomeManagerAccessor) client.level.getBiomeManager()).wwaypoints$biomeZoomSeed();
		identity = LanWorldIdentity.resolve(server.isLan(), server.name,
			server.motd != null ? server.motd.getString() : null, server.ip, seed);
		//?}
		if (identity == null) return;
		token = new Token(client.getConnection(), identity.key());
		try {
			folder = identity.automatic() ? LanWorldProfileStore.resolve(identity.key())
				: LanWorldProfileStore.selected(identity.key());
		} catch (IOException error) {
			registryFailed = true;
			LOGGER.warn("Could not resolve LAN waypoint profile; retaining address-based storage", error);
		}
		if (folder != null) {
			try {
				LanWorldProfileStore.rememberLabel(folder, identity.label());
			} catch (IOException error) {
				LOGGER.warn("Could not remember LAN world display name", error);
			}
		}
		announce = registryFailed;
	}

	public static void clear() {
		token = null;
		identity = null;
		folder = null;
		announce = false;
		registryFailed = false;
	}

	public static String worldId(Minecraft client) {
		return current(token, client) ? folder : null;
	}

	public static Token token() { return token; }
	public static String label() { return identity != null ? identity.label() : "LAN world"; }

	public static boolean current(Token expected, Minecraft client) {
		return expected != null && expected == token && client != null && client.level != null
			&& client.getConnection() == expected.connection();
	}

	public static void tick(Minecraft client) {
		if (!current(token, client) || client.player == null) return;
		if (announce) {
			announce = false;
			ClientMessageCompat.chat(client, Component.literal(
				"wWaypoints: Could not read LAN world profiles. Using this address's saves; check the log."));
		}
	}

	/** Commit the selection before reloading; stale pickers cannot affect a later connection. */
	public static void select(Token expected, String sourceName) throws IOException {
		Minecraft client = Minecraft.getInstance();
		if (!current(expected, client)) throw new IOException("This world is no longer connected.");
		WaypointsClient.saveWaypoints();
		WaypointStorage.flushPendingSaves();
		if (sourceName == null) LanWorldProfileStore.createSeparate(expected.identity());
		else LanWorldProfileStore.useExisting(expected.identity(), sourceName);
		// Use the normal lifecycle to discard projected/menu caches and retire old sharing callbacks.
		WaypointsClient.handleWorldDisconnect(false);
		WaypointsClient.handleWorldJoin(client);
	}
}
