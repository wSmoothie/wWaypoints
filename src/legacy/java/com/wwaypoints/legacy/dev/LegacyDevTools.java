package com.wwaypoints.legacy.dev;

import com.wwaypoints.legacy.LegacyDevHooks;

/** Loaded by {@link LegacyDevHooks} in dev runs only. */
public final class LegacyDevTools implements LegacyDevHooks.Hooks {
	@Override
	public void tick() {
		LegacyDevWorld.tick();
		LegacyDevProbe.tick();
	}

	@Override
	public String glState() {
		return LegacyDevProbe.glState();
	}

	@Override
	public void glCompare(String hook, String before) {
		LegacyDevProbe.glCompare(hook, before);
	}
}
