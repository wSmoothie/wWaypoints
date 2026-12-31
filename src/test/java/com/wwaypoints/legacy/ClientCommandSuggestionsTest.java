package com.wwaypoints.legacy;

//? if ornithe {
/*import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.wwaypoints.legacy.commands.LegacyClientCommands;
import com.wwaypoints.legacy.commands.SharedSuggestionProvider;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// What Tab fills in for wWaypoints' own commands.
class ClientCommandSuggestionsTest {
	@Test
	void ownCommandsAndArgumentsAreSuggested() {
		LegacyClientCommands.dispatcher().register(LiteralArgumentBuilder.<SharedSuggestionProvider>literal("wwp_test")
			.then(LiteralArgumentBuilder.literal("autopick")));
		assertEquals(List.of("/wwp_test"), LegacyClientCommands.nameSuggestions("/wwp_te"));
		assertEquals(List.of("autopick"), LegacyClientCommands.argumentSuggestions("/wwp_test au"));
		assertNull(LegacyClientCommands.argumentSuggestions("/gamemode c"));
		assertNull(LegacyClientCommands.argumentSuggestions("hello there"));
		assertEquals(List.of(), LegacyClientCommands.nameSuggestions("hello"));
	}
}
*///?}
