package dev.shyunku.pyundlekit.client;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;

/**
 * A text box that has the Korean syllable being written in its text from the first letter on, so it shows at the
 * cursor and counts for a search. Vanilla keeps it out of the text and draws it in a box of its own until it is done.
 */
final class ComposingBox extends EditBox {
    /** What of the text is still being written, and where it starts. */
    private String composing = "";
    private int start;

    ComposingBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
    }

    @Override
    public boolean preeditUpdated(PreeditEvent event) {
        compose(event == null ? "" : event.fullText());
        return true;
    }

    /** The finished syllable comes as typed text. */
    @Override
    public boolean charTyped(CharacterEvent event) {
        compose("");
        return super.charTyped(event);
    }

    /** Clicking away keeps the syllable as it is; the search must not change under the mouse. */
    @Override
    public void setFocused(boolean focused) {
        if (!focused && !composing.isEmpty()) {
            composing = "";
            // vanilla would hand the same syllable to the next box that gets the focus
            Minecraft client = Minecraft.getInstance();
            client.keyboardHandler.textEditing(client.getWindow().handle(), null);
        }
        super.setFocused(focused);
    }

    /** What to search for: a lone letter at the end is a syllable only just begun, which no name has. */
    static String query(String typed) {
        return typed.replaceAll("[ㄱ-ㅣ]+$", "").trim().toLowerCase(Locale.ROOT);
    }

    private void compose(String text) {
        if (!composing.isEmpty() && getValue().startsWith(composing, start)) {
            setCursorPosition(start);
            setHighlightPos(start + composing.length());
        } else if (text.isEmpty()) {
            composing = "";
            return;
        }
        int rest = getValue().length() - getHighlighted().length();
        insertText(text);
        // shorter than the text when the box is full
        int length = getValue().length() - rest;
        start = getCursorPosition() - length;
        composing = getValue().substring(start, start + length);
    }
}
