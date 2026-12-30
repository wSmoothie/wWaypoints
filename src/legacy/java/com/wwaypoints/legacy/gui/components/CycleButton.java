package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** 1.8.9 stand-in for Mojang's {@code CycleButton}: clicking steps through a list of values ("Label: Value"). */
public final class CycleButton<T> extends Button {
	private final Component label;
	private final List<T> values;
	private final Function<T, Component> toText;
	private final OnValueChange<T> onChange;
	private int index;

	private CycleButton(int x, int y, int width, int height, Component label, List<T> values, int index, Function<T, Component> toText,
		OnValueChange<T> onChange) {
		super(x, y, width, height, Component.empty(), button -> {
		});
		this.label = label;
		this.values = values;
		this.index = index;
		this.toText = toText;
		this.onChange = onChange;
		updateMessage();
	}

	public static <T> Builder<T> builder(Function<T, Component> toText) {
		return new Builder<>(toText);
	}

	public T getValue() {
		return values.isEmpty() ? null : values.get(index);
	}

	public void setValue(T value) {
		int found = values.indexOf(value);
		if (found >= 0) {
			index = found;
			updateMessage();
		}
	}

	@Override
	public void onPress() {
		if (values.isEmpty()) return;
		index = (index + (com.wwaypoints.legacy.gui.screens.Screen.hasShiftDown() ? values.size() - 1 : 1)) % values.size();
		updateMessage();
		onChange.onValueChange(this, getValue());
	}

	private void updateMessage() {
		T value = getValue();
		Component text = value == null ? Component.empty() : toText.apply(value);
		setMessage(label == null ? text : Component.empty().append(label).append(": ").append(text));
	}

	@FunctionalInterface
	public interface OnValueChange<T> {
		void onValueChange(CycleButton<T> button, T value);
	}

	public static final class Builder<T> {
		private final Function<T, Component> toText;
		private List<T> values = new ArrayList<>();
		private T initial;

		private Builder(Function<T, Component> toText) {
			this.toText = toText;
		}

		public Builder<T> withValues(List<T> values) {
			this.values = new ArrayList<>(values);
			return this;
		}

		@SafeVarargs
		public final Builder<T> withValues(T... values) {
			return withValues(List.of(values));
		}

		public Builder<T> withInitialValue(T value) {
			this.initial = value;
			return this;
		}

		public CycleButton<T> create(int x, int y, int width, int height, Component label, OnValueChange<T> onChange) {
			if (initial != null && !values.contains(initial)) values.add(0, initial);
			int index = initial == null ? 0 : Math.max(0, values.indexOf(initial));
			return new CycleButton<>(x, y, width, height, label, values, index, toText, onChange);
		}

		public CycleButton<T> create(int x, int y, int width, int height, Component label) {
			return create(x, y, width, height, label, (button, value) -> {
			});
		}
	}
}
