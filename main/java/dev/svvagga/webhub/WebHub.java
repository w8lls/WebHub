/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.controls.ScreenControlRegistry;
import dev.svvagga.webhub.core.*;
import dev.svvagga.webhub.miniserv.server.Server;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageServerInfo;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.registry.ItemRegistry;
import dev.svvagga.webhub.registry.RegistryObject;
import dev.svvagga.webhub.registry.TileRegistry;
import dev.svvagga.webhub.registry.WDTabs;
import dev.svvagga.webhub.utilities.DistSafety;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.WDFabricHooks;
import dev.svvagga.webhub.utilities.serialization.Util;

import java.io.*;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Objects;
import java.util.UUID;

public class WebHub {
    public static WebHub INSTANCE;

    public static SharedProxy PROXY = null;

    public static final Identifier ADV_PAD_BREAK = Identifier.fromNamespaceAndPath("webhub", "webhub/pad_break");
    public static final String BLACKLIST_URL = "mod://webhub/blacklisted.html";
    public static final Gson GSON = new Gson();
    public static final Identifier CAPABILITY = Identifier.fromNamespaceAndPath("webhub", "customdatacap");

    //Sounds
    public SoundEvent soundTyping;
    public SoundEvent soundUpgradeAdd;
    public SoundEvent soundUpgradeDel;
    public SoundEvent soundScreenCfg;
    public SoundEvent soundIronic;

    //Criterions
    // beta-18: GONE - the mod is admin-only now, no advancements at all.

    //Config
    public static final double PAD_RATIO = 59.0 / 30.0;
    public double padResX;
    public double padResY;
    private int lastPadId = 0;
    public double unloadDistance2;
    public double loadDistance2;
    public int miniservPort;
    public long miniservQuota;
    public float ytVolume;
    public float avDist100;
    public float avDist0;

    // mod detection
    private boolean hasOC;
    private boolean hasCC;

    private final ArrayList<ResourceKey<Level>> serverStartedDimensions = new ArrayList<>();

    // Fabric entrypoint; replaces the Forge @Mod constructor
    public void init() {
        INSTANCE = this;
        PROXY = DistSafety.createProxy();

        CommonConfig.init();

        // beta-13: force the data-attachment type registration NOW, before any
        // world/player data is loaded. The class used to initialize lazily at
        // the first player login, so worlds saved with the "first_run"
        // attachment produced "Skipping invalid attachments: Found unknown
        // attachment type webhub:first_run" on every load.
        dev.svvagga.webhub.core.WDDCapability.touch();

        // beta-18: criterion registrations removed together with the
        // advancement JSONs (admin-only mod, no advancement toasts)

        WDNetworkRegistry.init();
        onRegisterSounds();
        WDTabs.init();
        BlockRegistry.init();
        ItemRegistry.init();
        TileRegistry.init();

        // /wdtest diagnostic + self-test command
        dev.svvagga.webhub.command.WDTestCommand.register();
        dev.svvagga.webhub.sync.ScreenGroups.register();

        // NOTE (beta-10): /wd mirror was REMOVED on request. Watching is now
        // fully automatic: players within stream_range (default 50 blocks) of
        // a screen watch its live stream; players further away don't even see
        // the screen (it is not loaded/rendered for them at all). No commands,
        // no bindings - the server elects the renderer and watchers by itself.

        PROXY.preInit();

        registerServerEvents();

        //Other things
        PROXY.init();

        PROXY.postInit();
        hasOC = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("opencomputers");
        hasCC = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("computercraft");

        ScreenControlRegistry.init();
    }

