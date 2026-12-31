/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */
package dev.svvagga.webhub.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.gui.controls.*;
import dev.svvagga.webhub.client.gui.style.Glass;
import dev.svvagga.webhub.utilities.serialization.Util;

public class GuiTabletAddress extends WDScreen {
    private final String initial;
    private TextField tfURL;
    private Button btnCancel, btnOk;
    private int x, y, w;
    private String error;

    public GuiTabletAddress(String url) {
        super(Component.translatable("webhub.ui.padAddress"));
        initial=url;
    }

    @Override public void init() {
        super.init();
        controls.clear();
        w = Math.min(364, width - 24);
        x = (width - w) / 2;
        y = (height - 116) / 2;
        String value = tfURL == null ? initial : tfURL.getText();
        tfURL = addControl(new TextField(x + 21, y + 39, w - 42, 12, value).setPlain());
        Glass.select(tfURL);
        btnCancel = addControl(new GlassButton(Glass.tr("cancel"), x + w - 178, y + 82, 76, 22, 0));
        btnOk = addControl(new GlassButton(Glass.tr("open"), x + w - 96, y + 82, 82, 22, 1));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        g.fill(0,0,width,height,0x80030A1C);
        Glass.panel(g,x,y,w,116);
        Glass.icon(g,"screen",x+21,y+17,0xFF8FDEFF);
        g.text(minecraft.font, Glass.tr("padAddress"), x+34,y+13,0xFFFFFFFF,false);
        Glass.field(g,x+14,y+33,w-28,24,tfURL.isFieldFocused());
        g.text(minecraft.font,Glass.tr(error == null ? "paste" : error),x+16,y+64,
                error == null ? 0xFFA8C9EC : 0xFFFFADB4,false);
        for (var ctrl : controls) ctrl.draw(g,mx,my,tick);
    }

    @GuiSubscribe public void onButtonClicked(Button.ClickEvent ev) {
        if (ev.getSource() == btnOk) submit();
        else if (ev.getSource() == btnCancel) onClose();
    }

    @GuiSubscribe public void onEnterPressed(TextField.EnterPressedEvent ev) { submit(); }

    @Override public boolean isForBlock(net.minecraft.core.BlockPos pos,dev.svvagga.webhub.utilities.data.BlockSide side){return false;}
    private void submit() {
        String url = Util.screenAddress(tfURL.getText());
        if (url == null || dev.svvagga.webhub.WebHub.isSiteBlacklisted(url)) {
            error = "invalid";
            Glass.select(tfURL);
            return;
        }
        if (!dev.svvagga.webhub.client.MinePad.navigate(url)) {
            error="invalid";
            return;
        }
        onClose();
    }
}
