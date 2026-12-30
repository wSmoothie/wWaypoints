package com.wwaypoints.legacy.network.chat;

/** 1.8.9 stand-in for Mojang's {@code ClickEvent} (1.20 shape: an action and a value). */
public record ClickEvent(Action action, String value) {
	public enum Action {
		OPEN_URL,
		OPEN_FILE,
		RUN_COMMAND,
		SUGGEST_COMMAND,
		CHANGE_PAGE,
		COPY_TO_CLIPBOARD
	}

	public Action getAction() {
		return action;
	}

	public String getValue() {
		return value;
	}
}
