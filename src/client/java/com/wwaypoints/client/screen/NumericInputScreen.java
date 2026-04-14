package com.wwaypoints.client.screen;

import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

public final class NumericInputScreen extends CompatScreen {
	private static final int PANEL_W = 360;
	private static final int PANEL_H = 152;
	private static final int PAD = 10;

	private final Screen parent;
	private final Component prompt;
	private final String initialValue;
	private final String defaultValue;
	private final boolean allowBlank;
	private final Predicate<String> filter;
	private final Function<String, String> liveValidate; // returns error message (null/blank = ok)
	private final Function<String, String> onApply; // returns error message (null/blank = success)

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int pad;
	private int btnH;
	private float screenScale = 1.0f;

	private EditBox field;
	private GlassyButton okButton;
	private String error;
	private boolean normalizingField;

	public NumericInputScreen(
		Screen parent,
		Component title,
		Component prompt,
		String initialValue,
		Predicate<String> filter,
		Function<String, String> onApply
	) {
		this(parent, title, prompt, initialValue, initialValue, false, filter, null, onApply);
	}

	public NumericInputScreen(
		Screen parent,
		Component title,
		Component prompt,
		String initialValue,
		String defaultValue,
		boolean allowBlank,
		Predicate<String> filter,
		Function<String, String> liveValidate,
		Function<String, String> onApply
	) {
		super(title != null ? title : Component.literal("Set Value"));
		this.parent = parent;
		this.prompt = prompt != null ? prompt : Component.literal("Value");
		this.initialValue = initialValue != null ? initialValue : "";
		this.defaultValue = defaultValue != null ? defaultValue : "";
		this.allowBlank = allowBlank;
		this.filter = filter;
		this.liveValidate = liveValidate;
		this.onApply = Objects.requireNonNullElseGet(onApply, () -> s -> null);
	}

	public NumericInputScreen(
		Screen parent,
		Component title,
		Component prompt,
		String initialValue,
		String defaultValue,
		Predicate<String> filter,
		Function<String, String> onApply
	) {
		this(parent, title, prompt, initialValue, defaultValue, false, filter, null, onApply);
	}

	public NumericInputScreen(
		Screen parent,
		Component title,
		Component prompt,
		String initialValue,
		String defaultValue,
		boolean allowBlank,
		Predicate<String> filter,
		Function<String, String> onApply
	) {
		this(parent, title, prompt, initialValue, defaultValue, allowBlank, filter, null, onApply);
	}

