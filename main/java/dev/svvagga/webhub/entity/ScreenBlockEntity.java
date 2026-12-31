/*
 * Copyright (C) 2019 BARBOTIN Nicolas
 */

package dev.svvagga.webhub.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.svvagga.webhub.net.Packet;
import dev.svvagga.webhub.net.PacketTarget;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.block.ScreenBlock;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.controls.builtin.ClickControl;
import dev.svvagga.webhub.core.DefaultUpgrade;
import dev.svvagga.webhub.core.IUpgrade;
import dev.svvagga.webhub.core.ScreenRights;
import dev.svvagga.webhub.data.ScreenConfigData;
import dev.svvagga.webhub.miniserv.SyncPlugin;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.net.client_bound.S2CMessageAddScreen;
import dev.svvagga.webhub.net.client_bound.S2CMessageScreenUpdate;
import dev.svvagga.webhub.registry.BlockRegistry;
import dev.svvagga.webhub.registry.ItemRegistry;
import dev.svvagga.webhub.registry.TileRegistry;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.ScreenIterator;
import dev.svvagga.webhub.utilities.VideoType;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.MutableAABB;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.math.Vector3f;
import dev.svvagga.webhub.utilities.math.Vector3i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import dev.svvagga.webhub.utilities.serialization.TypeData;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;



public class ScreenBlockEntity extends BlockEntity {
    public ScreenBlockEntity(BlockPos arg2, BlockState arg3) {
        super(TileRegistry.SCREEN_BLOCK_ENTITY.get(), arg2, arg3);
    }

    public void forEachScreenBlocks(BlockSide side, Consumer<BlockPos> func) {
        ScreenData scr = getScreen(side);

        if (scr != null) {
            ScreenIterator it = new ScreenIterator(getBlockPos(), side, scr.size);

            // TODO: cache chunk
            while (it.hasNext())
                func.accept(it.next());
        }
    }

    private final ArrayList<ScreenData> screens = new ArrayList<>();
    private net.minecraft.world.phys.AABB renderBB = new net.minecraft.world.phys.AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
    private boolean loaded = true;

    private static PacketTarget.TargetPoint point(Level level, BlockPos pos) {
        return point(null, level, pos);
    }

    private static PacketTarget.TargetPoint point(Player exclude, Level level, BlockPos pos) {
        return new PacketTarget.TargetPoint(exclude, pos.getX(), pos.getY(), pos.getZ(), 160 * 160, level.dimension());
    }
    public float ytVolume = Float.POSITIVE_INFINITY;

    public static volatile String dbgLastInputRelay = "";

    /**
     * Set when the BE was loaded from a save whose block state lost haste=true
     * (26.x keeps block entities alive across same-block state changes, so
     * "haste=false + BE with screens" can be written to disk). The state cannot
     * be repaired inside loadAdditional (level is still null there), so the
     * repair is deferred to setLevel.
     */
    private boolean pendingStateRepair = false;

    public boolean isLoaded() {
        return loaded;
    }

    /** level-safe isClientSide check (level is null during chunk load) */
    private boolean level_isClientSafe() {
        return level != null && level.isClientSide();
    }

    public void load() {
        loaded = true;
    }

    public void unload() {
        for (ScreenData scr : screens) {
            if (scr.browser != null) {
                scr.browser.close(true);
                scr.browser = null;
            }
        }
        screens.clear();

        loaded = false;
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);

        // very important to close these
        for (ScreenData screen : screens) {
            if (screen.browser != null) {
                screen.browser.close(true);
                screen.browser = null;
            }
        }

        screens.clear();
        for (var sin : in.childrenListOrEmpty("WDScreens"))
            screens.add(ScreenData.deserialize(sin));

        if (Boolean.getBoolean("wd.autotest") && !level_isClientSafe())
            Log.info("loadAdditional: loaded %d screen(s) at %s", screens.size(), getBlockPos());

        // 26.x keeps block entities alive when the block state changes
        // (BlockBehaviour#shouldChangedStateKeepBlockEntity), so a destroyed
        // screen can end up saved as "haste=false" + block entity. On reload
        // the client can then NEVER create its copy of the block entity
        // (newBlockEntity returns null for haste=false) and the screen goes
        // dead. Repair the state when the level is available; otherwise defer
        // the repair to setLevel.
        // NOTE: level is null while the chunk is being loaded from disk -
        // never dereference it here (this NPE used to abort the whole load
        // and silently wipe the screens on every world load!)
        if (level != null) {
            if (!level.isClientSide()) for (ScreenData screen:screens) screen.playback.resume(level.getGameTime());
            repairStateIfNeeded();
        } else if (!screens.isEmpty()) {
            BlockState state = getBlockState();
            if (state.getBlock() instanceof ScreenBlock && !state.getValue(ScreenBlock.hasTE))
                pendingStateRepair = true;
        }
    }

    /**
     * Forces haste=true on the block state when this block entity holds
     * screens. Without haste=true the client cannot create its copy of the
     * block entity (newBlockEntity returns null) and the screen is invisible.
     */
    private void repairStateIfNeeded() {
        if (level == null || level.isClientSide() || screens.isEmpty())
            return;

        BlockState state = getBlockState();
        if (state.getBlock() instanceof ScreenBlock && !state.getValue(ScreenBlock.hasTE)) {
            Log.warning("Repaired screen block state (haste=false but %d screen(s)) at %s", screens.size(), getBlockPos());
            level.setBlock(getBlockPos(), state.setValue(ScreenBlock.hasTE, true), Block.UPDATE_ALL_IMMEDIATE);
        }
        pendingStateRepair = false;
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level newLevel) {
        super.setLevel(newLevel);

        if (newLevel != null && !newLevel.isClientSide()) {
            for (ScreenData screen:screens) screen.playback.resume(newLevel.getGameTime());
            dev.svvagga.webhub.sync.MediaPacket.register(this);
        }

        // deferred state repair: level only becomes available here when the
        // block entity was loaded from a chunk (loadAdditional runs earlier).
        // NEVER call level.setBlock() inside setLevel - during chunk loading
        // that re-enters the chunk loader and deadlocks the server; schedule
        // the repair as a server task instead
        if (pendingStateRepair && newLevel != null && !newLevel.isClientSide()) {
            pendingStateRepair = false;
            // schedule() (not execute()!): execute() would run inline when
            // already on the server thread - i.e. in the middle of the chunk
            // load - and level.setBlock inside that re-enters the chunk
            // loader and deadlocks the server
            newLevel.getServer().schedule(newLevel.getServer().wrapRunnable(this::repairStateIfNeeded));
        }
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider provider) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, provider);
        saveAdditional(out);
        return out.buildResult();
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);

        try {
            var list = out.childrenList("WDScreens");
            for (ScreenData scr : screens) {
                var child=list.addChild();
                scr.serialize(child);
                if (level!=null && !level.isClientSide()) child.putLong("PlaybackWorldTick",level.getGameTime());
            }
            if (screens.isEmpty() && !level.isClientSide())
                Log.warning("saveAdditional: saving a screen BE with NO screens at %s (haste=%s)", getBlockPos(), getBlockState().hasProperty(ScreenBlock.hasTE) ? getBlockState().getValue(ScreenBlock.hasTE) : "?");
        } catch (Throwable t) {
            Log.errorEx("Could not serialize the screen data of the block entity at %s", t, getBlockPos());
        }
    }

    public ScreenData addScreen(BlockSide side, Vector2i size, @Nullable Vector2i resolution, @Nullable Player owner, boolean sendUpdate) {
        for (ScreenData scr : screens) {
            if (scr.side == side)
                return scr;
        }

        ScreenData ret = new ScreenData();
        ret.side = side;
        ret.size = size;
        ret.url = dev.svvagga.webhub.utilities.serialization.Util.publicAddress(CommonConfig.Browser.homepage);
        ret.friends = new ArrayList<>();
        ret.friendRights = ScreenRights.NONE;
        ret.otherRights = ScreenRights.NONE;
        ret.upgrades = new ArrayList<>();

        if (owner != null) {
            ret.owner = new NameUUIDPair(owner.getGameProfile());

            if (side == BlockSide.TOP || side == BlockSide.BOTTOM) {
                int rot = (int) Math.floor(((double) (owner.getYRot() * 4.0f / 360.0f)) + 2.5) & 3;

                if (side == BlockSide.TOP) {
                    if (rot == 1)
                        rot = 3;
                    else if (rot == 3)
                        rot = 1;
                }

                ret.rotation = Rotation.values()[rot];
            }
        }

        if (resolution == null || resolution.x < 1 || resolution.y < 1) {
            float psx = ((float) size.x) * 16.f - 4.f;
            float psy = ((float) size.y) * 16.f - 4.f;
            float scale = Math.max(2.f, (float) CommonConfig.Screen.resolutionScale);
            psx *= scale;
            psy *= scale;

            ret.resolution = new Vector2i((int) psx, (int) psy);
        } else
            ret.resolution = resolution;

        ret.clampResolution();

        if (!level.isClientSide()) {
            ret.setupRedstoneStatus(level, getBlockPos());

            if (sendUpdate)
                WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), new S2CMessageAddScreen(this, ret));
        }

        screens.add(ret);

        if (level.isClientSide())
            updateAABB();
        else
            setChanged();

