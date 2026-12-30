package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.network.chat.Component;
import net.minecraft.client.gui.GameGui;

/** 1.8.9 stand-in for Mojang's in-game {@code Gui}: chat and the action-bar message. */
public final class Gui {
	private final GameGui gui;
	private final ChatComponent chat;

	Gui(GameGui gui) {
		this.gui = gui;
		this.chat = new ChatComponent(gui);
	}

	public ChatComponent getChat() {
		return chat;
	}

	public void setOverlayMessage(Component message, boolean animate) {
		gui.setOverlayMessage(message.toLegacyString(), animate);
	}

	/** Mojang's {@code ChatComponent}: adding lines to chat. */
	public static final class ChatComponent {
		private final GameGui gui;

		ChatComponent(GameGui gui) {
			this.gui = gui;
		}

		public void addMessage(Component message) {
			gui.getChat().addMessage(LegacyText.toLegacy(message));
		}

		public void addRecentChat(String message) {
			gui.getChat().addRecentMessage(message);
		}
	}
}
