/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui.controls;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.gui.loading.JsonOWrapper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;

import static java.awt.event.KeyEvent.VK_ENTER;
import static org.lwjgl.glfw.GLFW.*;

public class TextField extends Control {

    public static class EnterPressedEvent extends Event<TextField> {

        private final String text;

        public EnterPressedEvent(TextField field) {
            source = field;
            text = field.field.getValue();
        }

        public String getText() {
            return text;
        }

    }

    public static class TabPressedEvent extends Event<TextField> {

        private final String beginning;

        public TabPressedEvent(TextField field) {
            source = field;

            String text = field.field.getValue();
            int max = field.field.getCursorPosition();
            int spacePos = 0;

            for(int i = max - 1; i >= 0; i--) {
                if(Character.isSpaceChar(text.charAt(i))) {
                    spacePos = i;
                    break;
                }
            }

            beginning = text.substring(spacePos, max).trim();
        }

        public String getBeginning() {
            return beginning;
        }

    }

    public static class TextChangedEvent extends Event<TextField> {

        private final String oldContent;
        private final String newContent;

        public TextChangedEvent(TextField tf, String old) {
            source = tf;
            oldContent = old;
            newContent = tf.field.getValue();
        }

        public String getOldContent() {
            return oldContent;
        }

        public String getNewContent() {
            return newContent;
        }

    }

    public interface TextChangeListener {

        void onTextChange(TextField tf, String oldContent, String newContent);

    }

    public static final int DEFAULT_TEXT_COLOR = 14737632 | 0xFF000000; // 26.x GuiGraphicsExtractor.text skips alpha=0 colors!
    public static final int DEFAULT_DISABLED_COLOR = 7368816 | 0xFF000000;

    private final EditBox field;
    private boolean enabled = true;
    private int textColor = DEFAULT_TEXT_COLOR;
    private int disabledColor = DEFAULT_DISABLED_COLOR;
    private final ArrayList<TextChangeListener> listeners = new ArrayList<>();

    public TextField() {
        field = new EditBox(font, 1, 1, 198, 20, Component.nullToEmpty(""));
        // URLs can be long; the old 32 char default silently truncated pastes
        field.setMaxLength(65535);
        setFocused(false);
    }

    public TextField(int x, int y, int width, int height) {
        field = new EditBox(font, x + 1, y + 1, width - 2, height - 2, Component.nullToEmpty(""));
        field.setMaxLength(65535);
        setFocused(false);
    }

    public TextField(int x, int y, int width, int height, String text) {
        field = new EditBox(font, x + 1, y + 1, width - 2, height - 2, Component.nullToEmpty(""));
        field.setMaxLength(65535);
        field.setValue(text);
        setFocused(false);
    }

    /**
     * beta-20: strips the vanilla widget border/background so the parent GUI
     * can draw its own dark styled field (see WDStyle.drawField).
     */
    public TextField setPlain() {
        field.setBordered(false);
        return this;
    }

    /** Whether the wrapped vanilla widget currently has keyboard focus. */
    public boolean isFieldFocused() {
        return field.isFocused();
    }
    
    // TODO: make this public static in CefBrowserOSR
    private long mapScanCode(int key, char c) {
        if (key == GLFW_KEY_LEFT_CONTROL || key == GLFW_KEY_RIGHT_CONTROL) return 29;
        return switch (key) {
            case GLFW_KEY_DELETE -> 83;
            case GLFW_KEY_LEFT -> 75;
            case GLFW_KEY_DOWN -> 80;
            case GLFW_KEY_UP -> 72;
            case GLFW_KEY_RIGHT -> 77;
            case GLFW_KEY_PAGE_DOWN -> 81;
            case GLFW_KEY_PAGE_UP -> 73;
            case GLFW_KEY_END -> 79;
            case GLFW_KEY_HOME -> 71;
            case VK_ENTER, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> 28;
            default -> GLFW.glfwGetKeyScancode(key);
        };
    }
    
    @Override
    public boolean keyDown(int key, int scanCode, int modifiers) {
        net.minecraft.client.input.KeyEvent event = new net.minecraft.client.input.KeyEvent(key, scanCode, modifiers);

        // 26.x: handle the clipboard shortcuts ourselves so pasting a URL
        // works regardless of the vanilla widget's internal focus handling
        if (enabled && field.isFocused()) {
            if (event.isPaste()) {
                field.insertText(Minecraft.getInstance().keyboardHandler.getClipboard());
                return true;
            }
            if (event.isCut()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(field.getHighlighted());
                field.insertText("");
                return true;
            }
            if (event.isCopy()) {
                Minecraft.getInstance().keyboardHandler.setClipboard(field.getHighlighted());
                return true;
            }
            if (event.isSelectAll()) {
                field.moveCursorToEnd(false);
                field.setHighlightPos(0);
                return true;
            }
            if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
                parent.actionPerformed(new EnterPressedEvent(this));
                return true;
            }
        }

