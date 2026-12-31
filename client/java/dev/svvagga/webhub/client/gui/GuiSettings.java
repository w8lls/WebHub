/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * Local display settings, personal browser preferences and bookmarks.
 */

package dev.svvagga.webhub.client.gui;

import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.client.TabletAudio;
import dev.svvagga.webhub.client.gui.controls.Button;
import dev.svvagga.webhub.client.gui.controls.CheckBox;
import dev.svvagga.webhub.client.gui.controls.Control;
import dev.svvagga.webhub.client.gui.controls.Label;
import dev.svvagga.webhub.client.gui.controls.StyledButton;
import dev.svvagga.webhub.client.gui.controls.StyledSlider;
import dev.svvagga.webhub.client.gui.controls.TextField;
import dev.svvagga.webhub.client.gui.style.WDStyle;
import dev.svvagga.webhub.client.gui.style.Glass;
import dev.svvagga.webhub.client.gui.controls.GlassButton;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;

import java.util.ArrayList;
import java.util.List;

public class GuiSettings extends WDScreen {

        private static final String[] TAB_KEYS = {
                "webhub.gui.settings.tab.screens",
                "webhub.gui.settings.tab.browser",
                "webhub.gui.settings.tab.help", "webhub.ui.bookmarks", "webhub.ui.tablets"
        };

        // remembered between opens, so the hub reopens on the last tab
        private static int lastTab = 0;

        private StyledSlider slBrightness, slContrast, slFps, slVolume, slLoadDist, slKeepAlive, slScale;
        private CheckBox cbSmooth, cbSrgb, cbKbCam, cbSwap;
        private TextField tfHome;
        private CheckBox cbCompact, cbFocus;
        private final List<Button> savedLinks=new ArrayList<>(), deleteLinks=new ArrayList<>();
        private List<String> favorites;
        private final List<String> tips=new ArrayList<>();
        private Button prev, next, clearSessions;
        private boolean confirmClear;
        private int page, pages, linesPerPage;
        private boolean rebuild;
        private Button resolution;
        private CheckBox cbPublic;
        private StyledSlider zoom;
        private static final int[] WIDTHS={0,960,1280,1600,1920,2560,3840};
        private String resolutionLabel(){
            return Glass.tr("resolution")+" · "+(ClientConfig.personalWidth==0 ? Glass.tr("native") : ClientConfig.personalWidth+" px");
        }
        private StyledSlider radius,preload,unload,tabletLimit;
        private Button btnHomeReset, btnBrowser, btnLicense, btnDone;
        private final StyledButton[] tabButtons = new StyledButton[TAB_KEYS.length];
        private int panelX, panelY, panelW, panelH;
        private int tab;
        // a click handler rebuilds the control list; do it OUTSIDE the input
        // loop (the GUI iterates the controls array while dispatching events)
        private int pendingTab = -1;

        // beta-24: every tip/hint the browsers and the WebOS page used to show
        private static final String[] HELP_KEYS = {
                "webhub.gui.help.1",
                "webhub.gui.help.2",
                "webhub.gui.help.3",
                "webhub.gui.help.4",
                "webhub.gui.help.5",
                "webhub.gui.help.6",
                "webhub.gui.help.7",
                "webhub.gui.help.8",
                "webhub.gui.help.9"
        };

        public GuiSettings() {
                super(Component.nullToEmpty(null));
        }