    private void registerServerEvents() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> WDFabricHooks.setCurrentServer(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> WDFabricHooks.setCurrentServer(null));
        ServerLifecycleEvents.SERVER_STOPPING.register(this::onServerStop);

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            dev.svvagga.webhub.sync.MediaPacket.clear();
            dev.svvagga.webhub.sync.TabletPacket.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            dev.svvagga.webhub.sync.TabletPacket.tick();
            if(server.getTickCount()%10==0)
                for(var player:server.getPlayerList().getPlayers())
                    dev.svvagga.webhub.net.client_bound.S2CScreenAccess.refresh(player);
        });

        ServerLevelEvents.LOAD.register((server, level) -> onWorldLoad(level));
        ServerLevelEvents.UNLOAD.register((server, level) -> onWorldLeave(level));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            onLogIn(handler.player);
            dev.svvagga.webhub.net.client_bound.S2CScreenAccess.refresh(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onLogOut(handler.player));

        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> onServerChat(message.signedBody().content(), sender));
    }

    public void onRegisterSounds() {
        soundTyping = registerSound("keyboard_type");
        soundUpgradeAdd = registerSound("upgrade_add");
        soundUpgradeDel = registerSound("upgrade_del");
        soundScreenCfg = registerSound("screencfg_open");
        soundIronic = registerSound("ironic");
    }

    private void onWorldLoad(Level level) {
        if (level.dimension() != Level.OVERWORLD)
            return;

        // NOTE: getServerDirectory() returns the relative empty path in 26.x;
        // absolute-ize it, or the miniserv / pad-id files end up at "/" root
        Path worldDir = Objects.requireNonNull(level.getServer()).getServerDirectory().toAbsolutePath();
        File f = new File(worldDir.toFile(), "wd_next.txt");

        if (f.exists()) {
            try {
                BufferedReader br = new BufferedReader(new FileReader(f));
                String idx = br.readLine();
                Util.silentClose(br);

                if (idx == null)
                    throw new RuntimeException("Seems like the file is empty (1)");

                idx = idx.trim();
                if (idx.isEmpty())
                    throw new RuntimeException("Seems like the file is empty (2)");

                lastPadId = Integer.parseInt(idx); //This will throw NumberFormatException if it goes wrong
            } catch (Throwable t) {
                Log.warningEx("Could not read last minePad ID from %s. I'm afraid this might break all minePads.", t, f.getAbsolutePath());
            }
        }

        if (miniservPort != 0) {
            Server sv = Server.getInstance();

            if (!serverStartedDimensions.contains(level.dimension())) {
                sv.setPort(miniservPort);
                sv.setDirectory(new File(worldDir.toFile(), "wd_filehost"));
                sv.start();
                serverStartedDimensions.add(level.dimension());
            }
        }
    }

    private void onWorldLeave(Level level) {
        if (level.dimension() != Level.OVERWORLD)
            return;
        Server sw = Server.getInstance();
        try {
            sw.stopServer();
        } catch (IOException ex) {
            Log.warningEx("Could not stop the miniserv server on world unload", ex);
        }
        serverStartedDimensions.remove(level.dimension());
    }

    // The Forge version saved the pad id on every world save; the Fabric port
    // persists it when the server stops.
    private void savePadId(MinecraftServer server) {
        Path worldDir = server.getServerDirectory().toAbsolutePath();
        File f = new File(worldDir.toFile(), "wd_next.txt");

        try {
            BufferedWriter bw = new BufferedWriter(new FileWriter(f));
            bw.write("" + lastPadId + "\n");
            Util.silentClose(bw);
        } catch (Throwable t) {
            Log.warningEx("Could not save last minePad ID (%d) to %s. I'm afraid this might break all minePads.", t, lastPadId, f.getAbsolutePath());
        }
    }

    private void onServerStop(MinecraftServer server) {
        savePadId(server);
        try {
            Server.getInstance().stopServer();
        } catch (IOException ex) {
            Log.warningEx("Could not stop the miniserv server", ex);
        }
    }

    private void onLogIn(ServerPlayer player) {
        if (CommonConfig.joinMessage && WDDCapability.isFirstRun(player)) {
            Util.toast(player, ChatFormatting.LIGHT_PURPLE, "welcome1");
            Util.toast(player, ChatFormatting.LIGHT_PURPLE, "welcome2");
            Util.toast(player, ChatFormatting.LIGHT_PURPLE, "welcome3");

            WDDCapability.clearFirstRun(player);
        }

        S2CMessageServerInfo message = new S2CMessageServerInfo(miniservPort);
        WDNetworkRegistry.sendToPlayer(message, player);
    }

    private void onLogOut(ServerPlayer player) {
        Server.getInstance().getClientManager().revokeClientKey(player.getGameProfile().id());

        // beta-18: free the 1-player keyboard slots the player held
        dev.svvagga.webhub.sync.MediaPacket.clearKeyboardUsers(player);
    }

    private void onServerChat(String msg, ServerPlayer ply) {
        msg = msg.replaceAll("\\s+", " ").toLowerCase();
        StringBuilder sb = new StringBuilder(msg.length());
        for (int i = 0; i < msg.length(); i++) {
            char chr = msg.charAt(i);

            if (chr != '.' && chr != ',' && chr != ';' && chr != '!' && chr != '?' && chr != ':' && chr != '\'' && chr != '\"' && chr != '`')
                sb.append(chr);
        }

        if (sb.toString().equals("ironic he could save others from death but not himself")) {
            ply.level().playSound(null, ply.getX(), ply.getY(), ply.getZ(), soundIronic, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    public static int getNextAvailablePadID() {
        // beta-17 FIX: this used to do `new WebHub().lastPadId++` - it
        // created a FRESH instance every call, whose lastPadId is always the
        // initial value 0, so every pad got the same "next" ID (the audit's
        // "pad ID is always zero"). Use the actual mod instance (which also
        // loads/saves wd_next.txt around it).
        return INSTANCE.lastPadId++;
    }

    private static SoundEvent registerSound(String resName) {
        Identifier id = Identifier.fromNamespaceAndPath("webhub", resName);
        SoundEvent ret = SoundEvent.createVariableRangeEvent(id);
        RegistryObject.of(BuiltInRegistries.SOUND_EVENT, resName, ret);
        return ret;
    }

    public static boolean isSiteBlacklisted(String url) {
        try {
            URL url2 = new URL(Util.addProtocol(url));
            for (String str : CommonConfig.Browser.blacklist)
                if (str.equalsIgnoreCase(url2.getHost())) return true;
            return false;
        } catch (MalformedURLException ex) {
            return false;
        }
    }

    public static String applyBlacklist(String url) {
        return isSiteBlacklisted(url) ? BLACKLIST_URL : url;
    }
}
