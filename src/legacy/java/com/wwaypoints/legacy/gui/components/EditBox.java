package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.Font;
import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.narration.NarrationElementOutput;
import com.wwaypoints.legacy.gui.screens.Screen;
import com.wwaypoints.legacy.network.chat.Component;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 1.8.9 stand-in for Mojang's 1.20.1 {@code EditBox}: one line of editable text with a cursor, a selection, word
 * jumps (Ctrl), clipboard keys, a filter and a change listener, scrolled sideways to keep the cursor in view.
 */
public class EditBox extends AbstractWidget implements com.wwaypoints.client.mixin.EditBoxAccessor {
	public static final int BACKWARDS = -1;
	public static final int FORWARDS = 1;
	public static final int DEFAULT_TEXT_COLOR = 0xE0E0E0;
	private static final int CURSOR_BLINK_MS = 300;
	private static final long DOUBLE_CLICK_MS = 250L;

	private final Font font;
	private String value = "";
	private int maxLength = 32;
	private boolean bordered = true;
	private boolean centered;
	private boolean canLoseFocus = true;
	private boolean editable = true;
	private int displayPos;
	private int cursorPos;
	private int highlightPos;
	private int textColor = DEFAULT_TEXT_COLOR;
	private int textColorUneditable = 0x707070;
	private String suggestion;
	private Component hint;
	private Consumer<String> responder;
	private Predicate<String> filter = Objects::nonNull;
	private long focusedTime = System.currentTimeMillis();
	private long lastClickTime;

	public EditBox(Font font, int x, int y, int width, int height, Component message) {
		this(font, x, y, width, height, null, message);
	}

	public EditBox(Font font, int x, int y, int width, int height, EditBox previous, Component message) {
		super(x, y, width, height, message);
		this.font = font;
		if (previous != null) setValue(previous.getValue());
	}

	public void setResponder(Consumer<String> responder) {
		this.responder = responder;
	}

	public void setFilter(Predicate<String> filter) {
		this.filter = filter;
	}

	public String getValue() {
		return value;
	}

	public void setValue(String text) {
		if (!filter.test(text)) return;
		value = text.length() > maxLength ? text.substring(0, maxLength) : text;
		moveCursorToEnd();
		setHighlightPos(cursorPos);
		onValueChange(value);
	}

	public String getHighlighted() {
		int start = Math.min(cursorPos, highlightPos);
		int end = Math.max(cursorPos, highlightPos);
		return value.substring(start, end);
	}

	public void insertText(String text) {
		int start = Math.min(cursorPos, highlightPos);
		int end = Math.max(cursorPos, highlightPos);
		int room = maxLength - value.length() - (start - end);
		String inserted = filterText(text);
		if (room < inserted.length()) inserted = inserted.substring(0, Math.max(0, room));
		String next = new StringBuilder(value).replace(start, end, inserted).toString();
		if (!filter.test(next)) return;
		value = next;
		setCursorPosition(start + inserted.length());
		setHighlightPos(cursorPos);
		onValueChange(value);
	}

	/** Removes characters Minecraft doesn't allow in text fields (section signs and control characters). */
	private static String filterText(String text) {
		StringBuilder out = new StringBuilder();
		for (char c : text.toCharArray()) {
			if (c != '§' && c >= ' ' && c != 127) out.append(c);
		}
		return out.toString();
	}

	private void onValueChange(String text) {
		if (responder != null) responder.accept(text);
	}

	private void deleteText(int count) {
		if (Screen.hasControlDown()) {
			deleteWords(count);
		} else {
			deleteChars(count);
		}
	}

	public void deleteWords(int count) {
		if (value.isEmpty()) return;
		if (highlightPos != cursorPos) {
			insertText("");
		} else {
			deleteChars(getWordPosition(count) - cursorPos);
		}
	}

	public void deleteChars(int count) {
		if (value.isEmpty()) return;
		if (highlightPos != cursorPos) {
			insertText("");
			return;
		}
		int target = Math.max(0, Math.min(value.length(), cursorPos + count));
		int start = Math.min(target, cursorPos);
		int end = Math.max(target, cursorPos);
		if (start == end) return;
		String next = new StringBuilder(value).delete(start, end).toString();
		if (!filter.test(next)) return;
		value = next;
		// Shift may still be held after a capital letter; deleting never selects
		moveCursorTo(start, false);
	}

	public int getWordPosition(int count) {
		return getWordPosition(count, cursorPos);
	}

	private int getWordPosition(int count, int from) {
		int position = from;
		boolean backwards = count < 0;
		for (int i = 0; i < Math.abs(count); i++) {
			if (!backwards) {
				int length = value.length();
				position = value.indexOf(' ', position);
				if (position == -1) {
					position = length;
				} else {
					while (position < length && value.charAt(position) == ' ') position++;
				}
			} else {
				while (position > 0 && value.charAt(position - 1) == ' ') position--;
				while (position > 0 && value.charAt(position - 1) != ' ') position--;
			}
		}
		return position;
	}

