/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 */
package dev.svvagga.webhub.client.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.gui.controls.*;
import dev.svvagga.webhub.client.gui.style.Glass;
import dev.svvagga.webhub.entity.ScreenBlockEntity;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.server_bound.C2SMessageScreenCtrl;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.Util;

public class GuiSetURL2 extends WDScreen {
    private final BlockPos origin;
    private final BlockSide screenSide;
    private final Vector3i remoteLocation;
    private final String initial;
    private TextField tfURL;
    private Button btnCancel, btnOk;
    private int x, y, w;
    private String error;

    public GuiSetURL2(ScreenBlockEntity te, BlockSide side, String url, Vector3i remote) {
        this(te.getBlockPos(), side, url, remote);
    }

    public GuiSetURL2(BlockPos origin, BlockSide side, String url, Vector3i remote) {
        super(Component.translatable("webhub.ui.address"));
        this.origin = origin;
        screenSide = side;
        remoteLocation = remote;
        initial = url;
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
        g.text(minecraft.font, Glass.tr("address"), x+34,y+13,0xFFFFFFFF,false);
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

    private void submit() {
        String url = Util.screenAddress(tfURL.getText());
        if (url == null || dev.svvagga.webhub.WebHub.isSiteBlacklisted(url)) {
            error = "invalid";
            Glass.select(tfURL);
            return;
        }
        if (minecraft.level == null || !(minecraft.level.getBlockEntity(origin) instanceof ScreenBlockEntity te)
                || te.getScreen(screenSide) == null) {
            error = "missing";
            tfURL.focus();
            return;
        }
        WDNetworkRegistry.INSTANCE.sendToServer(C2SMessageScreenCtrl.setURL(te,screenSide,url,remoteLocation));
        onClose();
    }

    @Override public boolean isForBlock(BlockPos bp, BlockSide side) {
        return remoteLocation != null && remoteLocation.equalsBlockPos(bp) || bp.equals(origin) && side == screenSide;
    }
}