//        level.blockEntityChanged(worldPosition);

        return ret;
    }

    public ScreenData getScreen(BlockSide side) {
        for (ScreenData scr : screens) {
            if (scr.side == side)
                return scr;
        }

        return null;
    }

    public int screenCount() {
        return screens.size();
    }

    public ScreenData getScreen(int idx) {
        return screens.get(idx);
    }

    public void clear() {
        // very important that these get closed
        for (ScreenData screen : screens)
            if (screen.browser != null) {
                screen.browser.close(true);
                screen.browser = null;
            }
        screens.clear();

        if (!level.isClientSide())
            setChanged();
    }

    public static String url(String url) throws IOException {
        url = dev.svvagga.webhub.utilities.serialization.Util.publicAddress(url);
        if (!WebHub.PROXY.isClientProxy() && WebHub.PROXY.getServer() != null) {
            List<ServerPlayer> serverPlayers = WebHub.PROXY.getServer().getPlayerList().getPlayers();
            SyncPlugin.syncPlayers(serverPlayers);
            for (ServerPlayer serverPlayer : serverPlayers) {
                SyncPlugin.setPlayerString(serverPlayer, url);
            }
            return url;
        } else {
            return url;
        }
    }

    public void setScreenURL(BlockSide side, String url) throws IOException {
        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Attempt to change URL of non-existing screen on side %s", side.toString());
            return;
        }

        String weburl = url(url);

        weburl = WebHub.applyBlacklist(weburl);
        if (!weburl.equals(scr.url)) scr.playback.reset();
        scr.url = weburl;
        scr.videoType = VideoType.getTypeFromURL(weburl);

        if (level.isClientSide()) {
            // this URL came from the SERVER sync (or an explicit load):
            // remember it as "already reported" so this client's own
            // onAddressChange/poll does not echo it back to the server
            scr.lastSyncedUrl = weburl;

            // skip redundant loads: the browser is already exactly on that
            // page (duplicate sync updates). Never skip a genuinely new URL.
            boolean alreadyThere = scr.browser != null && weburl != null
                    && weburl.equals(scr.browser.getURL());
            if (scr.browser != null && !alreadyThere)
                scr.browser.loadURL(weburl);
        } else {
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.setURL(this, side, weburl));
            dev.svvagga.webhub.sync.ScreenGroups.publish(this,scr);
            setChanged();
        }
    }

    /**
     * Server side of the screen content sync (C2SMessageScreenNavigate):
     * a client navigated its local browser to `url`, the server stores it
     * and broadcasts the update to every player tracking the screen EXCEPT
     * the navigator (their browser is already on that page).
     */
    public void syncScreenURLFromClient(ServerPlayer sender, BlockSide side, String url) {
        if (level.isClientSide() || sender == null || dev.svvagga.webhub.utilities.serialization.Util.screenAddress(url)==null
                || !(url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mod://webhub/")))
            return;

        ScreenData scr = getScreen(side);
        if (scr == null)
            return;

        // the player must still be near the screen they are driving
        // (beta-10: same automatic watch range as the stream - 50 by default)
        double driveRange2 = Math.max(16.0, dev.svvagga.webhub.config.CommonConfig.Sync.watchRange);
        driveRange2 *= driveRange2;
        if (sender.distanceToSqr(getBlockPos().getX() + 0.5, getBlockPos().getY() + 0.5, getBlockPos().getZ() + 0.5) > driveRange2)
            return;

        // only players who may interact with the screen may drive it
        if ((scr.rightsFor(sender) & ScreenRights.INTERACT) == 0)
            return;

        // never let blacklisted sites spread to the other clients
        if (WebHub.isSiteBlacklisted(url))
            return;

        String weburl = WebHub.applyBlacklist(url);
        if (weburl.equals(scr.url))
            return; // nothing to sync (already the current page)


        if (!weburl.equals(scr.url)) scr.playback.reset();
        scr.url = weburl;
        scr.videoType = VideoType.getTypeFromURL(weburl);
        ytVolume = Float.POSITIVE_INFINITY; // force a volume refresh
        setChanged();

        // tell everyone around (except the navigator) to load the same URL
        WDNetworkRegistry.INSTANCE.send(
                PacketTarget.NEAR.with(() -> point(sender, level, getBlockPos())),
                S2CMessageScreenUpdate.setURL(this, side, weburl));
        dev.svvagga.webhub.sync.ScreenGroups.publish(this,scr);
    }

    // TODO: is there a reason this is unused?
    public void removeScreen(BlockSide side) {
        int idx = -1;
        for (int i = 0; i < screens.size(); i++) {
            if (screens.get(i).side == side) {
                idx = i;
                break;
            }
        }

        if (idx < 0) {
            Log.error("Tried to delete non-existing screen on side %s", side.toString());
            return;
        }

        if (level.isClientSide()) {
            if (screens.get(idx).browser != null) {
                screens.get(idx).browser.close(true);
                screens.get(idx).browser = null;
            }
        } else
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), new S2CMessageScreenUpdate(this.getBlockPos(), side)); //Delete the screen

        screens.remove(idx);

        if (!level.isClientSide()) {
            if (screens.isEmpty()) //No more screens: remove tile entity
                level.setBlockAndUpdate(getBlockPos(), BlockRegistry.SCREEN_BLOCk.get().defaultBlockState().setValue(ScreenBlock.hasTE, false));
            else
                setChanged();
        }
    }

    public void setResolution(BlockSide side, Vector2i res) {
        if (res.x < 1 || res.y < 1) {
            Log.warning("Call to TileEntityScreen.setResolution(%s) with suspicious values X=%d and Y=%d", side.toString(), res.x, res.y);
            return;
        }

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Tried to change resolution of non-existing screen on side %s", side.toString());
            return;
        }

        scr.resolution = res;
        scr.clampResolution();

        if (level.isClientSide()) {
            WebHub.PROXY.screenUpdateResolutionInGui(new Vector3i(getBlockPos()), side, res);

            if (scr.browser != null) {
                scr.browser.close(true);
                scr.browser = null; //Will be re-created by renderer
            }
        } else {
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.setResolution(this, side, res));
            setChanged();
        }
    }

    private static Player getLaserUser(ScreenData scr) {
        if (scr.laserUser != null) {
            if (!ScreenData.canControl(scr.laserUser) || scr.laserUser.isRemoved() || !scr.laserUser.getItemInHand(InteractionHand.MAIN_HAND).getItem().equals(ItemRegistry.LASER_POINTER.get()))
                scr.laserUser = null;
        }

        return scr.laserUser;
    }

    private static void checkLaserUserRights(ScreenData scr) {
        if (scr.laserUser != null && (scr.rightsFor(scr.laserUser) & ScreenRights.INTERACT) == 0)
            scr.laserUser = null;
    }

    public void clearLaserUser(BlockSide side) {
        ScreenData scr = getScreen(side);

        if (scr != null)
            scr.laserUser = null;
    }

    /**************************************** KEYBOARD SLOT (beta-18: ONE player per screen) ****************************************/

    /**
     * beta-18: only ONE player may use the keyboard on a screen side (the
     * owner asked for a hard limit so two players cannot fight over the
     * keyboard mode). The slot auto-expires when its holder disconnects,
     * dies or walks away, so a crashed client can never keep the keyboard
     * hostage. NOT serialized: after a server restart the slot is free.
     */
    public Player getKeyboardUser(ScreenData scr) {
        if (scr.keyboardUser == null)
            return null;

        Player ku = scr.keyboardUser;
        boolean gone = ku.isRemoved() || !ku.isAlive() || !ScreenData.canControl(ku);

        if (!gone && !level.isClientSide()) {
            double r = Math.max(16.0, CommonConfig.Sync.watchRange);
            gone = ku.distanceToSqr(getBlockPos().getX() + 0.5, getBlockPos().getY() + 0.5,
                    getBlockPos().getZ() + 0.5) > r * r;
        }

        if (gone)
            scr.keyboardUser = null;

        return scr.keyboardUser;
    }

    public void setKeyboardUser(ScreenData scr, Player ply) {
        scr.keyboardUser = ply;
    }

    /** Releases the slot when its holder closes the keyboard GUI (C2SMessageKbRelease). */
    public void releaseKeyboardUser(BlockSide side, Player ply) {
        ScreenData scr = getScreen(side);
        if (scr != null && scr.keyboardUser == ply)
            scr.keyboardUser = null;
    }

    /** Releases EVERY slot held by `ply` (used when a player disconnects). */
    public void releaseKeyboardUsers(Player ply) {
        for (int i = 0; i < screenCount(); i++) {
            ScreenData scr = getScreen(i);
            if (scr != null && scr.keyboardUser == ply)
                scr.keyboardUser = null;
        }
    }

    public void click(BlockSide side, Vector2i vec) {
        click(side, vec, null);
    }

    public void click(BlockSide side, Vector2i vec, @Nullable ServerPlayer sender) {
        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Attempt click non-existing screen of side %s", side.toString());
            return;
        }

        if (level.isClientSide())
            Log.warning("TileEntityScreen.click() from client side is useless...");
        else if (getLaserUser(scr) == null)
            // direct right-click: the driver has NO local apply for this path,
            // so the packet echo must also come back to the renderer themselves
            sendInputRelay(S2CMessageScreenUpdate.click(this, side, ClickControl.ControlType.CLICK, vec), sender, false);
    }

    public void sendInputRelay(Packet pkt, @Nullable ServerPlayer sender) {
        sendInputRelay(pkt, sender, true);
    }

    /**
     * echoSender=false for the paths where the driver does NOT apply the
     * event locally (the direct right-click on the screen): the packet must
     * also be delivered to the renderer even when they ARE the driver.
     */
    public void sendInputRelay(Packet pkt, @Nullable ServerPlayer sender, boolean excludeSender) {
        dbgTraceRelay("near");
        PacketTarget.TargetPoint tp = point(excludeSender ? sender : null, level, getBlockPos());
        WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> tp), pkt);
    }

    /** true while the self-test flag is active (-Dwd.autotest=1 also counts). */
    public static boolean wdAutotestFlag() {
        String p = System.getProperty("wd.autotest");
        return "true".equalsIgnoreCase(p) || "1".equals(p) || "1".equals(System.getenv("WD_AUTOTEST"));
    }

    /** beta-15 self-test probe: records the route when the autotest flag is on. */
    private static void dbgTraceRelay(String route) {
        if (wdAutotestFlag())
            dbgLastInputRelay = route;
    }

    /**
     * Mouse wheel over the screen (keyboard mode / laser). Client side:
     * applies the scroll to the local browser. Server side: re-broadcasts
     * it to the players around (except the sender), so the elected renderer
     * applies it to the shared browser (mirror sync).
     */
    public void scrollScreen(BlockSide side, @Nullable Player ply, Vector2i vec, double amount) {
        ScreenData scr = getScreen(side);
        if (scr == null)
            return;

        if (level.isClientSide()) {
            if (scr.browser != null)
                scr.browser.sendMouseScroll(vec.x, vec.y, amount);
        } else {
            // beta-14: input relay goes straight to the elected renderer
            // (see sendInputRelay) instead of an 8-block NEAR broadcast
            sendInputRelay(S2CMessageScreenUpdate.scroll(this, side, vec, amount),
                    ply instanceof ServerPlayer sp ? sp : null);
        }
    }

    public void handleMouseEvent(BlockSide side, ClickControl.ControlType event, @Nullable Vector2i vec, int button) {
        if (button > 2 || button < -1) return; //-1 = move-only, 0 = left, 1 = right, 2 = middle

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Attempt inject mouse events on non-existing screen of side %s", side.toString());
            return;
        }

        if (scr.browser != null) {
            dev.svvagga.webhub.utilities.browser.WDBrowser mcefBrowser = scr.browser;
            // NOTE: no button swapping. MCEF's browser already translates the
            // Minecraft button order (0=left, 1=right, 2=middle) to CEF.

            if (event == ClickControl.ControlType.CLICK) {
                mcefBrowser.sendMouseMove(vec.x, vec.y);                                            //Move to target
                mcefBrowser.sendMousePress(vec.x, vec.y, button);                              //Press
                mcefBrowser.sendMouseRelease(vec.x, vec.y, button);                            //Release
            } else if (event == ClickControl.ControlType.DOWN) {
                mcefBrowser.sendMouseMove(vec.x, vec.y);                                            //Move to target
                mcefBrowser.sendMousePress(vec.x, vec.y, button);                              //Press
            } else if (event == ClickControl.ControlType.MOVE)
                mcefBrowser.sendMouseMove(vec.x, vec.y);                                            //Move
            else if (event == ClickControl.ControlType.UP)
                mcefBrowser.sendMouseRelease(scr.lastMousePos.x, scr.lastMousePos.y, button);  //Release

            mcefBrowser.setFocus(true);

            if (vec != null) {
                scr.lastMousePos.x = vec.x;
                scr.lastMousePos.y = vec.y;
            }
        }
    }

