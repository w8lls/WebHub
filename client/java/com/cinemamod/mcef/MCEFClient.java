// CinemaMod Group (C) 2023. MCEF, LGPL-2.1-or-later. See licenses/MCEF.txt.
// Modified for WebHub by svvagga, 2026-12-27. Fabric 26.1.2 browser integration.
/*
 *     MCEF (Minecraft Chromium Embedded Framework)
 *     Copyright (C) 2023 CinemaMod Group
 *     LGPL 2.1 — see MCEFPlatform.java header for the full notice.
 */

package com.cinemamod.mcef;

import org.cef.CefClient;
import org.cef.CefSettings;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefContextMenuParams;
import org.cef.callback.CefMenuModel;
import org.cef.handler.CefAudioHandler;
import org.cef.handler.CefRequestHandler;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.misc.BoolRef;
import org.cef.handler.CefContextMenuHandler;
import org.cef.handler.CefDisplayHandler;
import org.cef.handler.CefLoadHandler;
import org.cef.misc.CefAudioParameters;
import org.cef.misc.DataPointer;
import org.cef.network.CefRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * A wrapper around {@link CefClient}
 */
public class MCEFClient implements CefLoadHandler, CefContextMenuHandler, CefDisplayHandler, CefAudioHandler, CefRequestHandler {
    private final CefClient handle;
    private final List<CefLoadHandler> loadHandlers = new ArrayList<>();
    private final List<CefContextMenuHandler> contextMenuHandlers = new ArrayList<>();
    private final List<CefDisplayHandler> displayHandlers = new ArrayList<>();
    private final List<CefAudioHandler> audioHandlers = new ArrayList<>();

    public MCEFClient(CefClient cefClient) {
        handle = cefClient;
        cefClient.addLoadHandler(this);
        cefClient.addContextMenuHandler(this);
        cefClient.addDisplayHandler(this);
        cefClient.addAudioHandler(this);
        cefClient.addRequestHandler(this);
    }

    public CefClient getHandle() {
        return handle;
    }

    public void addLoadHandler(CefLoadHandler handler) {
        loadHandlers.add(handler);
    }

    @Override
    public void onLoadingStateChange(CefBrowser browser, boolean isLoading, boolean canGoBack, boolean canGoForward) {
        for (CefLoadHandler loadHandler : loadHandlers)
            loadHandler.onLoadingStateChange(browser, isLoading, canGoBack, canGoForward);
    }

    @Override
    public void onLoadStart(CefBrowser browser, CefFrame frame, CefRequest.TransitionType transitionType) {
        for (CefLoadHandler loadHandler : loadHandlers) loadHandler.onLoadStart(browser, frame, transitionType);
    }