        @Override
        public void init() {
                saveHome();
                super.init();
                controls.clear();
                pendingTab = -1;

                // beta-24: clear stale per-tab references - a field that only
                // exists on one tab must not be drawn on another
                slBrightness = slContrast = slFps = slVolume = slLoadDist = slKeepAlive = slScale = null;
                cbSmooth = cbSrgb = cbKbCam = cbSwap = null;
                tfHome = null;
                btnHomeReset = null;

                tab = Math.max(0, Math.min(TAB_KEYS.length - 1, lastTab));

                panelW = Math.min(442, width - 12);
                panelH = Math.min(246, height - 8);
                panelX = (width-panelW)/2;
                panelY = (height-panelH)/2;
                savedLinks.clear(); deleteLinks.clear(); tips.clear();
                cbCompact=cbFocus=null;
                btnLicense=prev=next=clearSessions=null;
                confirmClear=false;
                rebuild=false;cbPublic=null;radius=preload=unload=tabletLimit=null;resolution=null;zoom=null;
                int x=panelX+16, w=panelW-32;
                int tabY=panelY+26, tabW=(panelW-26)/TAB_KEYS.length;
                for (int i=0;i<TAB_KEYS.length;i++) {
                    int order = i==2 ? 4 : i==4 ? 2 : i;
                    tabButtons[i]=addControl(new GlassButton(Control.tr("$"+TAB_KEYS[i]),
                        panelX+9+order*(tabW+2),tabY,tabW,20,i==tab?1:3));
                }
                int halfW=(w-18)/2;
                int col2=x+halfW+18;
                int pitch = panelH>=234?32:27;
                int y = panelY+65;
                if (tab == 0) {
                        addControl(new SectionLabel(x, y, w, Control.tr("$webhub.gui.settings.section.display")));
                        y += 11;

                        slBrightness = addControl(new StyledSlider(x, y + 10, halfW, 0, 300, ClientConfig.screenBrightness,
                                Control.tr("$webhub.gui.settings.brightness")).setSuffix("%").setDigits(0));
                        slBrightness.onChange(v -> {
                                ClientConfig.screenBrightness = Math.round(v);
                                applyLive();
                        });

                        // beta-22: shader contrast of the screen picture
                        slContrast = addControl(new StyledSlider(col2, y + 10, halfW, 100, 200, ClientConfig.screenContrast,
                                Control.tr("$webhub.gui.settings.contrast")).setSuffix("%").setDigits(0));
                        slContrast.onChange(v -> {
                                ClientConfig.screenContrast = Math.round(v);
                                applyLive();
                        });
                        y += pitch;

                        slLoadDist = addControl(new StyledSlider(x, y + 10, halfW, 4, 128, (float) ClientConfig.loadDistance,
                                Control.tr("$webhub.gui.settings.loaddist")).setSuffix(" blk").setDigits(0));
                        slLoadDist.onChange(v -> {
                                ClientConfig.loadDistance = v;
                                ClientConfig.unloadDistance = v + 2.0;
                                applyLive();
                        });

                        slKeepAlive = addControl(new StyledSlider(col2, y + 10, halfW, 0, 32, ClientConfig.keepAliveScreens,
                                Control.tr("$webhub.gui.settings.keepalive")).setDigits(0));
                        slKeepAlive.onChange(v -> {
                                ClientConfig.keepAliveScreens = Math.round(v);
                                ((dev.svvagga.webhub.client.ClientProxy)dev.svvagga.webhub.WebHub.PROXY).trimCache();
                                applyLive();
                        });
                        y += pitch;

                        cbSmooth = addControl(new CheckBox(x, y, Control.tr("$webhub.gui.settings.smooth"), ClientConfig.screenSmooth));
                        cbSrgb = addControl(new CheckBox(col2, y, Control.tr("$webhub.gui.settings.srgb"), ClientConfig.screenSRGB));
                        y += 20;

                        cbKbCam = addControl(new CheckBox(x, y, Control.tr("$webhub.gui.settings.kbcam"), ClientConfig.Input.keyboardCamera));
                        cbSwap = addControl(new CheckBox(col2, y, Control.tr("$webhub.gui.settings.swap"), ClientConfig.Input.switchButtons));
                    slScale=addControl(new StyledSlider(x,y+28,w,0.5f,2.0f,(float)ClientConfig.browserScale,
                                Glass.tr("wallQuality")).setSuffix("x").setDigits(1));
                        slScale.onChange(v->{
                            double next=Math.round(v*10)/10.0;
                            if(next==ClientConfig.browserScale)return;
                            ClientConfig.browserScale=next;
                            dev.svvagga.webhub.client.renderers.ScreenRenderer.resizeAllForQuality();
                        });
                } else if (tab == 1) {
                        y=panelY+59;
                        pitch=panelH>=234?31:26;
                        slFps = addControl(new StyledSlider(x, y + 10, halfW, 5, 120, ClientConfig.browserFPS,
                                Control.tr("$webhub.gui.settings.fps")).setSuffix(" fps").setDigits(0));
                        slFps.onChange(v -> {
                                ClientConfig.browserFPS = Math.round(v);
                                applyLive();
                        });

                        slVolume = addControl(new StyledSlider(col2, y + 10, halfW, 0, 100, ClientConfig.browserVolume,
                                Control.tr("$webhub.gui.settings.volume")).setSuffix("%").setDigits(0));
                        slVolume.onChange(v -> {
                                ClientConfig.browserVolume = Math.round(v);
                                // Apply shared PCM gain and private page volume locally.
                                WDPageInjectorProxy.applyVolumeToAll();
                                applyLive();
                        });
                        y += pitch;

                        resolution=addControl(new GlassButton(resolutionLabel(),x,y+1,halfW,21,0));
                        zoom=addControl(new StyledSlider(col2,y+10,halfW,50,250,ClientConfig.personalZoom,
                                Glass.tr("zoom")).setSuffix("%").setDigits(0));
                        zoom.onChange(v->{
                            int next=Math.round(v);
                            if(next==ClientConfig.personalZoom)return;
                            ClientConfig.personalZoom=next;
                            dev.svvagga.webhub.client.OverlayBrowser.selected().applyPreferences();
                        });
                        y+=pitch;
                        cbCompact=addControl(new CheckBox(x,y,Glass.tr("compact"), ClientConfig.compactToolbar));
                        cbFocus=addControl(new CheckBox(col2,y,Glass.tr("focus"), ClientConfig.focusAddress));
                        int row=y+19;
                        int labelWidth=minecraft.font.width(Control.tr("$webhub.gui.settings.home"))+10;
                        addControl(new Label(x,row+6,Control.tr("$webhub.gui.settings.home")));
                        tfHome=addControl(new TextField(x+labelWidth,row+5,w-labelWidth-63,12,ClientConfig.browserHome).setPlain());
                        btnHomeReset=addControl(new GlassButton(Glass.tr("reset"),x+w-54,row,54,21,0));
                } else if(tab==4){
                        ClientConfig.normalizeTablets();
                        cbPublic=addControl(new CheckBox(x,y-6,Glass.tr("padPublic"),ClientConfig.tabletPublic));
                        addControl(new Label(x,y+11,Glass.tr("padHint")));
                        radius=addControl(new StyledSlider(x,y+42,halfW,4,16,ClientConfig.tabletRadius,Glass.tr("padReach")).setDigits(0));
                        tabletLimit=addControl(new StyledSlider(col2,y+42,halfW,1,8,ClientConfig.tabletLimit,Glass.tr("padLimit")).setDigits(0));
                        preload=addControl(new StyledSlider(x,y+78,halfW,16,80,ClientConfig.tabletPreload,Glass.tr("padLoad")).setDigits(0));
                        unload=addControl(new StyledSlider(col2,y+78,halfW,17,96,ClientConfig.tabletUnload,Glass.tr("padUnload")).setDigits(0));
                        radius.onChange(v->{ClientConfig.tabletRadius=Math.round(v);ClientConfig.save();});
                        tabletLimit.onChange(v->{ClientConfig.tabletLimit=Math.round(v);ClientConfig.save();});
                        preload.onChange(v->{
                            ClientConfig.tabletPreload=Math.round(v);
                            ClientConfig.save();
                            unload.setValue(ClientConfig.tabletUnload,false);
                        });
                        unload.onChange(v->{
                            ClientConfig.tabletUnload=Math.round(v);
                            ClientConfig.save();
                            unload.setValue(ClientConfig.tabletUnload,false);
                        });
                } else if (tab==3) {
                        favorites=Bookmarks.all();
                        pages=Math.max(1,(favorites.size()+3)/4);
                        page=Math.clamp(page,0,pages-1);
                        addControl(new SectionLabel(x,y,w,Glass.tr("personal")));
                        for(int i=page*4;i<Math.min(favorites.size(),page*4+4);i++){
                            int row=y+10+24*(i%4);
                            savedLinks.add(addControl(new GlassButton(favorites.get(i),x,row,w-64,21,0)));
                            deleteLinks.add(addControl(new GlassButton(Glass.tr("delete"),x+w-60,row,60,21,2)));
                        }
                } else {
                        for(String key:HELP_KEYS) tips.addAll(wrapLine(Control.tr("$"+key),w-14));
                        linesPerPage=(panelH-122)/12;
                        pages=Math.max(1,(tips.size()+linesPerPage-1)/linesPerPage);
                        page=Math.clamp(page,0,pages-1);
                }
                int btnY=panelY+panelH-31;
                if((tab==2 || tab==3) && pages>1) {
                    prev=addControl(new GlassButton(Glass.tr("prev"),x,btnY-28,62,18,0));
                    next=addControl(new GlassButton(Glass.tr("next"),x+w-70,btnY-28,70,18,0));
                    prev.setDisabled(page==0); next.setDisabled(page==pages-1);
                }
                if(tab==3)clearSessions=addControl(new GlassButton(Glass.tr("clearSessions"),x+66,btnY-28,w-140,18,2));
                if(tab==2) btnLicense=addControl(new GlassButton(Control.tr("$webhub.gui.settings.license"),
                        x+68,btnY-28,w-144,18,0));
                int bw=(w-8)/2;
                btnBrowser=addControl(new GlassButton(Control.tr("$webhub.gui.settings.openbrowser"),x,btnY,bw,22,0));
                btnDone=addControl(new GlassButton(Control.tr("$webhub.gui.settings.done"),x+bw+8,btnY,bw,22,1));
        }

