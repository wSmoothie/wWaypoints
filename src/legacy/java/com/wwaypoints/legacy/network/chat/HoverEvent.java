package com.wwaypoints.legacy.network.chat;

/** 1.8.9 stand-in for Mojang's {@code HoverEvent}; only text tooltips exist here. */
public final class HoverEvent {
	private final Action<?> action;
	private final Object value;

	public <T> HoverEvent(Action<T> action, T value) {
		this.action = action;
		this.value = value;
	}

	/** An item, player or achievement tooltip, which only 1.8.9 itself reads; kept so converting a line doesn't lose it. */
	public static HoverEvent original(Object event) {
		return new HoverEvent(Action.ORIGINAL, event);
	}

	public Action<?> getAction() {
		return action;
	}

	@SuppressWarnings("unchecked")
	public <T> T getValue(Action<T> wanted) {
		return action == wanted ? (T) value : null;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof HoverEvent event && event.action == action && java.util.Objects.equals(event.value, value);
	}

	@Override
	public int hashCode() {
		return action.hashCode() * 31 + (value == null ? 0 : value.hashCode());
	}

	public static final class Action<T> {
		public static final Action<Component> SHOW_TEXT = new Action<>("show_text");

		public static final Action<Object> ORIGINAL = new Action<>("original");

		private final String name;

		private Action(String name) {
			this.name = name;
		}

		public String getName() {
			return name;
		}
	}
}