    @Override
    public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
        for (CefLoadHandler loadHandler : loadHandlers)
            loadHandler.onLoadEnd(browser, frame, httpStatusCode);
    }

    @Override
    public void onLoadError(CefBrowser browser, CefFrame frame, ErrorCode errorCode, String errorText, String failedUrl) {
        for (CefLoadHandler loadHandler : loadHandlers)
            loadHandler.onLoadError(browser, frame, errorCode, errorText, failedUrl);
    }

    public void addContextMenuHandler(CefContextMenuHandler handler) {
        contextMenuHandlers.add(handler);
    }

    @Override
    public void onBeforeContextMenu(CefBrowser browser, CefFrame frame, CefContextMenuParams params, CefMenuModel model) {
        for (CefContextMenuHandler contextMenuHandler : contextMenuHandlers)
            contextMenuHandler.onBeforeContextMenu(browser, frame, params, model);
    }

    @Override
    public boolean onContextMenuCommand(CefBrowser browser, CefFrame frame, CefContextMenuParams params, int commandId, int eventFlags) {
        for (CefContextMenuHandler contextMenuHandler : contextMenuHandlers)
            if (contextMenuHandler.onContextMenuCommand(browser, frame, params, commandId, eventFlags))
                return true;
        return false;
    }

    @Override
    public void onContextMenuDismissed(CefBrowser browser, CefFrame frame) {
        for (CefContextMenuHandler contextMenuHandler : contextMenuHandlers)
            contextMenuHandler.onContextMenuDismissed(browser, frame);
    }

    public void addDisplayHandler(CefDisplayHandler handler) {
        displayHandlers.add(handler);
    }

    @Override
    public void onAddressChange(CefBrowser browser, CefFrame frame, String url) {
        for (CefDisplayHandler displayHandler : displayHandlers) displayHandler.onAddressChange(browser, frame, url);
    }

    @Override
    public void onTitleChange(CefBrowser browser, String title) {
        for (CefDisplayHandler displayHandler : displayHandlers) displayHandler.onTitleChange(browser, title);
    }

    @Override
    public boolean onTooltip(CefBrowser browser, String text) {
        for (CefDisplayHandler displayHandler : displayHandlers)
            if (displayHandler.onTooltip(browser, text))
                return true;
        return false;
    }

    @Override
    public void onStatusMessage(CefBrowser browser, String value) {
        for (CefDisplayHandler displayHandler : displayHandlers) displayHandler.onStatusMessage(browser, value);
    }

    @Override
    public boolean onConsoleMessage(CefBrowser browser, CefSettings.LogSeverity level, String message, String source, int line) {
        for (CefDisplayHandler displayHandler : displayHandlers)
            if (displayHandler.onConsoleMessage(browser, level, message, source, line))
                return true;
        return false;
    }

    @Override
    public boolean onCursorChange(CefBrowser browser, int cursorType) {
        for (CefDisplayHandler displayHandler : displayHandlers)
            if (displayHandler.onCursorChange(browser, cursorType))
                return true;
        return false;
    }

    public void addAudioHandler(CefAudioHandler handler) {
        audioHandlers.add(handler);
    }

    @Override
    public boolean getAudioParameters(CefBrowser browser, CefAudioParameters params) {
        for (CefAudioHandler audioHandler : audioHandlers) {
            if (audioHandler.getAudioParameters(browser, params))
                return true;
        }
        return false;
    }

    @Override
    public void onAudioStreamStarted(CefBrowser browser, CefAudioParameters params, int channels) {
        for (CefAudioHandler audioHandler : audioHandlers) {
            audioHandler.onAudioStreamStarted(browser, params, channels);
        }
    }

    @Override
    public void onAudioStreamPacket(CefBrowser browser, DataPointer data, int frames, long pts) {
        for (CefAudioHandler audioHandler : audioHandlers) {
            audioHandler.onAudioStreamPacket(browser, data, frames, pts);
        }
    }

    @Override
    public void onAudioStreamStopped(CefBrowser browser) {
        for (CefAudioHandler audioHandler : audioHandlers) {
            audioHandler.onAudioStreamStopped(browser);
        }
    }

    @Override
    public void onAudioStreamError(CefBrowser browser, String text) {
        for (CefAudioHandler audioHandler : audioHandlers) {
            audioHandler.onAudioStreamError(browser, text);
        }
        MCEF.getLogger().warn("An audio stream threw an error: " + text);
    }

    /**************************************** CefRequestHandler (beta-18 security) ****************************************/

    /**
     * beta-18 engine-level URL guard. Applies to EVERY browser of the mod
     * (in-world screens, minePads and the standalone browser): navigation to
     * the local file system (file://), ftp:// and any other exotic scheme is
     * cancelled BEFORE the request reaches the network stack. This is the
     * hard guarantee behind the "the built-in browser is protected" notice.
     */
    private static final java.util.Set<String> ALLOWED_SCHEMES = java.util.Set.of(
            "http", "https", "webhub", "mod", "about", "blob", "data");

    @Override
    public boolean onBeforeBrowse(CefBrowser browser, CefFrame frame, CefRequest request, boolean userGesture, boolean isRedirect) {
        String url = request != null ? request.getURL() : null;
        if (url == null || url.isEmpty())
            return false;

        int schemeEnd = url.indexOf(':');
        if (schemeEnd <= 0)
            return false; // relative URL, resolved against the current page

        String scheme = url.substring(0, schemeEnd).toLowerCase(java.util.Locale.ROOT);
        if (scheme.equals("https") || scheme.equals("http")) {
            int slash=url.indexOf('/',schemeEnd+3);
            int at=url.indexOf('@',schemeEnd+3);
            if(at>=0 && (slash<0 || at<slash))return true;
        }
        if (ALLOWED_SCHEMES.contains(scheme))
            return false;

        com.cinemamod.mcef.MCEF.getLogger().warn("Blocked unsupported navigation");
        return true; // cancel the navigation
    }

    @Override
    public boolean onOpenURLFromTab(CefBrowser browser, CefFrame sourceFrame, String targetUrl, boolean userGesture) {
        return false; // default handling (the scheme guard of onBeforeBrowse still applies later)
    }

    @Override
    public CefResourceRequestHandler getResourceRequestHandler(CefBrowser browser, CefFrame frame, CefRequest request,
                                                               boolean isNavigation, boolean isDownload,
                                                               String requestInitiator, BoolRef disableDefaultHandling) {
        // CefApp registers factories on the global request context only.
        // Private contexts must resolve the packaged home page here.
        if (request==null) return null;
        String location=request.getURL();
        if (location==null || !(location.startsWith("mod://webhub/") || location.startsWith("webhub://"))) return null;
        return new org.cef.handler.CefResourceRequestHandlerAdapter() {
            @Override
            public org.cef.handler.CefResourceHandler getResourceHandler(CefBrowser b, CefFrame f, CefRequest r) {
                String url=r.getURL();
                if (url.startsWith("mod://webhub/"))return new dev.svvagga.webhub.client.WDModScheme(url);
                if (url.startsWith("webhub://"))return new dev.svvagga.webhub.client.WDScheme(url);
                return null;
            }
        };
    }

    @Override
    public boolean getAuthCredentials(CefBrowser browser, String originUrl, boolean isProxy, String host, int port,
                                      String realm, String scheme, org.cef.callback.CefAuthCallback callback) {
        // beta-18: never show HTTP/NTLM auth prompts inside the game - the
        // request is just cancelled instead of collecting credentials
        callback.cancel();
        return true;
    }

    @Override
    public boolean onCertificateError(CefBrowser browser, CefLoadHandler.ErrorCode errorCode, String url, org.cef.callback.CefCallback callback) {
        return false; // default (strict) handling
    }

    @Override
    public void onRenderProcessTerminated(CefBrowser browser, CefRequestHandler.TerminationStatus status, int code, String message) {
        MCEF.getLogger().warn("A CEF render process terminated: " + status);
    }
    @Override public void onFullscreenModeChange(CefBrowser browser, boolean active){for(var h:displayHandlers) h.onFullscreenModeChange(browser,active);}
}
