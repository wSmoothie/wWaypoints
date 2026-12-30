package com.wwaypoints.client;

import com.wwaypoints.client.compat.ChatCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ChatCoordinateServiceTest {
	@BeforeAll
	static void prepareHoverEvents() {
		// The shared hover-event initializer loads item stack codecs on these versions.
		//? if >=1.20.3 && <1.21.5 && !(forge && >=1.21) {
		/*net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		*///?}
	}

	@Test
	void parsesSupportedCoordinateForms() {
		assertCoordinates("10 20 30", 10, 20, 30);
		assertCoordinates("x: -10 y=64 z: 30", -10, 64, 30);
		assertCoordinates("<player> 10, 20, 30", 10, 20, 30);
		assertCoordinates("<player> 10,20,30", 10, 20, 30);
		assertCoordinates("<player> 10, 123,456", 10, 123, 456);
		assertCoordinates("100,200,300", 100, 200, 300);
		assertCoordinates("meet at (100,200,300)", 100, 200, 300);
		assertCoordinates("meet at -10 / 30", -10, null, 30);
	}

	@Test
	void rejectsInvalidAndOverflowingCoordinates() {
		assertNull(ChatCoordinateService.find(null));
		assertNull(ChatCoordinateService.find("no coordinates here"));
		assertNull(ChatCoordinateService.find("2147483648 64 0"));
	}

	@Test
	void leavesGroupedChocolateAmountsAndTheirFormattingUntouched() {
		Component message = Component.literal("\u00a77\u00a7lDUPLICATE RABBIT! \u00a76+11,838,435 Chocolate");
		assertSame(message, ChatCoordinateService.withClickableCoordinates(message, "wwp_add"));
		assertNull(ChatCoordinateService.find("Collected 1,234 Chocolate"));
		assertNull(ChatCoordinateService.find("Collected 1,234,567,890 Chocolate"));
		assertNull(ChatCoordinateService.find("Collected 2 1,234,567 Chocolate"));
		assertCoordinates("Collected +11,838,435 Chocolate. Meet at 10,20,30", 10, 20, 30);
		assertCoordinates("Totals: 1,234,567,890 10,20,30", 10, 20, 30);
		assertCoordinates("Collected 1,234 Chocolate. Meet at -10 / 30", -10, null, 30);
	}

	@Test
	//? if forge && >=1.21 && <1.21.5
	//@org.junit.jupiter.api.Disabled("This Forge JUnit launch cannot bootstrap native hover events without FML")
	void decoratesOnlyVisibleCoordinateCharactersAndPreservesExistingStylesAndEvents() {
		var existingClick = ChatCompat.runCommand("/existing");
		var existingHover = ChatCompat.showText(Component.literal("Existing tooltip"));
		Style existingStyle = Style.EMPTY.withColor(ChatFormatting.GREEN)
			.withClickEvent(existingClick).withHoverEvent(existingHover);
		// 1.8.9's style stand-in has no insertion text
		//? if !ornithe
		existingStyle = existingStyle.withInsertion("existing");
		Component message = Component.empty()
			.append(Component.literal("  \u00a76\u00a7lMeet at -10 \u00a7b64 "))
			.append(Component.literal("30").withStyle(existingStyle))
			.append(Component.literal(" now").withStyle(ChatFormatting.GRAY));

		Component decorated = ChatCoordinateService.withClickableCoordinates(message, "wwp_add");
		String visibleText = StringDecomposer.getPlainText(message);
		assertEquals(visibleText, StringDecomposer.getPlainText(decorated));
		List<Style> originalStyles = visibleStyles(message);
		List<Style> actualStyles = visibleStyles(decorated);
		int linkedStart = visibleText.indexOf("-10");
		int linkedEnd = visibleText.indexOf("30");
		var waypointClick = ChatCompat.runCommand("/wwp_add -10 64 30");
		var waypointHover = ChatCompat.showText(Component.literal("Click to create a waypoint (opens menu)"));
		for (int i = 0; i < visibleText.length(); i++) {
			Style expected = originalStyles.get(i);
			if (i >= linkedStart && i < linkedEnd) {
				expected = expected.withClickEvent(waypointClick).withHoverEvent(waypointHover);
			}
			assertEquals(expected, actualStyles.get(i), "Style at index " + i);
		}
	}

	@Test
	//? if forge && >=1.21 && <1.21.5
	//@org.junit.jupiter.api.Disabled("This Forge JUnit launch cannot bootstrap native hover events without FML")
	void leavesLeadingAndTrailingSpacesOutsideStandaloneCoordinateLink() {
		Component message = Component.literal("  10 20 30  ");
		Component decorated = ChatCoordinateService.withClickableCoordinates(message, "wwp_add");
		List<Style> styles = visibleStyles(decorated);
		var click = ChatCompat.runCommand("/wwp_add 10 20 30");
		for (int i = 0; i < styles.size(); i++) {
			assertEquals(i >= 2 && i < 10 ? click : null, styles.get(i).getClickEvent());
		}
	}

	private static List<Style> visibleStyles(Component message) {
		List<Style> styles = new ArrayList<>();
		StringDecomposer.iterateFormatted(message, Style.EMPTY, (index, style, codePoint) -> {
			styles.add(style);
			return true;
		});
		return styles;
	}

	private static void assertCoordinates(String input, int x, Integer y, int z) {
		ChatCoordinateService.Coordinates coordinates = ChatCoordinateService.find(input);
		assertEquals(x, coordinates.x());
		assertEquals(y, coordinates.y());
		assertEquals(z, coordinates.z());
	}

	@Test
	void neverTakesWholeNumbersOutOfDecimalCoordinates() {
		for (String text : List.of("(12.5, 64, -30)", "12.55 -64 30", "12 64.5 -30", "12, 64, -30.5", "12.5 -30",
			"-12 30.25", "12.5 64.0 -30.5",
			".5, 64, -30", "(-.5, 64, -30)", "(12.1234567890123, 64, -30)", "12.1234567890123   ,   64 -30",
			"x: -12.5 y: 64 z: -30", "x: 12 y: 64.5 z: -30", "x=12 z=-30.5", "x: .5 y: 64 z: -30")) {
			assertNull(ChatCoordinateService.find(text), text);
		}
		assertCoordinates("Meet at 10, 20, 30.", 10, 20, 30);
		assertCoordinates("Meet at -10 / 30.", -10, null, 30);
		assertCoordinates("On 1.21 meet at 10 20 30", 10, 20, 30);
		assertCoordinates("On 1.21.11 meet at 10 20 30", 10, 20, 30);
		assertCoordinates("Meet at...10 20 30", 10, 20, 30);
		assertCoordinates("10 20 30 1.5 blocks away", 10, 20, 30);
		assertCoordinates("Base x: -10 y: 64 z: 30.", -10, 64, 30);
		assertCoordinates("Base x: -10 z: 30. Bring 2.5 stacks", -10, null, 30);
		assertCoordinates("Paid 1.5\n10 20 30", 10, 20, 30);
	}
}
