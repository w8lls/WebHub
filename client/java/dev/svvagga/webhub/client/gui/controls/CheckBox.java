/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui.controls;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import dev.svvagga.webhub.client.gui.loading.JsonOWrapper;

public class CheckBox extends BasicControl {

    public static final int WIDTH = 16;
    public static final int HEIGHT = 16;

    public static class CheckedEvent extends Event<CheckBox> {

        private final boolean checked;

        public CheckedEvent(CheckBox cb) {
            source = cb;
            checked = cb.checked;
        }

        public boolean isChecked() {
            return checked;
        }

    }

    private String label;
    private int labelW;
    private boolean checked;
    private java.util.List<String> tooltip;

    public CheckBox() {
        label = "";
    }

    public CheckBox(int x, int y, String label) {
        this.label = label;
        labelW = font.width(label);
        checked = false;
        this.x = x;
        this.y = y;
    }

    public CheckBox(int x, int y, String label, boolean val) {
        this.label = label;
        labelW = font.width(label);
        checked = val;
        this.x = x;
        this.y = y;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
        if(visible && mouseButton == 0 && !disabled) {
            if(mouseX >= x && mouseX <= x + WIDTH + 2 + labelW && mouseY >= y && mouseY < y + HEIGHT) {
                checked = !checked;
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                parent.actionPerformed(new CheckedEvent(this));
                
                return true;
            }
        }

        return false;
    }

    @Override
    public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
        if(visible) {
            boolean inside = !disabled && mouseX >= x && mouseX <= x + WIDTH + 2 + labelW && mouseY >= y && mouseY < y + HEIGHT;
            int edge = disabled ? 0xFF687383 : inside ? 0xFFFFFFFF : 0xFFB6CDDF;
            int bg = checked ? (disabled ? 0xFF596C78 : 0xFF0875AB) : 0xFF102232;
            poseStack.fill(x + 1, y + 1, x + 15, y + 15, edge);
            poseStack.fill(x + 2, y + 2, x + 14, y + 14, bg);
            if (checked) {
                for (int i = 0; i < 8; i++) {
                    int top = y + 10 - Math.abs(i - 2);
                    poseStack.fill(x + 4 + i, top, x + 5 + i, top + 2, 0xFFFFFFFF);
                }
            }
            poseStack.text(Minecraft.getInstance().font, label, x + WIDTH + 2, y + 4, inside ? 0xFF80E4FF : COLOR_WHITE, false);
        }
    }

    public void setLabel(String label) {
        this.label = label;
        labelW = font.width(label);
    }

    public String getLabel() {
        return label;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked) {
        this.checked = checked;
    }

    @Override
    public int getWidth() {
        return WIDTH + 2 + labelW;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void load(JsonOWrapper json) {
        super.load(json);
        label = tr(json.getString("label", ""));
        labelW = font.width(label);
        checked = json.getBool("checked", false);

        String tt = tr(json.getString("tooltip", ""));
        if(!tt.isEmpty()) {
            tooltip = Lists.newArrayList(tt.split("\\\\n"));
            parent.requirePostDraw(this);
        }
    }

    @Override
    public void postDraw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
        if(tooltip != null && !disabled && mouseX >= x && mouseX <= x + WIDTH + 2 + labelW && mouseY >= y && mouseY < y + HEIGHT)
            parent.drawTooltip(poseStack, tooltip, mouseX, mouseY);
    }

}
