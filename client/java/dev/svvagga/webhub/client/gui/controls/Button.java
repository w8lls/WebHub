/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui.controls;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import dev.svvagga.webhub.client.gui.loading.JsonOWrapper;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

public class Button extends Control {

    protected final net.minecraft.client.gui.components.Button btn;
    protected boolean selected = false;
    protected boolean shiftDown = false;
    protected int originalColor = 0;
    protected int shiftColor = 0;

    public static class ClickEvent extends Event<Button> {

        private final boolean shiftDown;

        public ClickEvent(Button btn) {
            source = btn;
            shiftDown = btn.shiftDown;
        }

        public boolean isShiftDown() {
            return shiftDown;
        }

    }
    
    public Button() {
        btn = net.minecraft.client.gui.components.Button.builder(Component.nullToEmpty(""), a -> {})
                .bounds(0, 0, 0, 0)
                .build();
    }

    public Button(String text, int x, int y, int width) {
        btn = net.minecraft.client.gui.components.Button.builder(Component.nullToEmpty(text), a -> {})
                .bounds(x, y, width, 20)
                .build();
    }

    public Button(String text, int x, int y) {
        btn = net.minecraft.client.gui.components.Button.builder(Component.nullToEmpty(text), a -> {})
                .bounds(0, 0, x, y)
                .build();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        if(mouseButton == 0 && btn.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(mouseButton, 0)), false)) {
            selected = true;
            btn.playDownSound(mc.getSoundManager());

            if(!onClick())
                parent.actionPerformed(new ClickEvent(this));
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int state) {
        if(selected && state == 0) {
            btn.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(mouseX, mouseY, new net.minecraft.client.input.MouseButtonInfo(state, 0)));
            selected = false;

            return true;
        }

        return true;
    }

    @Override
    public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
        btn.extractRenderState(poseStack, mouseX, mouseY, ptt);
    }

    public void setLabel(String label) {
        btn.setMessage(Component.nullToEmpty(label));
    }

    public String getLabel() {
        return btn.getMessage().getString();
    }

    public void setWidth(int width) {
        btn.setWidth(width);
    }

    public void setHeight(int height) {
        btn.setHeight(height);
    }

    @Override
    public int getWidth() {
        return btn.getWidth();
    }

    @Override
    public int getHeight() {
        return btn.getHeight();
    }

    @Override
    public void setPos(int x, int y) {
        btn.setPosition(x, y);
    }

    @Override
    public int getX() {
        return btn.getX();
    }

    @Override
    public int getY() {
        return btn.getY();
    }

    public net.minecraft.client.gui.components.Button getMcButton() {
        return btn;
    }

    public void setDisabled(boolean dis) {
        btn.active = !dis;
    }

    public boolean isDisabled() {
        return !btn.active;
    }

    public void enable() {
        btn.active = true;
    }

    public void disable() {
        btn.active = false;
    }

    public void setVisible(boolean visible) {
        btn.visible = visible;
    }

    public boolean isVisible() {
        return btn.visible;
    }

    public void show() {
        btn.visible = true;
    }

    public void hide() {
        btn.visible = false;
    }

    @Override
    public boolean keyUp(int key, int scanCode, int modifiers) {
        if(key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            shiftDown = false;
            return true;
        }

        return false;
    }

    @Override
    public boolean keyDown(int key, int scanCode, int modifiers) {
        if(key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            shiftDown = true;
            return true;
        }

        return false;
    }

    public void setTextColor(int color) {
        originalColor = color;
    }

    public int getTextColor() {
        return originalColor;
    }

    public void setShiftTextColor(int shiftColor) {
        this.shiftColor = shiftColor;
    }

    public int getShiftTextColor() {
        return shiftColor;
    }

    @Override
    public void load(JsonOWrapper json) {
        super.load(json);
        btn.setPosition(
                json.getInt("x", 0),
                json.getInt("y", 0)
        );
        btn.setWidth(json.getInt("width", 200));
        btn.setHeight(json.getInt("height", 20));
        btn.setMessage(Component.nullToEmpty(tr(json.getString("label", btn.getMessage().getContents().toString()))));
        btn.active =  json.getBool("active", btn.active);
        btn.visible = json.getBool("visible", btn.visible);

        originalColor = json.getColor("color", originalColor);
        shiftColor = json.getColor("shiftColor", shiftColor);
            }

    protected boolean onClick() {
        return false;
    }

}
