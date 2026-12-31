/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-19: smooth slider control for the settings hub (brightness, FPS,
 * volume, distances). Drag anywhere on the track; fires on every change so
 * settings apply live.
 */

package dev.svvagga.webhub.client.gui.controls;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.gui.style.WDStyle;

import java.util.function.Consumer;

public class StyledSlider extends BasicControl {

        private final float minV, maxV;
        private float value;
        private boolean dragging;
        private boolean hovered;
        private String label;
        private String valueSuffix = "";
        private Consumer<Float> onChange;
        private int valueDigits = 0;
        protected int width, height;

        /** height = 20 (track + knob); label is drawn above, value on the right. */
        public StyledSlider(int x, int y, int w, float min, float max, float value, String label) {
                super();
                this.x = x;
                this.y = y;
                this.width = w;
                this.height = 20;
                this.minV = min;
                this.maxV = max;
                this.value = value;
                this.label = label;
        }

        public StyledSlider setSuffix(String suffix) {
                this.valueSuffix = suffix;
                return this;
        }

        public StyledSlider setDigits(int digits) {
                this.valueDigits = digits;
                return this;
        }

        public StyledSlider onChange(Consumer<Float> onChange) {
                this.onChange = onChange;
                return this;
        }

        public float getValue() {
                return value;
        }

        public void setValue(float v, boolean fire) {
                float step = valueDigits == 0 ? 1f : 10f;
                float next = Math.clamp(Math.round(v * step) / step, minV, maxV);
                if (next == value) return;
                value = next;
                if (fire && onChange != null)
                        onChange.accept(value);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
                if (!visible || disabled || mouseButton != 0)
                        return false;

                if (inside(mouseX, mouseY)) {
                        dragging = true;
                        applyMouse(mouseX);
                        return true;
                }

                return false;
        }

        @Override
        public boolean mouseClickMove(double mouseX, double mouseY, int button, double dragX, double dragY) {
                if (dragging && !disabled) {
                        applyMouse(mouseX);
                        return true;
                }

                return false;
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int state) {
                if (dragging) {
                        dragging = false;
                        return true;
                }

                return false;
        }

        @Override
        public boolean mouseMove(double mouseX, double mouseY) {
                hovered = !disabled && inside(mouseX, mouseY);
                return false;
        }

        private boolean inside(double mx, double my) {
                return mx >= x && mx < x + width && my >= y - 2 && my < y + height + 2;
        }

        private void applyMouse(double mx) {
                float t = (float) ((mx - x - 3) / Math.max(1, width - 6));
                setValue(minV + (maxV - minV) * t, true);
        }

        @Override
        public int getWidth() {
                return width;
        }

        @Override
        public int getHeight() {
                return height;
        }

        @Override
        public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
                if (!visible)
                        return;

                float fraction = (value - minV) / (maxV - minV);
                int center=y+9;
                int knob=x+4+Math.round(Math.clamp(fraction,0f,1f)*(width-8));
                poseStack.fill(x,center-2,x+width,center+2,0xFF324769);
                poseStack.fill(x,center-2,knob,center+2,0xFF55C0FD);
                dev.svvagga.webhub.client.gui.style.Glass.round(poseStack,knob-5,center-6,10,12,hovered||dragging?0xFF91F8FF:0xFF7AA6CE);
                dev.svvagga.webhub.client.gui.style.Glass.round(poseStack,knob-4,center-5,8,10,0xFFF2FAFF);

                // beta-23 fix: the value is always drawn fully, the label is
                // ellipsized to the remaining space - the two can no longer
                // overlap at narrow sliders / long translations
                String val = String.format("%." + valueDigits + "f", value) + valueSuffix;
                int vw = mc.font.width(val);
                int room = width - vw - 8;
                String lbl = label;
                if (lbl != null && !lbl.isEmpty()) {
                        if (mc.font.width(lbl) > room) {
                                while (lbl.length() > 1 && mc.font.width(lbl + "...") > room)
                                        lbl = lbl.substring(0, lbl.length() - 1);
                                lbl = lbl + "...";
                        }

                        poseStack.text(mc.font, lbl, x, y - 10, disabled ? WDStyle.TEXT_DIM : WDStyle.TEXT, false);
                }

                poseStack.text(mc.font, val, x + width - vw, y - 10, WDStyle.ACCENT, false);
        }

        public void setLabel(String label) {
                this.label = label;
        }
}
