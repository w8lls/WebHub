/*
 * Copyright (C) 2018 BARBOTIN Nicolas
 * beta-18/19: the standalone built-in browser GUI ("like Steam"). Opens with
 * a keybind (B by default) or from the settings hub, independent of any
 * world screen. Features: styled address bar (http/https only), back /
 * forward / reload / home, pointer-lock support (browser games), an animated
 * loading screen until Chromium paints its first real frame (fixes the old
 * "black or white rectangle" on first open / slow CEF starts) and Steam-like
 * MINIMIZE: closing the GUI suspends only the rendering - the browser (and
 * its music!) keeps running in the background.
 */

package dev.svvagga.webhub.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import dev.svvagga.webhub.client.OverlayBrowser;
import dev.svvagga.webhub.utilities.browser.WDClientBrowser;
import dev.svvagga.webhub.utilities.browser.handlers.js.Scripts;
import dev.svvagga.webhub.utilities.data.CefCursorType;
import dev.svvagga.webhub.client.gui.controls.Control;
import dev.svvagga.webhub.client.gui.controls.Label;
import dev.svvagga.webhub.client.gui.controls.StyledButton;
import dev.svvagga.webhub.client.gui.controls.TextField;
import dev.svvagga.webhub.client.gui.controls.GlassButton;
import dev.svvagga.webhub.client.gui.style.Glass;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.client.gui.style.WDStyle;
import org.lwjgl.glfw.GLFW;

public class GuiBrowserOverlay extends WDScreen {

    private WDClientBrowser browser;
    private boolean created;

    private TextField urlField;
    private boolean full, focusOnce;
    private int tabFirst;
    private String pendingAddress;
    public GuiBrowserOverlay(boolean focus){this();focusOnce=focus;}
    private final OverlayBrowser session=OverlayBrowser.selected();
    public boolean tabletMode(){return session==OverlayBrowser.PAD;}
    private int slots(){return Math.max(1,Math.min(8,(width-36)/83));}
    private int stride(){return Math.min(148,(width-35)/Math.min(slots(),Math.max(1,session.count())));}
    private int visible(){return Math.min(slots(),session.count());}
    private void changed(){
        browser=session.get();
        starUrl="";locked=false;pressInView=false;
        init();
    }
    private void strip(GuiGraphicsExtractor g,int mx,int my){
        int n=visible(), step=stride();
        tabFirst=Math.clamp(tabFirst,0,Math.max(0,session.count()-n));
        for(int i=0;i<n;i++){
            int id=i+tabFirst,x=6+i*step;
            boolean selected=id==session.active(),hover=mx>=x&&mx<x+step&&my<22;
            Glass.round(g,x,3,step-2,18,selected?0xFF33578B:hover?0xFF2D4166:0xFF1E2F50);
            if(selected)g.fill(x+4,20,x+step-6,21,0xFF76E4FF);
            String title=session.title(id);
            if(minecraft.font.width(title)>step-28)title=minecraft.font.plainSubstrByWidth(title,step-38)+"...";
            g.text(minecraft.font,title,x+6,8,session.live(id)?0xFFF3FAFF:0xFF8499C0,false);
            int cx=x+step-13;
            if(hover && mx>cx-8)Glass.round(g,cx-7,5,14,14,0xFF99394E);
            Glass.icon(g,"close",cx,12,0xFFDBECFF);
        }
        int px=6+n*step;
        Glass.round(g,px,3,21,18,mx>=px&&mx<px+21&&my<22?0xFF488ACC:0xFF284769);
        g.fill(px+5,11,px+16,13,0xFFDEF7FF);
        g.fill(px+10,7,px+12,17,0xFFDEF7FF);
    }
    private void tabClick(double mx,int button){
        int step=stride(),n=visible(),rel=(int)mx-6;
        if(rel<0)return;
        if(rel>=step*n){
            if(rel<step*n+21 && button==0){session.add();changed();}
            return;
        }
        int i=tabFirst+rel/step;
        if(button==2 || button==0 && rel%step>=step-21){
            session.closeTab(i);
            if(session.count()==0){browser=null;super.onClose();return;}
        } else if(button==0)session.select(i);
        changed();
    }
    private String starUrl = "";
    private int fullTicks;
    private GlassButton btnStar, btnBack, btnFwd, btnReload, btnHome, btnGo, btnSettings, btnMinimize, btnClose;