//      public void updateJSRedstone(BlockSide side, Vector2i vec, int redstoneLevel) {
//              Screen scr = getScreen(side);
//              if (scr == null) {
//                      Log.error("Called updateJSRedstone on non-existing side %s", side.toString());
//                      return;
//              }
//
//              if (level.isClientSide()) {
//                      if (scr.browser != null)
//                              scr.browser.runJS("if(typeof webhubRedstoneCallback == \"function\") webhubRedstoneCallback(" + vec.x + ", " + vec.y + ", " + redstoneLevel + ");", "");
//              } else {
//                      boolean sendMsg = false;
//
//                      if (scr.redstoneStatus == null) {
//                              scr.setupRedstoneStatus(level, getBlockPos());
//                              sendMsg = true;
//                      } else {
//                              int idx = vec.y * scr.size.x + vec.x;
//
//                              if (scr.redstoneStatus.get(idx) != redstoneLevel) {
//                                      scr.redstoneStatus.set(idx, redstoneLevel);
//                                      sendMsg = true;
//                              }
//                      }
//
////            if (sendMsg)
////                WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.jsRedstone(this, side, vec, redstoneLevel));
//              }
//      }
//
//      public void handleJSRequest(ServerPlayer src, BlockSide side, int reqId, JSServerRequest req, Object[] data) {
//              if (level.isClientSide()) {
//                      Log.error("Called handleJSRequest client-side");
//                      return;
//              }
//
//              Screen scr = getScreen(side);
//              if (scr == null) {
//                      Log.error("Called handleJSRequest on non-existing side %s", side.toString());
//                      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, 403, "Invalid side"));
//                      return;
//              }
//
//              if (!scr.owner.uuid.equals(src.getGameProfile().id())) {
//                      Log.warning("Player %s (UUID %s) tries to use the redstone output API on a screen he doesn't own!", src.getName(), src.getGameProfile().id().toString());
//                      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, 403, "Only the owner can do that"));
//                      return;
//              }
//
//              if (scr.upgrades.stream().noneMatch(DefaultUpgrade.REDOUTPUT::matchesRedInput)) {
//                      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, 403, "Missing upgrade"));
//                      return;
//              }
//
//              if (req == JSServerRequest.CLEAR_REDSTONE) {
//                      final BlockPos.MutableBlockPos mbp = new BlockPos.MutableBlockPos();
//                      final Vector3i vec1 = new Vector3i(getBlockPos());
//                      final Vector3i vec2 = new Vector3i();
//
//                      for (int y = 0; y < scr.size.y; y++) {
//                              vec2.set(vec1);
//
//                              for (int x = 0; x < scr.size.x; x++) {
//                                      vec2.toBlock(mbp);
//
//                                      BlockState bs = level.getBlockState(mbp);
//                                      if (bs.getValue(BlockScreen.emitting))
//                                              level.setBlock(mbp, bs.setValue(BlockScreen.emitting, false), Block.UPDATE_ALL_IMMEDIATE);
//
//                                      vec2.add(side.right.x, side.right.y, side.right.z);
//                              }
//
//                              vec1.add(side.up.x, side.up.y, side.up.z);
//                      }
//
//                      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, new byte[0]));
//              } else if (req == JSServerRequest.SET_REDSTONE_AT) {
//                      int x = (Integer) data[0];
//                      int y = (Integer) data[1];
//                      boolean state = (Boolean) data[2];
//
//                      if (x < 0 || x >= scr.size.x || y < 0 || y >= scr.size.y)
//                              WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, 403, "Out of range"));
//                      else {
//                              BlockPos bp = (new Vector3i(getBlockPos())).addMul(side.right, x).addMul(side.up, y).toBlock();
//                              BlockState bs = level.getBlockState(bp);
//
//                              if (!bs.getValue(BlockScreen.emitting).equals(state))
//                                      level.setBlockAndUpdate(bp, bs.setValue(BlockScreen.emitting, state));
//
//                              WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, new byte[0]));
//                      }
//              } else
//                      WDNetworkRegistry.INSTANCE.send(PacketTarget.PLAYER.with(() -> src), new S2CMessageJSResponse(reqId, req, 400, "Invalid request"));
//      }

        // called from BlockEntitySetLevelMixin (26.x calls setLevel when a block
        // entity becomes live, which replaces Forge's onLoad hook)
    public void onLoad() {
        if (level.isClientSide()) {
            WebHub.PROXY.trackScreen(this, true);
        } else {
            dev.svvagga.webhub.sync.MediaPacket.register(this);
        }
    }

    public void onChunkUnloaded() {
        if (level.isClientSide()) {
            WebHub.PROXY.trackScreen(this, false);
            // keep the browser alive in the client cache so the page does not
            // reload when the player comes back
            WebHub.PROXY.suspendScreenBrowser(this);
            
        } else {
            dev.svvagga.webhub.sync.MediaPacket.unregister(this);
        }
    }

    private void updateAABB() {
        Vector3i origin = new Vector3i(getBlockPos());
        MutableAABB box = null;

        for (ScreenData scr : screens) {
            Vector3i f = scr.side.forward;

            int fx = Math.max(f.x, 0);
            int fy = Math.max(f.y, 0);
            int fz = Math.max(f.z, 0);
            int ox = 0;
            if (scr.side.equals(BlockSide.NORTH)) ox = 1;
            int oz = 0;
            if (
                    scr.side.equals(BlockSide.EAST) ||
                            scr.side.equals(BlockSide.TOP) ||
                            scr.side.equals(BlockSide.BOTTOM)
            ) oz = 1;

            if (box == null) {
                box = new MutableAABB(
                        origin.x + fx + ox,
                        origin.y + fy,
                        origin.z + fz + oz,

                        origin.x + ox + scr.side.right.x * scr.size.x + fx + scr.side.up.x * scr.size.y,
                        origin.y + scr.side.right.y * scr.size.x + fy + scr.side.up.y * scr.size.y,
                        origin.z + oz + scr.side.right.z * scr.size.x + fz + scr.side.up.z * scr.size.y
                );
            } else {
                box.expand(
                        origin.x + fx + ox,
                        origin.y + fy,
                        origin.z + fz + oz,

                        origin.x + ox + scr.side.right.x * scr.size.x + fx + scr.side.up.x * scr.size.y,
                        origin.y + scr.side.right.y * scr.size.x + fy + scr.side.up.y * scr.size.y,
                        origin.z + oz + scr.side.right.z * scr.size.x + fz + scr.side.up.z * scr.size.y
                );
            }
        }

        if (box == null) renderBB = new AABB(worldPosition);
        else renderBB = box.toMc();
    }

    @NotNull
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return renderBB;
    }

