package com.wwaypoints.legacy.client;

import com.wwaypoints.client.SignTextPrivacy;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;

/**
 * Sign text privacy on 1.8.9. The sign editor turns an edited line into its translated text and sends it back, so this
 * mod's translation keys are replaced by their plain names before editing, as if the translation were missing; other
 * translations and styles are kept.
 */
public final class LegacySignText {
	private LegacySignText() {
	}

	/** Whether the text uses one of this mod's translation keys anywhere. */
	public static boolean sensitive(Text text) {
		if (text instanceof TranslatableText translation) {
			if (SignTextPrivacy.ownsKey(translation.getKey())) return true;
			for (Object arg : translation.getArgs()) {
				if (arg instanceof Text component && sensitive(component)) return true;
			}
		}
		for (Text sibling : text.getSiblings()) {
			if (sensitive(sibling)) return true;
		}
		return false;
	}

	/** The text with this mod's translations replaced by their keys. */
	public static Text sanitize(Text text) {
		Text output;
		if (text instanceof TranslatableText translation) {
			if (SignTextPrivacy.ownsKey(translation.getKey())) {
				output = new LiteralText(translation.getKey());
			} else {
				Object[] args = translation.getArgs().clone();
				for (int i = 0; i < args.length; i++) {
					if (args[i] instanceof Text component) args[i] = sanitize(component);
				}
				output = new TranslatableText(translation.getKey(), args);
			}
		} else if (text instanceof LiteralText literal) {
			output = new LiteralText(literal.getRawString());
		} else {
			return text;
		}
		output.setStyle(text.getStyle().deepCopy());
		for (Text sibling : text.getSiblings()) output.append(sanitize(sibling));
		return output;
	}
}
