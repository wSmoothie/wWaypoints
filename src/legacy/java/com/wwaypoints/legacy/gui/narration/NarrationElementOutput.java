package com.wwaypoints.legacy.gui.narration;

import com.wwaypoints.legacy.network.chat.Component;

/** Stand-in for Mojang's narration output; 1.8.9 has no narrator, so nothing reads what is added. */
public interface NarrationElementOutput {
	NarrationElementOutput DISCARD = new NarrationElementOutput() {
		@Override
		public void add(NarratedElementType type, Component text) {
		}

		@Override
		public NarrationElementOutput nest() {
			return this;
		}
	};

	void add(NarratedElementType type, Component text);

	default void add(NarratedElementType type, Component... texts) {
		for (Component text : texts) add(type, text);
	}

	default void add(NarratedElementType type, String text) {
		add(type, Component.literal(text));
	}

	NarrationElementOutput nest();
}
