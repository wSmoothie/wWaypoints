package com.wwaypoints.legacy.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.ChatFormatting;

/**
 * wWaypoints' client-side commands on 1.8.9. The chat hook hands every slash message here first; a message whose first
 * word is one of these commands runs on the client and is not sent to the server.
 */
public final class LegacyClientCommands {
	private static final CommandDispatcher<SharedSuggestionProvider> DISPATCHER = new CommandDispatcher<>();
	private static final SharedSuggestionProvider SOURCE = new SharedSuggestionProvider() {
	};

	private LegacyClientCommands() {
	}

	public static CommandDispatcher<SharedSuggestionProvider> dispatcher() {
		return DISPATCHER;
	}

	/** True when {@code message} ("/coords ...") was a client command and has been handled. */
	public static boolean handle(String message) {
		if (message == null || !message.startsWith("/")) return false;
		String command = message.substring(1);
		String root = command.split(" ", 2)[0];
		if (DISPATCHER.getRoot().getChild(root) == null) return false;
		ParseResults<SharedSuggestionProvider> parse = DISPATCHER.parse(command, SOURCE);
		try {
			DISPATCHER.execute(parse);
		} catch (CommandSyntaxException e) {
			report(Component.literal(e.getMessage()).withStyle(ChatFormatting.RED));
		} catch (RuntimeException e) {
			report(Component.literal("Command failed: " + e.getMessage()).withStyle(ChatFormatting.RED));
		}
		return true;
	}

	private static void report(Component message) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui != null) minecraft.gui.getChat().addMessage(message);
	}
}