        /** Small helper so the layout does not need a static import. */
        private static final class WDPageInjectorProxy {
                static void applyVolumeToAll() {
                        dev.svvagga.webhub.utilities.browser.WDPageInjector.applyVolumeToAll();
                }
        }

        /** Dim section caption with a separator line. */
        private static class SectionLabel extends Control {
                private final String text;
                private final int x, y, w;

                SectionLabel(int x, int y, int w, String text) {
                        this.x = x;
                        this.y = y;
                        this.w = w;
                        this.text = text;
                }

                @Override
                public void draw(net.minecraft.client.gui.GuiGraphicsExtractor gg, int mouseX, int mouseY, float ptt) {
                        gg.text(mc.font, text, x, y - 5, 0xFF92DAFF, false);
                        gg.fill(x+mc.font.width(text)+7,y-1,x+w,y,0x44496D9C);
                }

                @Override
                public int getX() { return x; }

                @Override
                public int getY() { return y; }

                @Override
                public int getWidth() { return w; }

                @Override
                public int getHeight() { return 2; }

                @Override
                public void setPos(int x, int y) {
                        // positioned at build time
                }
        }

        /** beta-24 self-test hook: switch tabs programmatically (WD_GUITEST). */
        public void debugSwitchTab(int t) {
                pendingTab = Math.max(0, Math.min(TAB_KEYS.length - 1, t));
        }

