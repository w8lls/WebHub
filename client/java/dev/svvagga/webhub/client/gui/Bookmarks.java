package dev.svvagga.webhub.client.gui;

import java.util.ArrayList;
import java.util.List;
import dev.svvagga.webhub.config.ClientConfig;
import dev.svvagga.webhub.utilities.serialization.Util;

/** Personal favorites never leave the local config. */
final class Bookmarks {
    static boolean allowed(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"))
                && Util.screenAddress(url) != null;
    }
    static List<String> all() {
        return ClientConfig.bookmarks.lines().filter(Bookmarks::allowed).distinct().limit(40).toList();
    }
    static boolean toggle(String url) {
        if (!allowed(url)) return false;
        var entries = new ArrayList<>(all());
        if (!entries.remove(url)) {
            if (entries.size() >= 40) return false;
            entries.addFirst(url);
        }
        ClientConfig.bookmarks = String.join("\n", entries);
        ClientConfig.save();
        return true;
    }
}