    private int viewX, viewY, viewW, viewH;
    private int browserW, browserH;
    // address bar geometry (drawn as a styled dark field)
    private int urlX, urlY, urlW, urlH;
    private int barX, barY, barW, barH;

    private int retryTicks;
    private int blockedTicks;
    private int resizeCheckTicks;
    private String lastUrlSync = "";

    // animated hint strings while the engine is starting / the page loads
    private int animTicks;

    // pointer lock state (browser games), same mechanics as GuiMinePad
    private boolean locked;

    // beta-24: was the last mouse PRESS inside the page view? toolbar clicks
    // must never leak into the page - a leaked click paused fullscreen videos
    // (YouTube pauses on any page click) when the user hit reload / the URL bar
    private boolean pressInView;

    public GuiBrowserOverlay() {
        super(Component.nullToEmpty(null));
    }

    public GuiBrowserOverlay(String bookmark) {
        this();
        pendingAddress = bookmark;
    }

    private GlassButton tool(String id, int x, int y, int size, int tone) {
        GlassButton b = new GlassButton("",x,y,size,size,tone);
        b.setIcon(id);
        return addControl(b);
    }

    @Override
    public void init() {
        super.init();
        controls.clear();

        session.activate();
        browser = session.obtain();
        created = browser != null;
        full=session.fullscreen();
        if(session.active()<tabFirst || session.active()>=tabFirst+slots())
            tabFirst=Math.max(0,session.active()-slots()+1);
        barX=5; barY=23; barW=width-10;
        int bs=ClientConfig.compactToolbar ? 18 : (width < 380 ? 20 : 24);
        int step=bs+2;
        barH=bs+8;
        int top=barY+4, x=barX+5, right=barX+barW-5-bs;
        btnBack=tool("back",x,top,bs,3);
        btnFwd=tool("fwd",x+step,top,bs,3);
        btnReload=tool("reload",x+2*step,top,bs,3);
        btnHome=tool("home",x+3*step,top,bs,3);
        btnClose=tool(tabletMode()?"power":"close",right,top,bs,2);
        btnMinimize=tool("min",right-step,top,bs,3);
        btnSettings=tool("settings",right-2*step,top,bs,3);
        btnStar=tool("star",right-3*step,top,bs,3);
        btnGo=tool("go",right-4*step-3,top,bs,1);
        urlX=x+4*step+8;
        urlY=top+bs/2-5;
        urlW=btnGo.getX()-urlX-9;
        urlH=12;
        lastUrlSync=session.currentUrl();
        urlField=addControl(new TextField(urlX,urlY,urlW,urlH,lastUrlSync).setPlain());
        if(!full && (focusOnce || ClientConfig.focusAddress) && pendingAddress==null) Glass.select(urlField);
        focusOnce=false;
        computeViewRect();
        browserW=browserH=0;
        attachBrowserSize();
        updateToolbar();
    }

    private void updateToolbar() {
        btnBack.setDisabled(browser==null || !browser.getCefBrowser().canGoBack());
        btnFwd.setDisabled(browser==null || !browser.getCefBrowser().canGoForward());
        btnReload.setDisabled(browser==null);
        btnHome.setDisabled(browser==null);
        btnGo.setDisabled(browser==null || urlField.getText().isBlank());
        String current=session.currentUrl();
        if (!starUrl.equals(current) || starUrl.isEmpty()) {
            starUrl=current;
            btnStar.setDisabled(!Bookmarks.allowed(current));
            btnStar.setIcon(Bookmarks.all().contains(current)?"saved":"star");
        }
    }