        /**************************************** APPLY ****************************************/

        private void applyLive() {
                // browser FPS applies live (the repaint throttle is a static value)
                int fps = Math.max(5, Math.min(120, ClientConfig.browserFPS));
                WDClientBrowser.minFrameIntervalMs = Math.max(0, 1000 / fps);

                // beta-22: brightness/contrast live in the screen shader pipeline
                // (baked as #defines) - bump the epoch so it rebuilds once
                

                // load distance: recompute cached squared distances exactly like
                // at config load (mirror-sync aware)
                ClientConfig.postLoad();
        }

        private void saveHome() {
                if (tfHome == null)
                        return;

                String home = tfHome.getText() == null ? "" : tfHome.getText().trim();
                ClientConfig.browserHome = home;
        }

        /**************************************** EVENTS ****************************************/

        @Override
        public void removed() {
                super.removed();
                saveHome();
                ClientConfig.save();
        }

        @Override
        public void tick() {
                super.tick();

                // deferred tab switch: a click handler may not mutate the
                // control list while the input loop is walking it
                if(rebuild) { init(); return; }
                if (pendingTab >= 0 && pendingTab != tab) {
                        page=0;
                        lastTab = pendingTab;
                        tab = pendingTab;
                        pendingTab = -1;
                        saveHome();
                        controls.clear();
                        init();
                }
        }

