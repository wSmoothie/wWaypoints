package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.commands.LegacyClientCommands;
import net.minecraft.client.gui.screen.game.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 1.8.9 asks only the server what Tab should fill in, and the server doesn't know wWaypoints' own commands. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenSuggestionsMixin {
	@Shadow
	private List<String> messageHistory;

	@Unique
	private String wwaypoints$asked = "";

	@Inject(method = "goThroughHistory(Ljava/lang/String;Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$ownArguments(String text, String word, CallbackInfo ci) {
		wwaypoints$asked = text;
		List<String> own = LegacyClientCommands.argumentSuggestions(text);
		if (own == null) return;
		// The caller fills in from this list as soon as this returns
		messageHistory.addAll(own);
		ci.cancel();
	}

	@ModifyVariable(method = "setMessageHistory", at = @At("HEAD"), argsOnly = true)
	private String[] wwaypoints$ownCommands(String[] fromServer) {
		List<String> own = LegacyClientCommands.nameSuggestions(wwaypoints$asked);
		if (own.isEmpty()) return fromServer;
		Set<String> all = new LinkedHashSet<>(List.of(fromServer));
		all.addAll(own);
		return all.toArray(new String[0]);
	}
}
