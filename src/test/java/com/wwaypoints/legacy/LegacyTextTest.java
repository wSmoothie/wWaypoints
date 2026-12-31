package com.wwaypoints.legacy;

//? if ornithe {
/*import com.wwaypoints.legacy.client.LegacyText;
import com.wwaypoints.legacy.network.chat.ClickEvent;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.HoverEvent;
import com.wwaypoints.legacy.network.chat.Style;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 1.8.9 chat text to the shared Component and back, run by run.
class LegacyTextTest {
	private static List<Text> parts(Text text) {
		List<Text> out = new ArrayList<>();
		for (Text part : text) if (!part.getContent().isEmpty()) out.add(part);
		return out;
	}

	@Test
	void itemTooltipsAndShiftClickSurviveARoundTrip() {
		Text item = new LiteralText("[Sword]");
		var tooltip = new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_ITEM, new LiteralText("{id:276}"));
		item.setStyle(new net.minecraft.text.Style().setHoverEvent(tooltip).setInsertion("Steve"));

		Text back = parts(LegacyText.toLegacy(LegacyText.fromLegacy(item))).get(0);
		assertSame(tooltip, back.getStyle().getHoverEvent());
		assertEquals("Steve", back.getStyle().getInsertion());
	}

	@Test
	void plainTextAndColoursSurviveARoundTrip() {
		Text legacy = new LiteralText("at ");
		legacy.setStyle(new net.minecraft.text.Style().setColor(Formatting.RED));
		Text coords = new LiteralText("1 2 3");
		coords.setStyle(new net.minecraft.text.Style().setColor(Formatting.AQUA).setBold(true));
		legacy.append(coords);

		Component shared = LegacyText.fromLegacy(legacy);
		assertEquals("at 1 2 3", shared.getString());
		List<Text> back = parts(LegacyText.toLegacy(shared));
		assertEquals(2, back.size());
		assertSame(Formatting.RED, back.get(0).getStyle().getColor());
		assertSame(Formatting.AQUA, back.get(1).getStyle().getColor());
		assertTrue(back.get(1).getStyle().isBold());
	}

	@Test
	void clickEventsAndTooltipsAreKept() {
		Text link = new LiteralText("site");
		link.setStyle(new net.minecraft.text.Style()
			.setClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.OPEN_URL, "http://a.b"))
			.setHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, new LiteralText("tip"))));
		Component shared = LegacyText.fromLegacy(link);
		Style[] style = new Style[1];
		shared.forEachRun((s, text) -> {
			if (!text.isEmpty()) style[0] = s;
		}, Style.EMPTY);
		assertEquals(new ClickEvent(ClickEvent.Action.OPEN_URL, "http://a.b"), style[0].getClickEvent());
		assertEquals("tip", style[0].getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT).getString());

		Text back = parts(LegacyText.toLegacy(shared)).get(0);
		assertEquals("http://a.b", back.getStyle().getClickEvent().getValue());
		assertEquals("tip", back.getStyle().getHoverEvent().getValue().getString());
	}

	@Test
	void sectionSignCodesBecomeStyles() {
		Component shared = LegacyText.fromLegacy(new LiteralText("\u00a7cred \u00a7lbold\u00a7r plain"));
		assertEquals("red bold plain", shared.getString());
		List<Style> styles = new ArrayList<>();
		List<String> texts = new ArrayList<>();
		shared.forEachRun((s, text) -> {
			if (!text.isEmpty()) {
				styles.add(s);
				texts.add(text);
			}
		}, Style.EMPTY);
		assertEquals(List.of("red ", "bold", " plain"), texts);
		assertTrue(styles.get(1).isBold());
		assertNull(styles.get(2).getColor());
	}

	@Test
	void copyToClipboardHasNoLegacyAction() {
		Component shared = Component.literal("x").withStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, "x")));
		assertNull(parts(LegacyText.toLegacy(shared)).get(0).getStyle().getClickEvent());
	}
}
*///?}