        return field.keyPressed(event);
    }
    
    @Override
    public boolean keyUp(int key, int scanCode, int modifiers) {
        return field.keyReleased(new net.minecraft.client.input.KeyEvent(key, scanCode, modifiers));
    }
    
    @Override
    public boolean keyTyped(int keyCode, int modifier) {
        if(keyCode == '\r' || keyCode == '\n' || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
            parent.actionPerformed(new EnterPressedEvent(this));
        else if(keyCode == GLFW.GLFW_KEY_TAB)
            parent.actionPerformed(new TabPressedEvent(this));
        else {
            String old = field.getValue();
            boolean res = field.charTyped(new net.minecraft.client.input.CharacterEvent((char) keyCode));

            // compare BEFORE vs AFTER the character was inserted, otherwise the
            // change listener never fires (e.g. the OK button of the URL gui
            // stayed "disabled" while typing)
            if(enabled && field.isFocused() && !field.getValue().equals(old)) {
                for(TextChangeListener tcl : listeners)
                    tcl.onTextChange(this, old, field.getValue());

                parent.actionPerformed(new TextChangedEvent(this, old));
            }

            return res;
        }

        return false;
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        boolean inside = mouseX >= getX() && mouseX < getX() + getWidth()
                && mouseY >= getY() && mouseY < getY() + getHeight();
        boolean res = field.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(mouseButton, 0)), false);
        if (inside) {
            // 26.x hardening: never rely on the vanilla widget's click-focus behavior
            setFocused(true);
            return true;
        }
        return res;
    }

    @Override
    public void unfocus() {
        setFocused(false);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int state) {
        return field.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(state, 0)));
    }
    
    @Override
    public boolean mouseClickMove(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return field.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
    }
    
    @Override
    public boolean mouseMove(double mouseX, double mouseY) {
        field.mouseMoved(mouseX, mouseY);
        return true;
    }
    
    @Override
    public boolean mouseScroll(double mouseX, double mouseY, double amount) {
        return field.mouseScrolled(mouseX, mouseY, 0.0, amount);
    }
    
    @Override
    public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
        // one-shot diagnostics: why would the text not render?
        if ((Boolean.getBoolean("wd.autotest") || "1".equals(System.getenv("WD_AUTOTEST"))) && !diagDone) {
            diagDone = true;
            // beta-20: the page-controlled value must not land in the format
            // string (a % in the text would throw in String.format)
            dev.svvagga.webhub.utilities.Log.info("TextField diag: value='%s' pos=(%d,%d) size=%dx%d bordered=%s visible=%s focused=%s",
                    String.valueOf(field.getValue()), field.getX(), field.getY(), field.getWidth(), field.getHeight(),
                    String.valueOf(field.isBordered()), String.valueOf(field.isVisible()), String.valueOf(field.isFocused()));
        }
        field.extractRenderState(poseStack, mouseX, mouseY, ptt);
    }

    private boolean diagDone;

    public void setText(String text) {
        String old = field.getValue();
        field.setValue(text);

        if(!old.equals(text)) {
            for(TextChangeListener tcl : listeners)
                tcl.onTextChange(this, old, text);
        }
    }

    public void clear() {
        field.setValue("");
    }

    public String getText() {
        return field.getValue();
    }

    public String getSelectedText() {
        return field.getHighlighted();
    }

    public void setWidth(int width) {
        field.setWidth(width - 2);
    }

    @Override
    public int getWidth() {
        return field.getWidth() + 2;
    }

    public void setHeight(int height) {
        field.setHeight(height - 2);
    }

    @Override
    public int getHeight() {
        return field.getHeight() + 2;
    }

    public void setSize(int w, int h) {
        field.setWidth(w - 2);
        field.setHeight(h - 2);
    }

    @Override
    public void setPos(int x, int y) {
        field.setPosition(
                x + 1,
                y + 1
        );
    }

    @Override
    public int getX() {
        return field.getX() - 1;
    }

    @Override
    public int getY() {
        return field.getY() - 1;
    }

    public void setDisabled(boolean en) {
        enabled = !en;
        if (!en)
            field.setFocused(false);
    }

    public boolean isDisabled() {
        return !enabled;
    }

    public void enable() {
        enabled = true;
    }

    public void disable() {
        field.setFocused(false);
        enabled = false;
    }

    public void setVisible(boolean vi) {
        field.setVisible(vi);
    }

    public boolean isVisible() {
        return field.isVisible();
    }

    public void show() {
        field.setVisible(true);
    }

    public void hide() {
        field.setVisible(false);
    }

    public void setFocused(boolean val) {
        field.setFocused(val);
    }

    public boolean hasFocus() {
        return field.isFocused();
    }

    public void focus() {
        field.setFocused(true);
    }

    public void setTextColor(int color) {
        color |= 0xFF000000; // 26.x: alpha=0 colors are not rendered at all
        field.setTextColor(color);
        textColor = color;
    }

    public int getTextColor() {
        return textColor;
    }

    public void setDisabledTextColor(int color) {
        color |= 0xFF000000; // 26.x: alpha=0 colors are not rendered at all
        field.setTextColorUneditable(color);
        disabledColor = color;
    }

    public int getDisabledTextColor() {
        return disabledColor;
    }

    public EditBox getMcField() {
        return field;
    }

    public void addTextChangeListener(TextChangeListener l) {
        if(l != null && !listeners.contains(l))
            listeners.add(l);
    }

    public void removeTextChangeListener(TextChangeListener l) {
        listeners.remove(l);
    }

    @Override
    public void load(JsonOWrapper json) {
        super.load(json);
        field.setPosition(
                json.getInt("x", 0) + 1,
                json.getInt("y", 0) + 1
        );
        field.setWidth(json.getInt("width", 200) - 2);
        field.setHeight(json.getInt("height", 22) - 2);
        field.setValue(tr(json.getString("text", "")));
        field.setVisible(json.getBool("visible", true));
        field.setMaxLength(json.getInt("maxLength", 32));

        enabled = !json.getBool("disabled", false);
        textColor = json.getColor("textColor", DEFAULT_TEXT_COLOR) | 0xFF000000;
        disabledColor = json.getColor("disabledColor", DEFAULT_DISABLED_COLOR);

        field.setTextColor(textColor);
        field.setTextColorUneditable(disabledColor | 0xFF000000);
        setFocused(false);
    }

}