//      //FIXME: Not called if enableSoundDistance is false
//      public void updateTrackDistance(double d, float masterVolume) {
//              final WebHub wd = WebHub.INSTANCE;
//              boolean needsComputation = true;
//              int intPart = 0; //Need to initialize those because the compiler is stupid
//              int fracPart = 0;
//
//              for (Screen scr : screens) {
//                      if (scr.autoVolume && scr.videoType != null && scr.browser != null && !scr.browser.isPageLoading()) {
//                              if (needsComputation) {
//                                      float dist = (float) Math.sqrt(d);
//                                      float vol;
//
//                                      if (dist <= wd.avDist100)
//                                              vol = masterVolume * wd.ytVolume;
//                                      else if (dist >= wd.avDist0)
//                                              vol = 0.0f;
//                                      else
//                                              vol = (1.0f - (dist - wd.avDist100) / (wd.avDist0 - wd.avDist100)) * masterVolume * wd.ytVolume;
//
//                                      if (Math.abs(ytVolume - vol) < 0.5f)
//                                              return; //Delta is too small
//
//                                      ytVolume = vol;
//                                      intPart = (int) vol; //Manually convert to string, probably faster in that case...
//                                      fracPart = ((int) (vol * 100.0f)) - intPart * 100;
//                                      needsComputation = false;
//                              }
//
//                              scr.browser.runJS(scr.videoType.getVolumeJSQuery(intPart, fracPart), "");
//                      }
//              }
//      }

    /**
     * A defensive snapshot of the screen list for iteration from NON-client
     * threads (the CEF IPC thread calls updateClientSideURL / browser
     * searches): the live `screens` list is mutated by the client thread, and
     * an exception escaping a CEF callback is fatal for the game.
     */
    public ScreenData[] snapshotScreens() {
        try {
            return screens.toArray(new ScreenData[0]);
        } catch (Throwable t) {
            return new ScreenData[0];
        }
    }

    public void updateClientSideURL(dev.svvagga.webhub.utilities.browser.WDBrowser target, String url) {
        // HARDENING: called from the CEF IPC thread (onAddressChange) and the
        // URL poll (client thread). Never let anything escape: a throw on the
        // CEF thread crashes the whole game.
        try {
            if (dev.svvagga.webhub.utilities.serialization.Util.screenAddress(url)==null) return;
            for (ScreenData scr : snapshotScreens()) {
                if (scr.browser == target) {
                    // TODO: what? lol
                    String webUrl;
                    try {
                        webUrl = ScreenBlockEntity.url(url);
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                    boolean blacklisted = WebHub.isSiteBlacklisted(url);
                    scr.url = blacklisted ? WebHub.BLACKLIST_URL : url; //FIXME: This is an invalid fix for something that CANNOT be fixed
                    scr.videoType = VideoType.getTypeFromURL(scr.url);
                    ytVolume = Float.POSITIVE_INFINITY; //Force volume update

                    if (blacklisted && scr.browser != null)
                        scr.browser.loadURL(WebHub.BLACKLIST_URL);

                    // Content sync: this client navigated somewhere (link click,
                    // JS redirect, form submit, SPA pushState caught by the URL
                    // poll). Report it to the server so it can broadcast the new
                    // URL to every other player around the screen - all clients
                    // then load the same page. Blacklisted sites are NOT spread
                    // (each client blocks them on its own).
                    if (!blacklisted && level.isClientSide() && shouldSyncNavigation(url))
                        sendClientNavigate(scr.side, url);

                    break;
                }
            }
        } catch (Throwable t) {
            Log.warningEx("updateClientSideURL failed (game keeps running)", t);
        }
    }

    /**
     * Reports a navigation to the server (which broadcasts it to every other
     * player tracking the screen). Skipped when the exact same URL was already
     * reported or the 200ms throttle window is still open; the URL poll
     * retries throttled navigations automatically.
     */
    public void sendClientNavigate(BlockSide side, String url) {
        if (dev.svvagga.webhub.utilities.serialization.Util.screenAddress(url)==null)
            return;

        ScreenData scr = getScreen(side);
        if (scr == null || url.length() > 8192 || url.equals(scr.lastSyncedUrl))
            return;

        long now = System.currentTimeMillis();
        if (now - scr.lastNavigationMs < 200L)
            return;

        scr.lastNavigationMs = now;
        scr.lastSyncedUrl = url;
        WDNetworkRegistry.INSTANCE.sendToServer(
                new dev.svvagga.webhub.net.server_bound.C2SMessageScreenNavigate(this, side, url));
    }

    /**
     * true when this client is connected to a server (dedicated or LAN/integrated).
     * wd:// pages are internal service pages (blacklist notice, downloader...)
     * and are never synced - every client serves its own.
     */
    private static boolean shouldSyncNavigation(String url) {
        if (url == null || url.isEmpty() || url.startsWith("wd://"))
            return false;

        return WebHub.PROXY.hasServerConnection();
    }

    public void addFriend(ServerPlayer ply, BlockSide side, NameUUIDPair pair) {
        if (!level.isClientSide()) {
            ScreenData scr = getScreen(side);
            if (scr == null) {
                Log.error("Tried to add friend to invalid screen side %s", side.toString());
                return;
            }

            if (!scr.friends.contains(pair)) {
                scr.friends.add(pair);
                (new ScreenConfigData(new Vector3i(getBlockPos()), side, scr)).updateOnly().sendTo(point(level, getBlockPos()));
                setChanged();
            }
        }
    }

    public void removeFriend(ServerPlayer ply, BlockSide side, NameUUIDPair pair) {
        if (!level.isClientSide()) {
            ScreenData scr = getScreen(side);
            if (scr == null) {
                Log.error("Tried to remove friend from invalid screen side %s", side.toString());
                return;
            }

            if (scr.friends.remove(pair)) {
                checkLaserUserRights(scr);
                (new ScreenConfigData(new Vector3i(getBlockPos()), side, scr)).updateOnly().sendTo(point(level, getBlockPos()));
                setChanged();
            }
        }
    }

    public void setRights(ServerPlayer ply, BlockSide side, int fr, int or) {
        if (!level.isClientSide()) {
            ScreenData scr = getScreen(side);
            if (scr == null) {
                Log.error("Tried to change rights of invalid screen on side %s", side.toString());
                return;
            }

            scr.friendRights = fr;
            scr.otherRights = or;

            checkLaserUserRights(scr);
            (new ScreenConfigData(new Vector3i(getBlockPos()), side, scr)).updateOnly().sendTo(point(level, getBlockPos()));
            setChanged();
        }
    }

    public void type(BlockSide side, String text, BlockPos soundPos) {
        type(side, text, soundPos, null);
    }

    public void type(BlockSide side, String text, BlockPos soundPos, @Nullable ServerPlayer sender) {
        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Tried to type on invalid screen on side %s", side.toString());
            return;
        }

        if (level.isClientSide()) {
            if (scr.browser != null) {
                dev.svvagga.webhub.utilities.browser.WDBrowser mcefBrowser = scr.browser;
                try {
                    if (text.startsWith("t")) {
                        for (int i = 1; i < text.length(); i++) {
                            char chr = text.charAt(i);
                            if (chr == 1)
                                break;

                            mcefBrowser.sendKeyTyped(chr, 0);
                        }
                    } else {
                        TypeData[] data = WebHub.GSON.fromJson(text, TypeData[].class);

                        for (TypeData ev : data) {
                            // NOTE: key codes are raw GLFW key codes here; the
                            // MCEF java-cef fork consumes them directly (no
                            // AWT/Windows VK remapping like the old stack).

                            // Enter / Backspace / Delete are forwarded as raw
                            // key-downs AND as their character equivalents:
                            // some pages only react to one of the two.
                            switch (ev.getAction()) {
                                case PRESS -> {
                                    mcefBrowser.sendKeyPress(ev.getKeyCode(), ev.getScanCode(), ev.getModifier());
                                    int k = ev.getKeyCode();
                                    if (k == 257 || k == 335)
                                        mcefBrowser.sendKeyTyped('\r', ev.getModifier()); // enter / numpad enter
                                    else if (k == 259)
                                        mcefBrowser.sendKeyTyped('\b', ev.getModifier()); // backspace
                                    else if (k == 261)
                                        mcefBrowser.sendKeyTyped((char) 127, ev.getModifier()); // delete
                                }
                                case RELEASE ->
                                        mcefBrowser.sendKeyRelease(ev.getKeyCode(), ev.getScanCode(), ev.getModifier());
                                case TYPE ->
                                        mcefBrowser.sendKeyTyped((char) ev.getKeyCode(), ev.getModifier());

                                default -> throw new RuntimeException("Invalid type action '" + ev.getAction() + '\'');
                            }
                        }
                    }
                } catch (Throwable t) {
                    Log.warningEx("Suspicious keyboard type packet received...", t);
                }
            }
        } else {
            // beta-18: typing is reserved to THE keyboard user of this side
            // (the 1-player limit). Cat easter eggs type with sender == null
            // and pass through like before.
            Player kbu = getKeyboardUser(scr);
            if (kbu != null && sender != null && kbu != sender)
                return;

            // beta-14: typing is an input relay - it must reach the elected
            // renderer DIRECTLY, not just players within 8 blocks of the screen
            sendInputRelay(S2CMessageScreenUpdate.type(this, side, text), sender);

            if (soundPos != null)
                playSoundAt(WebHub.INSTANCE.soundTyping, soundPos, 0.25f, 1.f);
        }
    }

    private void playSoundAt(SoundEvent snd, BlockPos at, float vol, float pitch) {
        double x = at.getX();
        double y = at.getY();
        double z = at.getZ();

        level.playSound(null, x + 0.5, y + 0.5, z + 0.5, snd, SoundSource.BLOCKS, vol, pitch);
    }

