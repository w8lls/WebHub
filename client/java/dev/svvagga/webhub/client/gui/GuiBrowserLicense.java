/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-18/19: the security notice / license screen shown BEFORE the standalone
 * ("Steam-like") built-in browser opens for the first time. The acceptance
 * flag is stored in the client config; the notice explains what is
 * protected (engine-level scheme guard, no credential prompts, local-only
 * traffic) and under which licenses everything ships.
 * beta-19: styled panel, header with a shield accent, scrollable body.
 */

package dev.svvagga.webhub.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.client.gui.controls.Button;
import dev.svvagga.webhub.client.gui.controls.Control;
import dev.svvagga.webhub.client.gui.controls.StyledButton;
import dev.svvagga.webhub.client.gui.style.WDStyle;

import java.util.ArrayList;
import java.util.List;

public class GuiBrowserLicense extends WDScreen {

        private StyledButton btnAccept;
        private StyledButton btnCancel;

        // scrollable body state
        private final List<String> lines = new ArrayList<>();
        private int scrollOffset;
        private int bodyX, bodyY, bodyW, bodyH, lineH;
        private boolean draggingScrollbar;
        private int dragStartY, dragStartScroll;

        public GuiBrowserLicense() {
                super(Component.nullToEmpty(null));
        }

        @Override
        public void init() {
                super.init();
                controls.clear();

                lines.clear();
                for (int i = 1; i <= 10; i++) {
                        String key = "$webhub.gui.browser.lic" + i;
                        String tr = Control.tr(key);
                        if (tr != null && !tr.equals(key))
                                lines.addAll(wrap(tr, Math.min(440, width - 60)));
                }

                int bw = Math.min(500, width - 24);
                int bh = Math.min(260, height - 40);
                int bx = (width - bw) / 2;
                int by = (height - bh) / 2;

                lineH = 11;
                bodyX = bx + 14;
                bodyY = by + 30;
                bodyW = bw - 28;
                bodyH = bh - 30 - 34;

                int btnW = 160;
                btnAccept = addControl(new StyledButton(Control.tr("$webhub.gui.browser.licAccept"), bx + bw / 2 - btnW - 6, by + bh - 26, btnW).setVariant(3));
                btnCancel = addControl(new StyledButton(Control.tr("$webhub.gui.browser.licDecline"), bx + bw / 2 + 6, by + bh - 26, btnW).setVariant(2));
        }

        private List<String> wrap(String text, int maxW) {
                List<String> out = new ArrayList<>();
                net.minecraft.client.gui.Font font = Minecraft.getInstance().font;

                for (String para : text.split("\n")) {
                        if (font.width(para) <= maxW) {
                                out.add(para);
                                continue;
                        }

                        StringBuilder cur = new StringBuilder();
                        for (String word : para.split(" ")) {
                                String test = cur.length() == 0 ? word : cur + " " + word;
                                if (font.width(test) > maxW && cur.length() > 0) {
                                        out.add(cur.toString());
                                        cur = new StringBuilder(word);
                                } else {
                                        cur = new StringBuilder(test);
                                }
                        }

                        if (cur.length() > 0)
                                out.add(cur.toString());
                }

                return out;
        }

        private int maxScroll() {
                return Math.max(0, lines.size() * lineH - bodyH);
        }

        @Override
        public boolean isInGameUi() {
                return true; // own backdrop, no vanilla blur
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor gg, int mouseX, int mouseY, float ptt) {
                WDStyle.tickSpinner();
                gg.fill(0, 0, width, height, 0x90080C10);

                int bw = Math.min(500, width - 24);
                int bh = Math.min(260, height - 40);
                int bx = (width - bw) / 2;
                int by = (height - bh) / 2;

                WDStyle.drawPanelWithHeader(gg, bx, by, bw, bh, 22);

                // title + shield accent
                String title = Control.tr("$webhub.gui.browser.licTitle");
                int tw = minecraft.font.width(title);
                gg.text(minecraft.font, title, bx + (bw - tw) / 2, by + 8, WDStyle.ACCENT, false);

                // body
                gg.fill(bodyX - 1, bodyY - 1, bodyX + bodyW + 1, bodyY + bodyH + 1, 0xFF20262E);
                gg.enableScissor(bodyX, bodyY, bodyX + bodyW, bodyY + bodyH);

                int maxS = maxScroll();
                if (scrollOffset > maxS)
                        scrollOffset = maxS;
                if (scrollOffset < 0)
                        scrollOffset = 0;

                int y = bodyY - scrollOffset;
                for (String line : lines) {
                        if (y + lineH >= bodyY && y <= bodyY + bodyH) {
                                boolean dim = line.startsWith("  ");
                                gg.text(minecraft.font, line, bodyX + (dim ? 10 : 0), y, dim ? WDStyle.TEXT_DIM : WDStyle.TEXT, false);
                        }
                        y += lineH;
                }

                gg.disableScissor();

                // scrollbar when needed
                if (maxS > 0) {
                        int barH = Math.max(20, bodyH * bodyH / (lines.size() * lineH));
                        int barY = bodyY + (bodyH - barH) * scrollOffset / maxS;
                        gg.fill(bodyX + bodyW + 2, bodyY, bodyX + bodyW + 4, bodyY + bodyH, 0xFF20262E);
                        gg.fill(bodyX + bodyW + 2, barY, bodyX + bodyW + 4, barY + barH, WDStyle.ACCENT_DIM);
                }

                for (Control ctrl : controls)
                        ctrl.draw(gg, mouseX, mouseY, ptt);
        }

        /**************************************** INPUT ****************************************/

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
                scrollOffset -= (int) (verticalAmount * lineH * 3);
                if (scrollOffset < 0) scrollOffset = 0;
                if (scrollOffset > maxScroll()) scrollOffset = maxScroll();
                return true;
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
                draggingScrollbar = false;
                return super.mouseClicked(event, doubled);
        }

        @Override
        public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
                draggingScrollbar = false;
                return super.mouseReleased(event);
        }

        @GuiSubscribe
        public void onClick(Button.ClickEvent ev) {
                if (ev.getSource() == btnAccept) {
                        ClientConfig.browserLicenseAccepted = true;
                        ClientConfig.save();

                        // open the browser right away (the acceptance is remembered)
                        Minecraft mc = Minecraft.getInstance();
                        if (titleParent!=null) mc.setScreen(new GuiBrowserOverlay().fromTitle(titleParent));
                        else if (!dev.svvagga.webhub.client.MinePad.accepted()) mc.setScreen(new GuiBrowserOverlay());
                } else if (ev.getSource() == btnCancel) {
                        onClose();
                }
        }

        @Override
        public boolean isForBlock(net.minecraft.core.BlockPos bp, dev.svvagga.webhub.utilities.data.BlockSide side) {
                return false;
        }
}