    private void tooltip(GuiGraphicsExtractor g,int mx,int my) {
        for (Control ctrl:controls) if (ctrl instanceof GlassButton b && b.over(mx,my)) {
            String hint=Glass.tr("go".equals(b.getIcon())?"open":b.getIcon());
            int w=minecraft.font.width(hint)+14;
            int x=Math.clamp(b.getX()+b.getWidth()/2-w/2,4,width-w-4);
            Glass.round(g,x,viewY+3,w,18,0xF4213658);
            g.text(minecraft.font,hint,x+7,viewY+8,0xFFFFFFFF,false);
            break;
        }
    }

    /**************************************** LAYOUT ****************************************/

    private void computeViewRect() {
        if(full){viewX=viewY=0;viewW=width;viewH=height;return;}
        viewX = 8;
        viewY = barY + barH + 5;
        viewW = Math.max(40, width - 16);
        viewH = Math.max(30, height - viewY - 8);
    }

    /**
     * The CEF browser renders at viewSize x guiScale pixels, so the overlay
     * stays crisp at any GUI scale. Capped at 1920x1080 to bound memory.
     */
    private void attachBrowserSize() {
        if (browser == null)
            return;

        double aspect=(double)viewW/viewH;
        int w=session.widthFor((int)Math.round(viewW*minecraft.getWindow().getGuiScale()),aspect);
        int h=Math.max(90,(int)Math.round(w/aspect));

        if (w != browserW || h != browserH) {
            browserW = w;
            browserH = h;
            browser.resize(browserW, browserH);
        }
    }

    /**************************************** HELPERS ****************************************/

    private int mapX(int guiX) {
        int bx = (int) (((double) (guiX - viewX)) * browserW / Math.max(1, viewW));
        return Math.max(0, Math.min(browserW - 1, bx));
    }

    private int mapY(int guiY) {
        int by = (int) (((double) (guiY - viewY)) * browserH / Math.max(1, viewH));
        return Math.max(0, Math.min(browserH - 1, by));
    }

    private boolean inView(double guiX, double guiY) {
        return guiX >= viewX && guiX < viewX + viewW && guiY >= viewY && guiY < viewY + viewH;
    }

    private void showBlocked() {
        blockedTicks = 90; // ~4.5s
    }

    private boolean showBlockedLabel() {
        return blockedTicks > 0;
    }

    private String loadingStatus() {
        if(dev.svvagga.webhub.cef.WDCef.isFailed())return Control.tr("$webhub.sandbox.error");
        String[] dots = {"", ".", "..", "..."};
        String base;

        if (!created || browser == null)
            base = Control.tr("$webhub.gui.browser.starting");
        else
            base = Control.tr("$webhub.gui.browser.rendering");

        return base + dots[(animTicks / 20) % dots.length];
    }

    /**************************************** SCREEN ****************************************/

