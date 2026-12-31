/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-19: flat modern button used by the new GUIs (browser overlay,
 * settings hub, license notice). Keeps the vanilla widget for hit-testing
 * and sound, replaces the vanilla render with a clean flat look.
 */

package dev.svvagga.webhub.client.gui.controls;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.gui.style.WDIcons;
import dev.svvagga.webhub.client.gui.style.WDStyle;

public class StyledButton extends Button {

        /** 0 = normal, 1 = accent (primary), 2 = danger (close/decline), 3 = ok. */
        private int variant = 0;
        private int padW = 0;
        // beta-24: when set, a pixel-art icon replaces the text glyph - unicode
        // arrows/gears rendered at wildly different sizes through the unifont
        private String icon;

        public StyledButton(String text, int x, int y, int width) {
                super(text, x, y, width);
        }

        public StyledButton(String text, int x, int y, int width, int variant) {
                super(text, x, y, width);
                this.variant = variant;
        }

        public StyledButton setVariant(int variant) {
                this.variant = variant;
                return this;
        }

        public StyledButton setMinWidth(int padW) {
                this.padW = padW;
                return this;
        }

        /** beta-24: draw a WDIcons pixel-art icon instead of the text label. */
        public StyledButton setIcon(String icon) {
                this.icon = icon;
                return this;
        }

        public String getIcon() {
                return icon;
        }

        @Override
        public void setLabel(String label) {
                super.setLabel(label);

                if (padW > 0) {
                        int want = mc.font.width(getLabel()) + padW;
                        if (want > getWidth())
                                setWidth(want);
                }
        }

        @Override
        public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
                if (!isVisible())
                        return;

                boolean hovered = !isDisabled()
                        && mouseX >= getX() && mouseX < getX() + getWidth()
                        && mouseY >= getY() && mouseY < getY() + getHeight();

                String label = icon == null ? getLabel() : "";
                WDStyle.drawButton(poseStack, getX(), getY(), getWidth(), getHeight(),
                        label, hovered, isDisabled(), variant);

                if (icon != null) {
                        int scale = WDStyle.iconScale(getHeight());
                        // the play triangle leans left: nudge it right for optical centering
                        int dx = WDIcons.PLAY.equals(icon) ? 1 : 0;
                        WDIcons.draw(poseStack, icon,
                                getX() + getWidth() / 2 + dx,
                                getY() + getHeight() / 2,
                                scale,
                                WDStyle.buttonForeground(hovered, isDisabled(), variant));
                }
        }
}