	@Override
	protected void init() {
		this.clearWidgets();
		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		pad = PAD;
		btnH = 20;
		int fieldH = btnH;

		panelW = Math.min(PANEL_W, Math.max(220, this.width - 24));
		panelH = Math.min(PANEL_H, Math.max(140, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		field = new EditBox(this.font, panelX + pad, panelY + 56, panelW - pad * 2, fieldH, Component.literal("Value"));
		field.setValue(initialValue);
		field.setFocused(true);
		field.setCursorPosition(field.getValue().length());
		field.setResponder(s -> {
			if (!normalizeField(field, s)) {
				validateAndUpdate();
			}
		});
		addRenderableWidget(field);
		setFocused(field);

		int bw = 74;
		int gap = 6;
		int groupW = bw * 3 + gap * 2;
		int groupX = panelX + panelW - pad - groupW;
		int by = panelY + panelH - pad - btnH;

		okButton = new GlassyButton(groupX, by, bw, btnH, Component.literal("OK"), this::apply, true, GlassyButton.Style.PRIMARY);
		addRenderableWidget(okButton);

		GlassyButton reset = new GlassyButton(groupX + bw + gap, by, bw, btnH, Component.literal("Reset"), this::resetToDefault);
		addRenderableWidget(reset);

		GlassyButton cancel = new GlassyButton(groupX + (bw + gap) * 2, by, bw, btnH, Component.literal("Cancel"), this::closeScreen);
		addRenderableWidget(cancel);

		validateAndUpdate();
	}

	private void validateAndUpdate() {
		String raw = field != null ? field.getValue() : "";
		String s = raw != null ? raw.trim() : "";
		String err = null;
		if (s.isEmpty() && !allowBlank) {
			err = "Enter a value.";
		} else if (liveValidate != null) {
			err = liveValidate.apply(s);
		}
		if (err != null && err.isBlank()) {
			err = null;
		}
		error = err;
		if (okButton != null) {
			okButton.active = (error == null);
		}
	}

	private boolean normalizeField(EditBox target, String value) {
		if (normalizingField || target == null || filter == null || value == null) {
			return false;
		}
		String normalized = normalizeFilteredValue(value);
		if (normalized.equals(value)) {
			return false;
		}
		normalizingField = true;
		try {
			int cursor = target.getCursorPosition();
			target.setValue(normalized);
			target.setCursorPosition(Math.min(cursor, normalized.length()));
		} finally {
			normalizingField = false;
		}
		validateAndUpdate();
		return true;
	}

	private String normalizeFilteredValue(String value) {
		if (filter == null || value == null || filter.test(value)) {
			return value;
		}
		StringBuilder filteredValue = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			String candidate = filteredValue.toString() + c;
			if (filter.test(candidate)) {
				filteredValue.append(c);
			}
		}
		return filteredValue.toString();
	}

	private void apply() {
		validateAndUpdate();
		if (error != null && !error.isBlank()) {
			return;
		}
		String raw = field != null ? field.getValue() : "";
		String s = raw != null ? raw.trim() : "";
		String err = onApply != null ? onApply.apply(s) : null;
		if (err == null || err.isBlank()) {
			closeScreen();
			return;
		}
		error = err;
		if (okButton != null) {
			okButton.active = true;
		}
	}

	private void resetToDefault() {
		if (field != null) {
			field.setValue(defaultValue != null ? defaultValue : "");
			field.setCursorPosition(field.getValue().length());
		}
		apply();
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
			apply();
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeScreen();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		mouseX = (int) Math.round(mouseX / screenScale);
		mouseY = (int) Math.round(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);

		guiGraphics.fill(0, 0, this.width, this.height, GlassyTheme.OVERLAY_DIM);
		int w = panelW > 0 ? panelW : PANEL_W;
		int h = panelH > 0 ? panelH : PANEL_H;
		guiGraphics.fill(panelX - 6, panelY - 6, panelX + w + 6, panelY + h + 6, 0x30000000);
		guiGraphics.fill(panelX, panelY, panelX + w, panelY + h, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(panelX, panelY, w, h, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(panelX, panelY, panelX + w, panelY + 24, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + w / 2, panelY + 8, GlassyTheme.TEXT);

		guiGraphics.drawString(this.font, prompt, panelX + pad, panelY + 36, GlassyTheme.TEXT_MUTED, false);
		if (error != null && !error.isBlank()) {
			guiGraphics.drawString(this.font, Component.literal(error), panelX + pad, panelY + 80, 0xFFFF5555, false);
		}

		super.render(guiGraphics, mouseX, mouseY, delta);
		guiGraphics.pose().popMatrix();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseDragged(event, dragX / screenScale, dragY / screenScale);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		return super.mouseScrolled(mouseX / screenScale, mouseY / screenScale, deltaX, deltaY);
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.setScreen(parent);
		}
	}

	public static Predicate<String> intFilter() {
		return s -> {
			if (s == null || s.isEmpty()) return true;
			for (int i = 0; i < s.length(); i++) {
				char c = s.charAt(i);
				if (c < '0' || c > '9') return false;
			}
			return true;
		};
	}

	public static Predicate<String> floatFilter() {
		return s -> {
			if (s == null || s.isEmpty()) return true;
			String t = s.trim();
			if (t.isEmpty()) return true;
			boolean seenDigit = false;
			boolean seenDot = false;
			for (int i = 0; i < t.length(); i++) {
				char c = t.charAt(i);
				if (c >= '0' && c <= '9') {
					seenDigit = true;
					continue;
				}
				if (c == '.' && !seenDot) {
					seenDot = true;
					continue;
				}
				if (c == '-' && i == 0) {
					continue;
				}
				return false;
			}
			return seenDigit;
		};
	}
}