    @Override
    public void tick() {
        super.tick();
        animTicks++;
        if(full!=session.fullscreen()){
            full=session.fullscreen();urlField.unfocus();computeViewRect();attachBrowserSize();
        }
        if (fullTicks>0) fullTicks--;
        updateToolbar();
        if (browser!=null && pendingAddress!=null) {
            if (!session.navigate(pendingAddress)) showBlocked();
            pendingAddress=null;
        }

        // beta-20: re-check the render size every second (the quality slider
        // in the settings hub can change while the browser stays alive)
        if (++resizeCheckTicks >= 20) {
            resizeCheckTicks = 0;
            attachBrowserSize();
        }

        if (blockedTicks > 0)
            blockedTicks--;

        if (browser == null) {
            // CEF still starting: retry every 10 ticks
            if (++retryTicks % 10 == 0) {
                WDClientBrowser b = session.obtain();

                if (b != null) {
                    browser = b;
                    created = true;
                    attachBrowserSize();
                }
            }

            return;
        }

        // keep the address bar in sync with real navigations (only when the
        // user is not typing their own URL)
        String cur = session.currentUrl();
        if (cur != null && !urlField.isFieldFocused() && !cur.equals(lastUrlSync)) {
            lastUrlSync = cur;
            urlField.setText(cur);
        }

        pollElement();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float ptt) {
        if(browser!=null)browser.pollInput();
        WDStyle.tickSpinner();

        // backdrop + styled panel + toolbar strip + address field frame
        graphics.fillGradient(0,0,width,height,0xFA111E3A,0xF4080C1C);
        if(!full) {
        strip(graphics,mouseX,mouseY);
        Glass.panel(graphics,barX,barY,barW,barH);
        Glass.field(graphics,urlX-7,barY+4,urlW+13,barH-8,urlField.isFieldFocused());
        }

        boolean ready = dev.svvagga.webhub.cef.WDCef.isReady() && browser != null && browser.hasPaintedFrame();

        if (!ready) {
            // draw the styled toolbar first, then the loading view
            if(!full) for (Control ctrl : controls)
                ctrl.draw(graphics, mouseX, mouseY, ptt);

            // loading view: dark surface + spinner + status
            graphics.fill(viewX - 1, viewY - 1, viewX + viewW + 1, viewY + viewH + 1, WDStyle.PANEL_BORDER);
            graphics.fill(viewX, viewY, viewX + viewW, viewY + viewH, WDStyle.VIEW_BG);

            int cx = viewX + viewW / 2;
            int cy = viewY + viewH / 2 - 8;
            if(!dev.svvagga.webhub.cef.WDCef.isFailed()) WDStyle.drawSpinner(graphics, cx, cy, 10, WDStyle.ACCENT);
            String st = browser!=null && browser.surfaceError ? Control.tr("$webhub.surface.error") : loadingStatus();
            if(dev.svvagga.webhub.cef.WDCef.isFailed()){
                int py=cy-8;
                for(var line:minecraft.font.split(net.minecraft.network.chat.Component.literal(st),Math.max(80,viewW-32))){
                    graphics.text(minecraft.font,line,cx-minecraft.font.width(line)/2,py,0xFFFFB781,false);
                    py+=13;
                }
            }else graphics.text(minecraft.font, st, cx - minecraft.font.width(st) / 2, cy + 22, WDStyle.TEXT_DIM, false);
            if(!full) tooltip(graphics,mouseX,mouseY);
            return;
        }

        // ---- browser view ----
        // beta-20 FIX: the old call passed the browser pixel size as UVs of a
        // virtual 256x256 atlas, so everything beyond 256px sampled the
        // CLAMP_TO_EDGE border - white/blank page for most sites. Draw the
        // FULL texture 1:1 and let the GUI matrix scale it into the view.
        graphics.fill(viewX - 1, viewY - 1, viewX + viewW + 1, viewY + viewH + 1, WDStyle.PANEL_BORDER);
        graphics.fill(viewX, viewY, viewX + viewW, viewY + viewH, WDStyle.VIEW_BG);

        int[] fs = browser.getOsrBrowser().lastFrameSize();
        float texW = (fs != null && fs[0] > 0) ? fs[0] : browserW;
        float texH = (fs != null && fs[1] > 0) ? fs[1] : browserH;
        if (texW > 0 && texH > 0) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(viewX, viewY);
            graphics.pose().scale(viewW / texW, viewH / texH);
            graphics.blit(RenderPipelines.GUI_TEXTURED, browser.getTextureId(), 0, 0, 0.0F, 0.0F,
                    (int) texW, (int) texH, (int) texW, (int) texH);
            graphics.pose().popMatrix();
        }

        if(full)return;
        // ---- toolbar on top ----
        for (Control ctrl : controls)
            ctrl.draw(graphics, mouseX, mouseY, ptt);

        // page loading indicator (small, bottom-left of the view)
        if (browser.isPageLoading()) {
            WDStyle.drawSpinner(graphics, viewX + 10, viewY + viewH - 10, 5, WDStyle.ACCENT);
        }

