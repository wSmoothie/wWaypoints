package com.wwaypoints.client;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Keeps sign and anvil round trips from resolving this mod's client-only translations and keys. */
public final class SignTextPrivacy {
	private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");

	private SignTextPrivacy() {}

	public static Component sanitize(Component input) {
		// Explicit per-process testing override; never stored in player configuration.
		if (Boolean.getBoolean("wwaypoints.exposeTranslationKeys")
			&& Boolean.getBoolean("wwaypoints.devCommands")) return input;
		if (!containsSensitive(input)) return input;
		MutableComponent output;
		if (input.getContents() instanceof TranslatableContents translation) {
			Object[] args = translation.getArgs().clone();
			for (int i = 0; i < args.length; i++) {
				if (args[i] instanceof Component component) args[i] = sanitize(component);
			}
			output = ownsKey(translation.getKey())
				? fallback(translation.getFallback() == null ? translation.getKey() : translation.getFallback(), args)
				: MutableComponent.create(new TranslatableContents(translation.getKey(), translation.getFallback(), args));
		} else if (input.getContents() instanceof KeybindContents keybind && ownsKey(keybind.getName())) {
			output = Component.literal(keybind.getName());
		} else {
			output = MutableComponent.create(input.getContents());
		}
		output.setStyle(input.getStyle());
		for (Component sibling : input.getSiblings()) output.append(sanitize(sibling));
		return output;
	}

	private static boolean containsSensitive(Component input) {
		if (input.getContents() instanceof TranslatableContents translation) {
			if (ownsKey(translation.getKey())) return true;
			for (Object arg : translation.getArgs()) {
				if (arg instanceof Component component && containsSensitive(component)) return true;
			}
		} else if (input.getContents() instanceof KeybindContents keybind && ownsKey(keybind.getName())) {
			return true;
		}
		for (Component sibling : input.getSiblings()) {
			if (containsSensitive(sibling)) return true;
		}
		return false;
	}

	/** Whether a translation or key name is one of this mod's, which a server must not be able to read back. */
	public static boolean ownsKey(String key) {
		return key.startsWith("wwaypoints.") || key.startsWith("key.wwaypoints.")
			|| key.startsWith("key.category.wwaypoints.")
			|| key.equals("key.categories.wwaypoints") || key.startsWith("key.categories.wwaypoints.")
			|| key.equals("key.categories.wwaypoints_extras");
	}

	// Match vanilla's missing-translation fallback, including indexed arguments and malformed formats.
	private static MutableComponent fallback(String template, Object[] args) {
		MutableComponent result = Component.empty();
		Matcher matcher = FORMAT.matcher(template);
		int position = 0;
		int nextArg = 0;
		try {
			while (matcher.find(position)) {
				appendLiteral(result, template.substring(position, matcher.start()));
				if (matcher.group().equals("%%")) {
					result.append("%");
				} else if (matcher.group(2).equals("s")) {
					int index = matcher.group(1) == null ? nextArg++ : Integer.parseInt(matcher.group(1)) - 1;
					if (index < 0 || index >= args.length) return Component.literal(template);
					Object arg = args[index];
					result.append(arg instanceof Component component ? component : Component.literal(String.valueOf(arg)));
				} else {
					return Component.literal(template);
				}
				position = matcher.end();
			}
			appendLiteral(result, template.substring(position));
			return result;
		} catch (IllegalArgumentException malformedFormat) {
			return Component.literal(template);
		}
	}

	private static void appendLiteral(MutableComponent result, String text) {
		if (text.indexOf('%') >= 0) throw new IllegalArgumentException("Invalid translation format");
		result.append(text);
	}
}