//      public void updateUpgrades(BlockSide side, ItemStack[] upgrades) {
//              if (!level.isClientSide()) {
//                      Log.error("Tried to call TileEntityScreen.updateUpgrades() from server side...");
//                      return;
//              }
//
//              Screen scr = getScreen(side);
//              if (scr == null) {
//                      Log.error("Tried to update upgrades on invalid screen on side %s", side.toString());
//                      return;
//              }
//
//              scr.upgrades.clear();
//              Collections.addAll(scr.upgrades, upgrades);
//
//              if (scr.browser != null)
//                      scr.browser.runJS("if(typeof webhubUpgradesChanged == \"function\") webhubUpgradesChanged();", "");
//      }

    private static String safeName(ItemStack is) {
        return is.getItem().getName(is).getString();
    }

    //If equal is null, no duplicate check is preformed
    public boolean addUpgrade(BlockSide side, ItemStack is, @Nullable Player player, boolean abortIfExisting) {
        if (level.isClientSide()) {
            IUpgrade itemAsUpgrade = (IUpgrade) is.getItem();
            ScreenData scr = getScreen(side);
//            if (abortIfExisting && scr.upgrades.stream().anyMatch(otherStack -> itemAsUpgrade.isSameUpgrade(is, otherStack)))
//                return false; //Upgrade already exists
            ItemStack isCopy = is.copy(); //FIXME: Duct tape fix, because the original stack will be shrinked
            scr.upgrades.add(isCopy);
            itemAsUpgrade.onInstall(this, side, player, isCopy);
            return false;
        }

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Tried to add an upgrade on invalid screen on side %s", side.toString());
            return false;
        }

        if (!(is.getItem() instanceof IUpgrade)) {
            Log.error("Tried to add a non-upgrade item %s to screen (%s does not implement IUpgrade)", safeName(is), is.getItem().getClass().getCanonicalName());
            return false;
        }

        if (scr.upgrades.size() >= 16) {
            Log.error("Can't insert upgrade %s in screen %s at %s: too many upgrades already!", safeName(is), side.toString(), getBlockPos().toString());
            return false;
        }

        IUpgrade itemAsUpgrade = (IUpgrade) is.getItem();
        if (abortIfExisting && scr.upgrades.stream().anyMatch(otherStack -> itemAsUpgrade.isSameUpgrade(is, otherStack)))
            return false; //Upgrade already exists

        ItemStack isCopy = is.copy(); //FIXME: Duct tape fix, because the original stack will be shrinked
        isCopy.setCount(1);

        scr.upgrades.add(isCopy);
        if (player != null && !player.level().isClientSide()) {
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.upgrade(this, side, true, is));
            itemAsUpgrade.onInstall(this, side, player, isCopy);
            playSoundAt(WebHub.INSTANCE.soundUpgradeAdd, getBlockPos(), 1.0f, 1.0f);
        }
        setChanged();
        return true;
    }

    public boolean hasUpgrade(BlockSide side, ItemStack is) {
        ScreenData scr = getScreen(side);
        if (scr == null)
            return false;

        if (!(is.getItem() instanceof IUpgrade))
            return false;

        IUpgrade itemAsUpgrade = (IUpgrade) is.getItem();
        return scr.upgrades.stream().anyMatch(otherStack -> itemAsUpgrade.isSameUpgrade(is, otherStack));
    }

    public boolean hasUpgrade(BlockSide side, DefaultUpgrade du) {
        ScreenData scr = getScreen(side);
        if (du == DefaultUpgrade.LASERMOUSE) {
            return scr != null && scr.upgrades.stream().anyMatch(du::matchesLaserMouse);
        } else {
            return false;
        }
    }

    public void removeUpgrade(BlockSide side, ItemStack is, @Nullable Player player) {
        if (level.isClientSide())
            return;

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Tried to remove an upgrade on invalid screen on side %s", side.toString());
            return;
        }

        if (!(is.getItem() instanceof IUpgrade)) {
            Log.error("Tried to remove a non-upgrade item %s to screen (%s does not implement IUpgrade)", safeName(is), is.getItem().getClass().getCanonicalName());
            return;
        }

        int idxToRemove = -1;
        IUpgrade itemAsUpgrade = (IUpgrade) is.getItem();

        for (int i = 0; i < scr.upgrades.size(); i++) {
            if (itemAsUpgrade.isSameUpgrade(is, scr.upgrades.get(i))) {
                idxToRemove = i;
                break;
            }
        }

        if (idxToRemove >= 0) {
            dropUpgrade(scr.upgrades.get(idxToRemove), side, player);
            scr.upgrades.remove(idxToRemove);
            if (player != null && !player.level().isClientSide()) {
                WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.upgrade(this, side, false, is));
                playSoundAt(WebHub.INSTANCE.soundUpgradeDel, getBlockPos(), 1.0f, 1.0f);
            }
            setChanged();
        } else
            Log.warning("Tried to remove non-existing upgrade %s to screen %s at %s", safeName(is), side.toString(), getBlockPos().toString());
    }

    private void dropUpgrade(ItemStack is, BlockSide side, @Nullable Player ply) {
        if (!((IUpgrade) is.getItem()).onRemove(this, side, ply, is)) { //Drop upgrade item
            boolean spawnDrop = true;

            if (ply != null) {
                if (ply.isCreative() || ply.addItem(is))
                    spawnDrop = false; //If in creative or if the item was added to the player's inventory, don't spawn drop entity
            }

            if (spawnDrop) {
                Vector3f pos = new Vector3f((float) this.getBlockPos().getX(), (float) this.getBlockPos().getY(), (float) this.getBlockPos().getZ());
                pos.addMul(side.backward.toFloat(), 1.5f);

                if (level != null) {
                    level.addFreshEntity(new ItemEntity(level, pos.x, pos.y, pos.z, is));
                }
            }
        }
    }

    private ScreenData getScreenForLaserOp(BlockSide side, Player ply) {
        if (level.isClientSide())
            return null;

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Called laser operation on invalid screen on side %s", side.toString());
            return null;
        }

        if ((scr.rightsFor(ply) & ScreenRights.INTERACT) == 0)
            return null; //Don't output an error, it can 'legally' happen

        if (scr.upgrades.stream().noneMatch(DefaultUpgrade.LASERMOUSE::matchesLaserMouse)) {
            Log.error("Called laser operation on side %s, but it's missing the laser sensor upgrade", side.toString());
            return null;
        }

        return scr; //Okay, go for it...
    }

    public void laserDownMove(BlockSide side, Player ply, Vector2i pos, boolean down, int button) {
        ScreenData scr = getScreenForLaserOp(side, ply);

        if (scr != null) {
            // beta-14: laser input must reach the elected renderer directly
            // (see sendInputRelay) - the old 8-block NEAR broadcast dropped
            // laser moves/clicks whenever the renderer was further away
            ServerPlayer sp = ply instanceof ServerPlayer s ? s : null;
            if (button == -1)
                sendInputRelay(S2CMessageScreenUpdate.click(this, side, ClickControl.ControlType.MOVE, pos), sp);
            else if (down)
                sendInputRelay(S2CMessageScreenUpdate.click(this, side, ClickControl.ControlType.DOWN, pos), sp);
            else
                sendInputRelay(S2CMessageScreenUpdate.click(this, side, ClickControl.ControlType.UP, pos), sp);
        }
    }

    public void laserUp(BlockSide side, Player ply, int button) {
        ScreenData scr = getScreenForLaserOp(side, ply);

        if (scr != null) {
            if (getLaserUser(scr) == ply) {
                scr.laserUser = null;
                // beta-14: direct relay to the elected renderer (see sendInputRelay)
                sendInputRelay(S2CMessageScreenUpdate.click(this, side, ClickControl.ControlType.UP, null),
                        ply instanceof ServerPlayer s ? s : null);
            }
        }
    }

    public void onDestroy(@Nullable Player ply) {
        for (ScreenData scr : screens) {
            scr.upgrades.forEach(is -> dropUpgrade(is, scr.side, ply));
            scr.upgrades.clear();
        }

        WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.turnOff(getBlockPos(), null));
    }

    /**
     * Set right before vanilla calls setRemoved() on a CLIENT chunk unload
     * (LevelChunkUnloadMixin): vanilla unloads chunks by calling
     * BlockEntity#setRemoved() directly, which used to be indistinguishable
     * from a real screen removal and destroyed the browser page + the
     * mirror-sync watcher state on every chunk unload.
     */
    private boolean clientChunkUnload;

    /** Called by LevelChunkUnloadMixin (client side only). */
    public void markClientChunkUnload() {
        clientChunkUnload = true;
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide()) {
            if (clientChunkUnload) {
                // chunk unload: keep the page alive in the browser cache and
                // KEEP the mirror-sync watcher state (the picture resumes as
                // soon as the chunk comes back)
                clientChunkUnload = false;
                onChunkUnloaded();
            } else {
                // real removal (block broken / world switch): close the
                // browsers and drop the mirror state; the screens list itself
                // is kept (it is serialized when the chunk unloads)
                for (ScreenData scr : screens) {
                    if (scr.browser != null) {
                        scr.browser.close(true);
                        scr.browser = null;
                    }
                }

                WebHub.PROXY.trackScreen(this, false);
            }
        } else if (level != null) {
            dev.svvagga.webhub.sync.MediaPacket.unregister(this);
        }

        super.setRemoved();
    }

    public void disableScreen(BlockSide side) {
        ScreenData remove = null;
        for (ScreenData screen : screens) {
            if (screen.side == side) {
                remove = screen;
                break;
            }
        }

        if (remove == null) return;

        if (level != null && !level.isClientSide()) {
            final ScreenData scrn = remove;
            remove.upgrades.forEach(is -> dropUpgrade(is, scrn.side, null));
        }

        remove.upgrades.clear();
        if (remove.browser != null)
            remove.browser.close(true);
        screens.remove(remove);
    }

    public void claim(BlockSide side, Player newOwner) {
        if (level.isClientSide()) {
            Log.error("Called TileEntityScreen.claim() on client...");
            return;
        }

        if (newOwner == null) {
            Log.error("Called TileEntityScreen.claim() with null owner");
            return;
        }

        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Called TileEntityScreen.claim() on invalid screen on side %s", side.toString());
            return;
        }

        if (scr.owner != null || !ScreenData.canControl(newOwner)) return;
        scr.owner = new NameUUIDPair(newOwner.getGameProfile());
        WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.owner(this, side, scr.owner));
        checkLaserUserRights(scr);
        setChanged();
    }

    public void setRotation(BlockSide side, Rotation rot) {
        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Trying to change rotation of invalid screen on side %s", side.toString());
            return;
        }

        if (level.isClientSide()) {
            boolean oldWasVertical = scr.rotation.isVertical;
            scr.rotation = rot;

            WebHub.PROXY.screenUpdateRotationInGui(new Vector3i(getBlockPos()), side, rot);

            if (scr.browser != null && oldWasVertical != rot.isVertical) {
                scr.browser.close(true);
                scr.browser = null; //Will be re-created by renderer
            }
        } else {
            scr.rotation = rot;
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.rotation(this, side, rot));
            setChanged();
        }
    }

