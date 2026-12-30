package com.wwaypoints.client;

//? if !ornithe
import com.mojang.realmsclient.dto.RealmsServer;
import net.minecraft.client.multiplayer.ServerData;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Remembers which Realm a connection belongs to, because its server entry only has the name. */
public final class RealmConnectionContext {
	private record Connection(long id, String name, String address) { }

	/** Names by Realm ID, from the Realm lists received since the game started. */
	private static final Map<Long, String> KNOWN_REALMS = new ConcurrentHashMap<>();
	private static volatile Connection connection;

	private RealmConnectionContext() { }

	//? if !ornithe {
	public static void rememberConnection(RealmsServer realm, ServerData server) {
		if (realm != null && server != null) connection = new Connection(realm.id, server.name, server.ip);
	}

	public static void rememberRealms(List<RealmsServer> realms) {
		if (realms == null) return;
		for (RealmsServer realm : realms) {
			if (realm != null && realm.name != null) KNOWN_REALMS.put(realm.id, realm.name);
		}
	}
	//?}

	public static void clear() {
		connection = null;
	}

	static void resetForTests() {
		clear();
		KNOWN_REALMS.clear();
	}

	/** The Realm's ID, or null if this connection was not made by the remembered Realm. */
	static String idFor(ServerData server) {
		Connection current = connection;
		if (current == null || !WorldContextResolver.isRealmServer(server)
			|| !java.util.Objects.equals(current.name(), server.name)
			|| !java.util.Objects.equals(current.address(), server.ip)) return null;
		return Long.toString(current.id());
	}

	/** IDs of the player's other Realms whose waypoints belong in the same folder. */
	static List<String> othersSharing(String storageName, String id) {
		return KNOWN_REALMS.entrySet().stream()
			.filter(realm -> !realm.getKey().toString().equals(id))
			.filter(realm -> WaypointSaveSeparation.sameFolder(ModPaths.WorldKind.REALM, storageName, realm.getValue()))
			.map(realm -> realm.getKey().toString()).toList();
	}
}
