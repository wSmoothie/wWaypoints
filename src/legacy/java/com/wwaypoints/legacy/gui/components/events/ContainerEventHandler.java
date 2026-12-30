package com.wwaypoints.legacy.gui.components.events;

import java.util.List;

/** 1.8.9 stand-in for Mojang's {@code ContainerEventHandler}: something with child widgets and a focused one. */
public interface ContainerEventHandler extends GuiEventListener {
	List<? extends GuiEventListener> children();

	GuiEventListener getFocused();

	void setFocused(GuiEventListener focused);
}