//      public void evalJS(BlockSide side, String code) {
//              Screen scr = getScreen(side);
//              if (scr == null) {
//                      Log.error("Trying to run JS code on invalid screen on side %s", side.toString());
//                      return;
//              }
//
//              if (level.isClientSide()) {
//                      if (scr.browser != null)
//                              scr.browser.runJS(code, "");
//              }
////        else WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.js(this, side, code));
//      }

    public void setPictureFade(BlockSide side, int av) {
        ScreenData scr = getScreen(side);
        if (scr == null) {
            Log.error("Trying to change picture fade on invalid screen (side %s)", side.toString());
            return;
        }

        if (av < 0 || av > 128) return;
        scr.pictureFade = av;

        if (level.isClientSide())
            WebHub.PROXY.screenUpdateFadeInGui(new Vector3i(getBlockPos()), side, av);
        else {
            WDNetworkRegistry.INSTANCE.send(PacketTarget.NEAR.with(() -> point(level, getBlockPos())), S2CMessageScreenUpdate.pictureFade(this, side, av));
            setChanged();
        }
    }

    public void deactivate() {
        for (ScreenData screen : screens) {
            if (screen.browser != null) {
                screen.browser.close(true);
                screen.browser = null;
            }
        }
    }

    public void activate() {
        for (ScreenData screen : screens) {
            if (screen.browser == null) {
                screen.createBrowser(this, false);
            }
        }
    }

    public void interact(BlockHitResult result, Consumer<Vector2i> func) {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof ScreenBlock) {
            Vector3i pos = new Vector3i(result.getBlockPos());
            BlockSide side = BlockSide.values()[result.getDirection().ordinal()];

            Multiblock.findOrigin(level, pos, side, null);

            //Since rights aren't synchronized, let the server check them for us...
            ScreenData scr = this.getScreen(side);

            if (scr != null && scr.browser != null) {
                Vector2i tmp = computeHit(result, pos, side, scr);
                if (tmp != null)
                    func.accept(tmp);
            }
        }
    }

    /**
     * Mirror-aware client interact: like {@link #interact}, but ALSO passes
     * when this client has NO local browser because it is a mirror-sync
     * watcher (the input is then relayed to the elected renderer's browser).
     * `mirrored` comes from the client-side StreamMirrorManager.
     */
    public void clientInteract(BlockHitResult result, boolean allowMirror, Consumer<Vector2i> func) {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof ScreenBlock))
            return;

        Vector3i pos = new Vector3i(result.getBlockPos());
        BlockSide side = BlockSide.values()[result.getDirection().ordinal()];
        Multiblock.findOrigin(level, pos, side, null);

        ScreenData scr = getScreen(side);
        if (scr == null)
            return;

        if (scr.browser == null && !(allowMirror && level.isClientSide()))
            return;

        Vector2i tmp = computeHit(result, pos, side, scr);
        if (tmp != null)
            func.accept(tmp);
    }

    /** Maps a block hit result to the browser pixel it lands on (null when off-screen). */
    @Nullable
    public static Vector2i computeHit(BlockHitResult result, Vector3i pos, BlockSide side, ScreenData scr) {
        float hitX = ((float) result.getLocation().x) - (float) pos.x;
        float hitY = ((float) result.getLocation().y) - (float) pos.y;
        float hitZ = ((float) result.getLocation().z) - (float) pos.z;
        Vector2i tmp = new Vector2i();

        if (ScreenBlock.hit2pixels(side, result.getBlockPos(), new Vector3i(result.getBlockPos()), scr, hitX, hitY, hitZ, tmp))
            return tmp;

        return null;
    }

    public BlockHitResult trace(BlockSide side, Vec3 start, Vec3 look) {
        AABB box = getRenderBoundingBox();
        double pHitDistance = box.distanceToSqr(start) + 2;

        Vec3 vec32 = start.add(look.x * pHitDistance, look.y * pHitDistance, look.z * pHitDistance);

        box = box.move(
                -getBlockPos().getX(),
                -getBlockPos().getY(),
                -getBlockPos().getZ()
        );

        BlockHitResult bhr = AABB.clip(Arrays.asList(box), start, vec32, getBlockPos());
        if (bhr == null || bhr.getType() != HitResult.Type.BLOCK || bhr.getDirection().ordinal() != side.ordinal()) {
            bhr = AABB.clip(Arrays.asList(box), vec32, start, getBlockPos());
            if (bhr == null || bhr.getType() != HitResult.Type.BLOCK || bhr.getDirection().ordinal() != side.ordinal()) {
                return BlockHitResult.miss(
                        vec32,
                        bhr == null ? Direction.getNearest(new net.minecraft.core.Vec3i((int) Math.round(look.x), (int) Math.round(look.y), (int) Math.round(look.z)), Direction.SOUTH).getOpposite() : bhr.getDirection(),
                        getBlockPos()
                );
            }
        }

        return bhr;
    }

//    @Override
//    public boolean shouldRefresh(Level world, BlockPos pos, @NotNull BlockState oldState, @NotNull BlockState newState) {
//        if(oldState.getBlock() != WebHub.INSTANCE.blockScreen || newState.getBlock() != WebHub.INSTANCE.blockScreen)
//            return true;
//
//        return oldState.getValue(BlockScreen.hasTE) != newState.getValue(BlockScreen.hasTE);
//    }
}

