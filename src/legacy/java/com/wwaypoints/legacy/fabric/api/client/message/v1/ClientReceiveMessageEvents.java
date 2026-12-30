package com.wwaypoints.legacy.fabric.api.client.message.v1;

import com.wwaypoints.legacy.network.chat.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stand-in for Fabric API's received-message events on Ornithe. 1.8.9 has no signed chat: player chat (type 0) fires
 * CHAT, system and action-bar messages fire GAME. The 1.8.9 chat-packet mixin fires them.
 */
public final class ClientReceiveMessageEvents {
	private static final List<Chat> CHATS = new CopyOnWriteArrayList<>();
	private static final List<Game> GAMES = new CopyOnWriteArrayList<>();

	public static final Registrar<Chat> CHAT = CHATS::add;
	public static final Registrar<Game> GAME = GAMES::add;

	private ClientReceiveMessageEvents() {
	}

	public static void fire(Component message, byte type) {
		if (type == 0) {
			for (Chat listener : CHATS) listener.onReceiveChatMessage(message, null, null, null, java.time.Instant.now());
		} else {
			boolean overlay = type == 2;
			for (Game listener : GAMES) listener.onReceiveGameMessage(message, overlay);
		}
	}

	@FunctionalInterface
	public interface Registrar<T> {
		void register(T listener);
	}

	@FunctionalInterface
	public interface Chat {
		void onReceiveChatMessage(Component message, Object signedMessage, Object sender, Object params, java.time.Instant receivedAt);
	}

	@FunctionalInterface
	public interface Game {
		void onReceiveGameMessage(Component message, boolean overlay);
	}
}