        tooltip(graphics,mouseX,mouseY);
        if (showBlockedLabel() || fullTicks>0) {
            String blocked = fullTicks>0 ? Glass.tr("full") : Control.tr("$webhub.gui.browser.blocked");
            int bw = minecraft.font.width(blocked);
            graphics.fill(width / 2 - bw / 2 - 6, viewY + 6, width / 2 + bw / 2 + 6, viewY + 20, 0xE080312C);
            graphics.text(minecraft.font, blocked, width / 2 - bw / 2, viewY + 10, 0xFFFFB4AE, false);
        }
    }

    @Override
    public boolean isInGameUi() {
        // the standalone browser is a full in-game overlay, not a menu: no
        // vanilla blur over the world (same treatment as the keyboard GUI)
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        // no vanilla darkening/blur: we draw our own backdrop (see above)
    }

    /**************************************** INPUT ****************************************/

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        final int keyCode = e.key();

        if(full && browser!=null && keyCode==GLFW.GLFW_KEY_ESCAPE) {
            browser.runJS("if(document.fullscreenElement)document.exitFullscreen();else document.querySelector('.ytp-fullscreen-button')?.click()","");
            OverlayBrowser.fullscreen(browser.getCefBrowser(),false);
            return true;
        }
        if(!full && (e.modifiers() & GLFW.GLFW_MOD_CONTROL)!=0){
            if(keyCode==GLFW.GLFW_KEY_T){session.add();changed();Glass.select(urlField);return true;}
            if(keyCode==GLFW.GLFW_KEY_W){session.closeTab(session.active());if(session.count()==0){browser=null;super.onClose();}else changed();return true;}
            if(keyCode==GLFW.GLFW_KEY_TAB){session.select((session.active()+((e.modifiers()&1)==0?1:session.count()-1))%session.count());changed();return true;}
        }
        if (quitOnEscape && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            onClose(); // Steam-like minimize (see onClose)
            return true;
        }

        if ((e.modifiers() & GLFW.GLFW_MOD_CONTROL)!=0) {
            if (keyCode==GLFW.GLFW_KEY_L) { Glass.select(urlField); return true; }
            if (keyCode==GLFW.GLFW_KEY_R && browser!=null) { browser.getCefBrowser().reload(); return true; }
        }
        if (browser!=null && (e.modifiers() & GLFW.GLFW_MOD_ALT)!=0) {
            if (keyCode==GLFW.GLFW_KEY_LEFT) { browser.getCefBrowser().goBack(); return true; }
            if (keyCode==GLFW.GLFW_KEY_RIGHT) { browser.getCefBrowser().goForward(); return true; }
        }
        boolean fieldActive = urlField.isFieldFocused();
        boolean consumed = super.keyPressed(e);
        if (fieldActive) return true;

        if (!consumed && browser != null) {
            browser.sendKeyPress(keyCode, e.scancode(), e.modifiers());

            // some pages only react to the character event of Enter
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                browser.sendKeyTyped('\r', e.modifiers());

            return true;
        }

        return consumed;
    }

    @Override
    public boolean keyReleased(net.minecraft.client.input.KeyEvent e) {
        boolean consumed = super.keyReleased(e);

        if (!consumed && browser != null) {
            browser.sendKeyRelease(e.key(), e.scancode(), e.modifiers());
            return true;
        }

        return consumed;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent e) {
        boolean consumed = super.charTyped(e);

        if (urlField.isFieldFocused()) return true;
        if (!consumed && browser != null && e.codepoint() > 0) {
            browser.sendKeyTyped((char) e.codepoint(), 0);
            return true;
        }

        return consumed;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
        mouse(-1, false, (int) mouseX, (int) mouseY);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        if(!full && !locked && event.y()<=22){
            tabClick(event.x(),event.buttonInfo().button());return true;
        }
        if(!full && !locked)super.mouseClicked(event,doubled);

        int btn = event.buttonInfo().button();
        if (btn >= 0 && btn <= 2) {
            // beta-24 FIX: forward the press ONLY when it lands in the page
            // view (or while pointer-locked, where the whole screen is the
            // game surface). Clicks on the toolbar / URL bar / dead space are
            // OUR gui's business - sending them to Chromium too made YouTube
            // fullscreen videos pause on every toolbar interaction.
            boolean inPage = locked || inView(event.x(), event.y());
            pressInView = inPage;

            if (inPage) {
                urlField.unfocus();
                mouse(btn, true, (int) event.x(), (int) event.y());
            }
        }

        return true;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if(!full)super.mouseReleased(event);

        int btn = event.buttonInfo().button();
        if (btn >= 0 && btn <= 2) {
            // release follows the press: complete it if the press went to the
            // page, or if the release itself is inside the view (drag out)
            boolean inPage = pressInView || locked || inView(event.x(), event.y());
            pressInView = false;

            if (inPage)
                mouse(btn, false, (int) event.x(), (int) event.y());
        }

        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if(!full && mouseY<23 && verticalAmount!=0) {
            tabFirst=Math.clamp(tabFirst-(int)Math.signum(verticalAmount),0,Math.max(0,session.count()-visible()));
            return true;
        }
        if (browser != null && inView(mouseX, mouseY) && !locked) {
            browser.sendMouseScroll(mapX((int) mouseX), mapY((int) mouseY), verticalAmount);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void mouse(int btn, boolean pressed, int sx, int sy) {
        if (browser == null)
            return;

        if (btn == -1) {
            if (locked)
                capturedMouse(sx, sy);
            else if (inView(sx, sy))
                browser.sendMouseMove(mapX(sx), mapY(sy));

            return;
        }

        int bx = mapX(sx);
        int by = mapY(sy);

        if (pressed) {
            browser.sendMousePress(bx, by, btn);
            browser.setFocus(true);
        } else {
            browser.sendMouseRelease(bx, by, btn);
        }
    }

    /**************************************** URL BAR ****************************************/

    @GuiSubscribe
    public void onUrlEnter(TextField.EnterPressedEvent ev) {
        navigateFromField();
    }

    private void navigateFromField() {
        if (browser == null)
            return;

        String text = urlField.getText();
        if (session.navigate(text)) {
            lastUrlSync = session.currentUrl();
            urlField.setText(lastUrlSync);
            urlField.unfocus();
            browser.setFocus(true);
        } else {
            showBlocked(); // only http/https
        }
    }

    @GuiSubscribe
    public void onClick(dev.svvagga.webhub.client.gui.controls.Button.ClickEvent ev) {
        if (ev.getSource() == btnGo) {
            navigateFromField();
            return;
        }

        if (ev.getSource() == btnStar) {
            if (!Bookmarks.toggle(session.currentUrl())) fullTicks=60;
            starUrl="";
            updateToolbar();
            return;
        }
        if (ev.getSource()==btnClose || ev.getSource()==btnMinimize || ev.getSource()==btnSettings) {
            if (ev.getSource()==btnSettings) minecraft.setScreen(new GuiSettings());
            else if (ev.getSource()==btnMinimize) onClose();
            else { session.shutdown(); browser=null; super.onClose(); }
            return;
        }
        if (browser == null) return;
        if (ev.getSource() == btnBack) {
            browser.getCefBrowser().goBack();
            return;
        }

        if (ev.getSource() == btnFwd) {
            browser.getCefBrowser().goForward();
            return;
        }

        if (ev.getSource() == btnReload) {
            browser.getCefBrowser().reload();
            return;
        }

        if (ev.getSource() == btnHome) {
            session.goHome();
            lastUrlSync = session.currentUrl();
            urlField.setText(lastUrlSync);
            return;
        }

    }

    /**************************************** POINTER LOCK ****************************************/

    protected void updateCrd(JsonObject obj) {
        if (obj.getAsJsonPrimitive("exists").getAsBoolean()) {
            locked = true;
            minecraft.execute(() -> {
                try {
                    InputConstants.updateRawMouseInput(
                            minecraft.getWindow(),
                            obj.getAsJsonPrimitive("unadjust").getAsBoolean()
                    );
                    GLFW.glfwSetInputMode(minecraft.getWindow().handle(), 208897, GLFW.GLFW_CURSOR_DISABLED);
                } catch (Throwable ignored) {
                }
            });
        } else if (locked) {
            locked = false;
            minecraft.execute(() -> {
                try {
                    InputConstants.updateRawMouseInput(
                            minecraft.getWindow(),
                            Minecraft.getInstance().options.rawMouseInput().get()
                    );
                    GLFW.glfwSetInputMode(minecraft.getWindow().handle(), 208897, GLFW.GLFW_CURSOR_NORMAL);
                    GLFW.glfwSetCursor(minecraft.getWindow().handle(),
                            browser != null && CefCursorType.fromId(browser.getCursorOrdinal()).ordinal() == CefCursorType.HAND.ordinal()
                                    ? 0x00010000 : GLFW.GLFW_ARROW_CURSOR);
                } catch (Throwable ignored) {
                }
            });
        }
    }

    protected void pollElement() {
        if (browser == null)
            return;

        try {
            JsonObject object = browser.pointerLockElement().getObj();
            if (object != null)
                updateCrd(object);
        } catch (Throwable ignored) {
        }
    }

    /** Relative-mouse injection for pointer-lock pages (browser games). */
    private void capturedMouse(int sx, int sy) {
        try {
            double centerX = 0.5 * minecraft.getWindow().getGuiScaledWidth();
            double centerY = 0.5 * minecraft.getWindow().getGuiScaledHeight();

            // same math as GuiMinePad: deltas are expressed in BROWSER pixels
            double scaledX = ((double) (sx - viewX)) * browserW / Math.max(1, viewW);
            double scaledY = ((double) (sy - viewY)) * browserH / Math.max(1, viewH);
            double scaledCentX = ((double) (centerX - viewX)) * browserW / Math.max(1, viewW);
            double scaledCentY = ((double) (centerY - viewY)) * browserH / Math.max(1, viewH);

            browser.getCefBrowser().executeJavaScript(
                    Scripts.MOUSE_EVENT
                            .replace("%xCoord%", "" + mapX((int) centerX))
                            .replace("%yCoord%", "" + mapY((int) centerY))
                            .replace("%xDelta%", "" + (scaledX - scaledCentX))
                            .replace("%yDelta%", "" + (scaledY - scaledCentY)),
                    "WebHub", 0);

            GLFW.glfwSetCursorPos(minecraft.getWindow().handle(),
                    minecraft.getWindow().getScreenWidth() / 2.0,
                    minecraft.getWindow().getScreenHeight() / 2.0);
        } catch (Throwable ignored) {
        }
    }

    /**************************************** LIFECYCLE ****************************************/

    @Override
    public void removed() {
        session.minimize();
        super.removed();

        // restore the normal OS cursor when leaving with pointer lock active
        if (locked) {
            locked = false;

            try {
                InputConstants.updateRawMouseInput(
                        minecraft.getWindow(),
                        Minecraft.getInstance().options.rawMouseInput().get()
                );
                GLFW.glfwSetInputMode(minecraft.getWindow().handle(), 208897, GLFW.GLFW_CURSOR_NORMAL);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onClose() {
        // Steam-like minimize: the GUI goes away, the browser (and its
        // music) keeps running in the background. "X" fully kills it.
        session.minimize();

        if (browser != null) {
            minimizeHintShown = true;
            if (minecraft.player != null)
                minecraft.player.sendOverlayMessage(
                        Component.translatable("webhub.gui.browser.minimized"));
        }

        super.onClose();
    }

    private static boolean minimizeHintShown;

    @Override
    public boolean isForBlock(net.minecraft.core.BlockPos bp, dev.svvagga.webhub.utilities.data.BlockSide side) {
        return false;
    }
}
