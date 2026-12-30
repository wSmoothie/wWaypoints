package com.wwaypoints.legacy;

//? if ornithe {
/*import com.wwaypoints.legacy.client.LegacySignText;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 1.8.9 sign text privacy: this mod's translation keys never reach the sign editor translated.
class LegacySignTextTest {
	@Test
	void ownKeyBecomesItsName() {
		Text line = new TranslatableText("key.wwaypoints.open_menu");
		assertTrue(LegacySignText.sensitive(line));
		Text safe = LegacySignText.sanitize(line);
		assertTrue(safe instanceof LiteralText);
		assertEquals("key.wwaypoints.open_menu", ((LiteralText) safe).getRawString());
	}

	@Test
	void otherTranslationsAndPlainTextStay() {
		Text vanilla = new TranslatableText("key.jump");
		Text plain = new LiteralText("hello");
		assertFalse(LegacySignText.sensitive(vanilla));
		assertFalse(LegacySignText.sensitive(plain));
	}

	@Test
	void ownKeyInsideArgumentsAndSiblingsIsFound() {
		Text nested = new TranslatableText("chat.type.text", new LiteralText("a"), new TranslatableText("wwaypoints.setting.zoom_with_fov"));
		assertTrue(LegacySignText.sensitive(nested));
		Text sanitized = LegacySignText.sanitize(nested);
		Object[] args = ((TranslatableText) sanitized).getArgs();
		assertEquals("wwaypoints.setting.zoom_with_fov", ((LiteralText) args[1]).getRawString());

		Text withSibling = new LiteralText("a ");
		withSibling.append(new TranslatableText("key.categories.wwaypoints"));
		assertTrue(LegacySignText.sensitive(withSibling));
		Text safe = LegacySignText.sanitize(withSibling);
		assertEquals("key.categories.wwaypoints", ((LiteralText) safe.getSiblings().get(0)).getRawString());
	}

	@Test
	void stylesAreKept() {
		Text line = new TranslatableText("key.wwaypoints.open_menu");
		line.setStyle(new Style().setColor(Formatting.RED).setBold(true));
		Text safe = LegacySignText.sanitize(line);
		assertSame(Formatting.RED, safe.getStyle().getColor());
		assertTrue(safe.getStyle().isBold());
	}
}
*///?}
