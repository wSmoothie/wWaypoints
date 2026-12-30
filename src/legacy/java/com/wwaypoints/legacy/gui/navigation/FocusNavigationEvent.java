package com.wwaypoints.legacy.gui.navigation;

/** 1.8.9 stand-in for Mojang's {@code FocusNavigationEvent}; only Tab navigation is used. */
public interface FocusNavigationEvent {
	record TabNavigation(boolean forward) implements FocusNavigationEvent {
	}
}
