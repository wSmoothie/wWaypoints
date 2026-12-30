package com.wwaypoints.legacy.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Session;

import java.util.UUID;

/** 1.8.9 stand-in for Mojang's {@code User} (1.8.9's session). */
public final class User {
	private final Session session;

	User(Session session) {
		this.session = session;
	}

	public String getName() {
		return session.getUsername();
	}

	/**
	 * The account's UUID. Mojang's is never null; a 1.8.9 session started without one (offline or development) gets the
	 * offline UUID for its name, which is also what 1.8.9's own server gives that player.
	 */
	public UUID getProfileId() {
		String id = session.getUuid();
		if (id != null && !id.isEmpty()) {
			try {
				return id.contains("-") ? UUID.fromString(id)
					: UUID.fromString(id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return UUID.nameUUIDFromBytes(("OfflinePlayer:" + getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	public GameProfile getGameProfile() {
		return session.getProfile();
	}

	public String getAccessToken() {
		return session.getAccessToken();
	}
}
