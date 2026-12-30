package com.wwaypoints.legacy.gui.narration;

/** 1.8.9 stand-in for Mojang's {@code NarratableEntry}; there is no narrator on 1.8.9. */
public interface NarratableEntry {
	enum NarrationPriority {
		NONE,
		HOVERED,
		FOCUSED;

		public boolean isTerminal() {
			return this == FOCUSED;
		}
	}

	default NarrationPriority narrationPriority() {
		return NarrationPriority.NONE;
	}

	default void updateNarration(NarrationElementOutput output) {
	}

	default boolean isActive() {
		return true;
	}
}
