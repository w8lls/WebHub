/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.client.gui.controls;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.svvagga.webhub.client.gui.loading.JsonOWrapper;
import dev.svvagga.webhub.utilities.data.Bounds;

import java.util.Arrays;

public class ControlGroup extends Container {

    private int width;
    private int height;
    private String label;
    private int labelW;
    private int labelColor = COLOR_WHITE;
    private boolean labelShadowed = true;

    public ControlGroup() {
        width = 100;
        height = 100;
        label = "";
        paddingX = 8;
        paddingY = 8;
    }

    public ControlGroup(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        width = w;
        height = h;
        paddingX = 8;
        paddingY = 8;
        label = "";
        labelW = 0;
    }

    public ControlGroup(int x, int y, int w, int h, String label) {
        this.x = x;
        this.y = y;
        width = w;
        height = h;
        this.label = label;
        this.labelW = font.width(label);
        paddingX = 8;
        paddingY = 8;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public int getHeight() {
        return height;
    }

    public void setSize(int w, int h) {
        width = w;
        height = h;
    }

    public void setLabel(String label) {
        this.label = label;
        labelW = font.width(label);
    }

    public String getLabel() {
        return label;
    }

    public int getLabelColor() {
        return labelColor;
    }

    public void setLabelColor(int labelColor) {
        this.labelColor = labelColor;
    }

    public boolean isLabelShadowed() {
        return labelShadowed;
    }

    public void setLabelShadowed(boolean labelShadowed) {
        this.labelShadowed = labelShadowed;
    }

    @Override
    public void draw(GuiGraphicsExtractor poseStack, int mouseX, int mouseY, float ptt) {
        super.draw(poseStack, mouseX, mouseY, ptt);

        if(visible) {
            int gcol = 0xFF808080;
            double x1 = x + 4.0;
            double y1 = y + 4.0;
            double x2 = x + width - 4.0;
            double y2 = y + height - 4.0;
            double lw = labelW + 12.0;

            if(labelW == 0) {
                poseStack.fill((int) x1, (int) (y1 + 1.0), (int) x2, (int) y1, gcol);
            } else {
                poseStack.fill((int) x1, (int) (y1 + 1.0), (int) (x1 + 8.0), (int) y1, gcol);
                poseStack.fill((int) (x1 + lw), (int) (y1 + 1.0), (int) x2, (int) y1, gcol);
            }

            poseStack.fill((int) x1, (int) y2, (int) x2, (int) (y2 - 1.0), gcol);
            poseStack.fill((int) x1, (int) y2, (int) (x1 + 1.0), (int) y1, gcol);
            poseStack.fill((int) (x2 - 1.0), (int) y2, (int) x2, (int) y1, gcol);


            if(labelW != 0)
                poseStack.text(Minecraft.getInstance().font, label, x + 10 + 4, y, labelColor, labelShadowed);
        }
    }

    public void pack() {
        Bounds bounds = findBounds(childs);
        for(Control ctrl : childs)
            ctrl.setPos(ctrl.getX() - bounds.minX, ctrl.getY() - bounds.minY);

        width = bounds.getWidth() + paddingX * 2;
        height = bounds.getHeight() + paddingY * 2;
    }

    @Override
    public void unfocus() {
        for (Control control : childs) {
            control.unfocus();
        }
    }

    @Override
    public void load(JsonOWrapper json) {
        super.load(json);
        width = json.getInt("width", 100);
        height = json.getInt("height", 100);
        label = tr(json.getString("label", ""));
        labelW = font.width(label);
        labelColor = json.getColor("labelColor", COLOR_WHITE);
        labelShadowed = json.getBool("labelShadowed", true);

        if(json.getBool("pack", false))
            pack();
    }

}