        @GuiSubscribe
        public void onClick(Button.ClickEvent ev) {
                for (int i = 0; i < tabButtons.length; i++) {
                        if (ev.getSource() == tabButtons[i]) {
                                pendingTab = i;
                                return;
                        }
                }

                if (ev.getSource()==prev || ev.getSource()==next) {
                        page+=ev.getSource()==prev?-1:1;
                        rebuild=true;
                        return;
                }
                int idx=savedLinks.indexOf(ev.getSource());
                if (idx>=0) {
                        if(ClientConfig.browserLicenseAccepted) minecraft.setScreen(new GuiBrowserOverlay(favorites.get(page*4+idx)));
                        else minecraft.setScreen(new GuiBrowserLicense());
                        return;
                }
                idx=deleteLinks.indexOf(ev.getSource());
                if(idx>=0) {
                        Bookmarks.toggle(favorites.get(page*4+idx));
                        rebuild=true;
                        return;
                }
                if(ev.getSource()==resolution){
                        idx=0;
                        while(idx<WIDTHS.length && WIDTHS[idx]<=ClientConfig.personalWidth)idx++;
                        ClientConfig.personalWidth=WIDTHS[idx%WIDTHS.length];
                        resolution.setLabel(resolutionLabel());
                        dev.svvagga.webhub.client.OverlayBrowser.selected().applyPreferences();
                        ClientConfig.save();
                        return;
                }
                if (ev.getSource() == btnBrowser) {
                        saveHome();

                        // same flow as the keybind: license notice first, then the browser
                        if (ClientConfig.browserLicenseAccepted)
                                minecraft.setScreen(new GuiBrowserOverlay());
                        else
                                minecraft.setScreen(new GuiBrowserLicense());

                        return;
                }

                if (ev.getSource()==clearSessions) {
                        if(!confirmClear){
                                confirmClear=true;
                                clearSessions.setLabel(Glass.tr("confirmClear"));
                        }else{
                                dev.svvagga.webhub.client.OverlayBrowser.clearSiteData();
                                onClose();
                        }
                        return;
                }
                if (ev.getSource() == btnLicense) {
                        minecraft.setScreen(new GuiBrowserLicense());
                        return;
                }

                if (ev.getSource() == btnHomeReset) {
                        tfHome.setText("");
                        ClientConfig.browserHome = "";
                        ClientConfig.save();
                        return;
                }

                if (ev.getSource() == btnDone) {
                        onClose();
                }
        }

