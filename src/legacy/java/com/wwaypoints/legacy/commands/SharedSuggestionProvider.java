package com.wwaypoints.legacy.commands;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** 1.8.9 stand-in for Mojang's {@code SharedSuggestionProvider}: the command source type, and its suggestion helper. */
public interface SharedSuggestionProvider {
	/** Suggests each of {@code candidates} that starts with what has been typed, ignoring case. */
	static CompletableFuture<Suggestions> suggest(Iterable<String> candidates, SuggestionsBuilder builder) {
		String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
		for (String candidate : candidates) {
			if (candidate.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(candidate);
		}
		return builder.buildFuture();
	}
}
