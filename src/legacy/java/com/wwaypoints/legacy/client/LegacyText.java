package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.ChatFormatting;
import com.wwaypoints.legacy.network.chat.ClickEvent;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.HoverEvent;
import com.wwaypoints.legacy.network.chat.MutableComponent;
import com.wwaypoints.legacy.network.chat.Style;
import com.wwaypoints.legacy.network.chat.TextColor;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;

/**
 * Converts the shared code's text to 1.8.9 chat text and back, run by run, keeping colours, formats, click events,
 * tooltips and what shift-clicking inserts. {@code §} codes inside 1.8.9 text become styles, so the plain text matches what the player reads.
 */
public final class LegacyText {
	private LegacyText() {
	}

	public static Text toLegacy(Component component) {
		LiteralText root = new LiteralText("");
		if (component == null) return root;
		component.forEachRun((style, text) -> {
			if (text.isEmpty()) return;
			LiteralText run = new LiteralText(text);
			run.setStyle(toLegacy(style));
			root.append(run);
		}, Style.EMPTY);
		return root;
	}

	public static Component fromLegacy(Text text) {
		MutableComponent out = Component.empty();
		if (text == null) return out;
		// iterating 1.8.9 text yields each part as a copy whose style already has the parents' applied
		for (Text part : text) appendWithCodes(out, part.getContent(), fromLegacy(part.getStyle()));
		return out;
	}

	private static net.minecraft.text.Style toLegacy(Style style) {
		net.minecraft.text.Style legacy = new net.minecraft.text.Style();
		if (style.getColor() != null) legacy.setColor(toLegacy(Style.nearestFormatting(style.getColor().getValue())));
		if (style.isBold()) legacy.setBold(true);
		if (style.isItalic()) legacy.setItalic(true);
		if (style.isUnderlined()) legacy.setUnderlined(true);
		if (style.isStrikethrough()) legacy.setStrikethrough(true);
		if (style.isObfuscated()) legacy.setObfuscated(true);
		ClickEvent click = style.getClickEvent();
		if (click != null) {
			net.minecraft.text.ClickEvent.Action action = switch (click.action()) {
				case OPEN_URL -> net.minecraft.text.ClickEvent.Action.OPEN_URL;
				case OPEN_FILE -> net.minecraft.text.ClickEvent.Action.OPEN_FILE;
				case RUN_COMMAND -> net.minecraft.text.ClickEvent.Action.RUN_COMMAND;
				case SUGGEST_COMMAND -> net.minecraft.text.ClickEvent.Action.SUGGEST_COMMAND;
				case CHANGE_PAGE -> net.minecraft.text.ClickEvent.Action.CHANGE_PAGE;
				case COPY_TO_CLIPBOARD -> null; // 1.8.9 has no clipboard action
			};
			if (action != null) legacy.setClickEvent(new net.minecraft.text.ClickEvent(action, click.value()));
		}
		HoverEvent hover = style.getHoverEvent();
		Component tooltip = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_TEXT);
		if (tooltip != null) legacy.setHoverEvent(new net.minecraft.text.HoverEvent(net.minecraft.text.HoverEvent.Action.SHOW_TEXT, toLegacy(tooltip)));
		else if (hover != null && hover.getValue(HoverEvent.Action.ORIGINAL) instanceof net.minecraft.text.HoverEvent original) legacy.setHoverEvent(original);
		if (style.getInsertion() != null) legacy.setInsertion(style.getInsertion());
		return legacy;
	}

	private static Style fromLegacy(net.minecraft.text.Style legacy) {
		Style style = Style.EMPTY;
		if (legacy == null) return style;
		if (legacy.getColor() != null && legacy.getColor().isColor()) style = style.withColor(fromLegacy(legacy.getColor()));
		if (legacy.isBold()) style = style.withBold(true);
		if (legacy.isItalic()) style = style.withItalic(true);
		if (legacy.isUnderlined()) style = style.withUnderlined(true);
		if (legacy.isStrikethrough()) style = style.withStrikethrough(true);
		if (legacy.isObfuscated()) style = style.withObfuscated(true);
		net.minecraft.text.ClickEvent click = legacy.getClickEvent();
		if (click != null && click.getAction() != null) {
			ClickEvent.Action action = switch (click.getAction()) {
				case OPEN_URL -> ClickEvent.Action.OPEN_URL;
				case OPEN_FILE -> ClickEvent.Action.OPEN_FILE;
				case RUN_COMMAND -> ClickEvent.Action.RUN_COMMAND;
				case SUGGEST_COMMAND -> ClickEvent.Action.SUGGEST_COMMAND;
				case CHANGE_PAGE -> ClickEvent.Action.CHANGE_PAGE;
				default -> null;
			};
			if (action != null) style = style.withClickEvent(new ClickEvent(action, click.getValue()));
		}
		net.minecraft.text.HoverEvent hover = legacy.getHoverEvent();
		if (hover != null && hover.getAction() == net.minecraft.text.HoverEvent.Action.SHOW_TEXT && hover.getValue() != null) {
			style = style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, fromLegacy(hover.getValue())));
		} else if (hover != null) {
			style = style.withHoverEvent(HoverEvent.original(hover));
		}
		if (legacy.getInsertion() != null) style = style.withInsertion(legacy.getInsertion());
		return style;
	}

	/** Appends {@code text}, turning its {@code §} codes into styles on top of {@code base}. */
	private static void appendWithCodes(MutableComponent out, String text, Style base) {
		if (text == null || text.isEmpty()) return;
		Style style = base;
		StringBuilder run = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			ChatFormatting code = c == ChatFormatting.PREFIX_CODE && i + 1 < text.length() ? ChatFormatting.getByCode(text.charAt(i + 1)) : null;
			if (code == null) {
				run.append(c);
				continue;
			}
			i++;
			if (!run.isEmpty()) {
				out.append(Component.literal(run.toString()).withStyle(style));
				run.setLength(0);
			}
			if (code == ChatFormatting.RESET) {
				style = base;
			} else if (code.isColor()) {
				// like the 1.8.9 font renderer, a colour code also ends bold, italic and the other formats
				style = base.withBold(false).withItalic(false).withUnderlined(false).withStrikethrough(false).withObfuscated(false)
					.withColor(TextColor.fromLegacyFormat(code));
			} else {
				style = style.applyFormat(code);
			}
		}
		if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(style));
	}

	private static Formatting toLegacy(ChatFormatting formatting) {
		return Formatting.valueOf(formatting.name());
	}

	private static TextColor fromLegacy(Formatting formatting) {
		return TextColor.fromLegacyFormat(ChatFormatting.valueOf(formatting.name()));
	}
}