        @GuiSubscribe
        public void onChecked(CheckBox.CheckedEvent ev) {
                if (ev.getSource()==cbPublic){
                        ClientConfig.tabletPublic=ev.isChecked();
                        if(!ClientConfig.tabletPublic)TabletAudio.stop();
                } else if (ev.getSource()==cbCompact)
                        ClientConfig.compactToolbar=ev.isChecked();
                else if (ev.getSource()==cbFocus)
                        ClientConfig.focusAddress=ev.isChecked();
                else if (ev.getSource() == cbSmooth)
                        ClientConfig.screenSmooth = ev.isChecked();
                else if (ev.getSource() == cbSrgb)
                        ClientConfig.screenSRGB = ev.isChecked();
                else if (ev.getSource() == cbKbCam)
                        ClientConfig.Input.keyboardCamera = ev.isChecked();
                else if (ev.getSource() == cbSwap)
                        ClientConfig.Input.switchButtons = ev.isChecked();
                else
                        return;

                if (ev.getSource() == cbSmooth || ev.getSource() == cbSrgb)
                        dev.svvagga.webhub.client.renderers.ScreenRenderer.refreshTextures();
                ClientConfig.save();
        }

        /**************************************** RENDER ****************************************/

        @Override
        public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int mouseX, int mouseY, float ptt) {
                var g=graphics;
                int x=panelX,y=panelY,w=panelW,h=panelH;
                g.fillGradient(0,0,width,height,0x8B05112D,0xBE0B0924);
                Glass.panel(g,x,y,w,h);
                Glass.icon(g,"settings",x+17,y+14,0xFF98DFFF);
                g.text(minecraft.font,Glass.tr("settings"),x+31,y+10,0xFFF4FAFF,false);
                String brand="WebHub";
                g.text(minecraft.font,brand,x+w-14-minecraft.font.width(brand),y+10,0xFFA3CAEF,false);
                Glass.round(g,x+9,y+51,w-18,h-89,0xAA07142D);
                if(tab==0) {
                        g.fill(x+w/2,y+74,x+w/2+1,y+h-48,0x334580BC);
                }
                if(tfHome!=null) {
                        Glass.field(g,tfHome.getX()-5,tfHome.getY()-5,tfHome.getWidth()+10,22,tfHome.isFieldFocused());
                }
                if(tab==2) {
                        for(int i=0;i<linesPerPage && i+page*linesPerPage<tips.size();i++) {
                                int ty=y+60+i*12;
                                g.fill(x+17,ty+3,x+20,ty+6,0xFF73DBFF);
                                g.text(minecraft.font,tips.get(i+page*linesPerPage),x+27,ty,0xFFE7F1FF,false);
                        }
                }
                if(tab==3 && favorites.isEmpty()) {
                        String msg=Glass.tr("empty");
                        Glass.icon(g,"saved",x+w/2,y+105,0xFFFFDE84);
                        g.text(minecraft.font,msg,x+(w-minecraft.font.width(msg))/2,y+123,0xFFC5D9FA,false);
                }
                for (Control ctrl : controls) ctrl.draw(g,mouseX,mouseY,ptt);
        }

        /** Greedy word wrap for the help lines (MC font, no styled parts). */
        private static List<String> wrapLine(String line, int maxWidth) {
                List<String> out = new ArrayList<>();

                for (String word : line.split(" ")) {
                        if (out.isEmpty()) {
                                out.add(word);
                                continue;
                        }

                        String candidate = out.get(out.size() - 1) + " " + word;
                        var mc = net.minecraft.client.Minecraft.getInstance();

                        if (mc.font.width(candidate) > maxWidth)
                                out.add(word);
                        else
                                out.set(out.size() - 1, candidate);
                }

                return out;
        }

        @Override
        public boolean isInGameUi() {
                return true; // no vanilla blur: our own backdrop
        }

        @Override
        public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
                // custom backdrop drawn above
        }

        @Override
        public boolean isForBlock(net.minecraft.core.BlockPos bp, dev.svvagga.webhub.utilities.data.BlockSide side) {
                return false;
        }
}