	public void moveCursor(int delta) {
		moveCursorTo(cursorPos + delta);
	}

	public void moveCursorTo(int position) {
		moveCursorTo(position, Screen.hasShiftDown());
	}

	private void moveCursorTo(int position, boolean select) {
		setCursorPosition(position);
		if (!select) setHighlightPos(cursorPos);
		onValueChange(value);
	}

	public void setCursorPosition(int position) {
		cursorPos = Math.max(0, Math.min(value.length(), position));
		scrollTo(cursorPos);
	}

	public int getCursorPosition() {
		return cursorPos;
	}

	public void moveCursorToStart() {
		moveCursorTo(0);
	}

	public void moveCursorToEnd() {
		moveCursorTo(value.length());
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (!isActive() || !isFocused()) return false;
		boolean control = Screen.hasControlDown();
		// Windows reports AltGr as Ctrl+Alt, and AltGr with these keys types letters on many keyboards
		boolean shortcut = control && !Screen.hasShiftDown() && !Screen.hasAltDown();
		if (shortcut && key == GLFW.GLFW_KEY_A) {
			moveCursorToEnd();
			setHighlightPos(0);
			return true;
		}
		if (shortcut && key == GLFW.GLFW_KEY_C) {
			net.minecraft.client.gui.screen.Screen.setClipboard(getHighlighted());
			return true;
		}
		if (shortcut && key == GLFW.GLFW_KEY_V) {
			if (editable) insertText(net.minecraft.client.gui.screen.Screen.getClipboard());
			return true;
		}
		if (shortcut && key == GLFW.GLFW_KEY_X) {
			net.minecraft.client.gui.screen.Screen.setClipboard(getHighlighted());
			if (editable) insertText("");
			return true;
		}
		switch (key) {
			case GLFW.GLFW_KEY_BACKSPACE -> {
				if (editable) deleteText(BACKWARDS);
				return true;
			}
			case GLFW.GLFW_KEY_DELETE -> {
				if (editable) deleteText(FORWARDS);
				return true;
			}
			case GLFW.GLFW_KEY_RIGHT -> {
				if (control) moveCursorTo(getWordPosition(1)); else moveCursor(1);
				return true;
			}
			case GLFW.GLFW_KEY_LEFT -> {
				if (control) moveCursorTo(getWordPosition(-1)); else moveCursor(-1);
				return true;
			}
			case GLFW.GLFW_KEY_HOME -> {
				moveCursorToStart();
				return true;
			}
			case GLFW.GLFW_KEY_END -> {
				moveCursorToEnd();
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	public boolean canConsumeInput() {
		return isVisible() && isFocused() && isEditable();
	}

	@Override
	public boolean charTyped(char codepoint, int modifiers) {
		if (!canConsumeInput()) return false;
		if (codepoint == '§' || codepoint < ' ' || codepoint == 127) return false;
		if (editable) insertText(Character.toString(codepoint));
		return true;
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		int position = positionAt(mouseX);
		long now = System.currentTimeMillis();
		boolean doubleClick = now - lastClickTime < DOUBLE_CLICK_MS;
		lastClickTime = doubleClick ? 0L : now;
		if (doubleClick) {
			moveCursorTo(getWordPosition(-1, position), false);
			moveCursorTo(getWordPosition(1, position), true);
		} else {
			moveCursorTo(position);
		}
	}

	@Override
	protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
		moveCursorTo(positionAt(mouseX), true);
	}

	private int positionAt(double mouseX) {
		int offset = (int) Math.floor(mouseX) - textX();
		String shown = font.plainSubstrByWidth(value.substring(displayPos), getInnerWidth());
		return font.plainSubstrByWidth(shown, Math.max(0, offset)).length() + displayPos;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		boolean inside = mouseX >= getX() && mouseX < getX() + width && mouseY >= getY() && mouseY < getY() + height;
		if (canLoseFocus) setFocused(inside);
		if (isFocused() && inside && button == 0) {
			onClick(mouseX, mouseY);
			return true;
		}
		return false;
	}

	@Override
	public void setFocused(boolean focused) {
		if (!canLoseFocus && !focused) return;
		super.setFocused(focused);
		if (focused) focusedTime = System.currentTimeMillis();
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (!isVisible()) return;
		if (bordered) {
			int border = isFocused() ? -1 : 0xFFA0A0A0;
			graphics.renderOutline(getX(), getY(), width, height, border);
			graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF000000);
		}
		int color = (editable ? textColor : textColorUneditable) | 0xFF000000;
		int cursor = cursorPos - displayPos;
		String shown = font.plainSubstrByWidth(value.substring(displayPos), getInnerWidth());
		boolean cursorInView = cursor >= 0 && cursor <= shown.length();
		boolean blink = isFocused() && (System.currentTimeMillis() - focusedTime) / CURSOR_BLINK_MS % 2 == 0 && cursorInView;
		int highlight = Math.max(0, Math.min(highlightPos - displayPos, shown.length()));
		int textX = textX();
		int textY = bordered ? getY() + (height - 8) / 2 : getY();
		int x = textX;
		if (!shown.isEmpty()) {
			String beforeCursor = cursorInView ? shown.substring(0, cursor) : shown;
			graphics.drawString(font, beforeCursor, textX, textY, color);
			x += font.width(beforeCursor) + 1;
		}
		boolean cursorAtEnd = cursorPos < value.length() || value.length() >= maxLength;
		int cursorX = x;
		if (!cursorInView) {
			cursorX = cursor > 0 ? textX + width : textX;
		} else if (cursorAtEnd) {
			cursorX = x - 1;
			x--;
		}
		if (!shown.isEmpty() && cursorInView && cursor < shown.length()) {
			graphics.drawString(font, shown.substring(cursor), x, textY, color);
		}
		if (hint != null && shown.isEmpty() && !isFocused()) {
			graphics.drawString(font, hint, x, textY, color);
		}
		if (!cursorAtEnd && suggestion != null) {
			graphics.drawString(font, suggestion, cursorX - 1, textY, 0xFF808080);
		}
		if (highlight != cursor) {
			int right = getX() + width;
			int highlightX = textX + font.width(shown.substring(0, highlight)) - 1;
			graphics.textHighlight(Math.min(cursorX, right), textY - 1, Math.min(highlightX, right), textY + 1 + font.lineHeight);
		}
		if (blink) {
			if (cursorAtEnd) {
				graphics.fill(cursorX, textY - 1, cursorX + 1, textY + 1 + font.lineHeight, color);
			} else {
				graphics.drawString(font, "_", cursorX, textY, color);
			}
		}
	}

	private int textX() {
		if (!centered) return bordered ? getX() + 4 : getX();
		return getX() + (width - font.width(font.plainSubstrByWidth(value.substring(displayPos), getInnerWidth()))) / 2;
	}

	/** Mojang's since 1.21.6: the text sits in the middle of the box. */
	public void setCentered(boolean centered) {
		this.centered = centered;
	}

	public void setMaxLength(int length) {
		maxLength = length;
		if (value.length() > length) {
			value = value.substring(0, length);
			setCursorPosition(cursorPos);
			setHighlightPos(highlightPos);
			onValueChange(value);
		}
	}

	public int getMaxLength() {
		return maxLength;
	}

	@Override
	public boolean wwaypoints$isBordered() {
		return bordered;
	}

	public boolean isBordered() {
		return bordered;
	}

	public void setBordered(boolean bordered) {
		this.bordered = bordered;
	}

	public void setTextColor(int color) {
		textColor = color;
	}

	public void setTextColorUneditable(int color) {
		textColorUneditable = color;
	}

	public void setCanLoseFocus(boolean canLoseFocus) {
		this.canLoseFocus = canLoseFocus;
	}

	public boolean isEditable() {
		return editable;
	}

	public void setEditable(boolean editable) {
		this.editable = editable;
	}

	public int getInnerWidth() {
		return bordered ? width - 8 : width;
	}

	/** Moves the selection end, scrolling so it stays visible. */
	public void setHighlightPos(int position) {
		highlightPos = Math.max(0, Math.min(value.length(), position));
		scrollTo(highlightPos);
	}

	private void scrollTo(int position) {
		int length = value.length();
		if (displayPos > length) displayPos = length;
		// like Mojang's, a box without a font (as in unit tests) keeps the selection but skips scrolling
		if (font == null) return;
		int inner = getInnerWidth();
		String shown = font.plainSubstrByWidth(value.substring(displayPos), inner);
		int end = shown.length() + displayPos;
		if (position == displayPos) displayPos -= font.plainSubstrByWidth(value, inner, true).length();
		if (position > end) {
			displayPos += position - end;
		} else if (position <= displayPos) {
			displayPos = position;
		}
		displayPos = Math.max(0, Math.min(displayPos, length));
	}

	public boolean isVisible() {
		return visible;
	}

	public void setVisible(boolean visible) {
		this.visible = visible;
	}

	public void setSuggestion(String suggestion) {
		this.suggestion = suggestion;
	}

	public void setHint(Component hint) {
		this.hint = hint;
	}

	public int getScreenX(int index) {
		return index > value.length() ? getX() : getX() + font.width(value.substring(0, index));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
