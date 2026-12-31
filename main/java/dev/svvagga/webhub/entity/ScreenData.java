package dev.svvagga.webhub.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.config.CommonConfig;
import dev.svvagga.webhub.core.ScreenRights;
import dev.svvagga.webhub.utilities.*;
import dev.svvagga.webhub.utilities.browser.WDBrowser;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.UUID;

public class ScreenData {
    public BlockSide side;
    public Vector2i size;
    public Vector2i resolution;
    public Rotation rotation = Rotation.ROT_0;
    public String url;
    protected VideoType videoType;
    public NameUUIDPair owner;
    public ArrayList<NameUUIDPair> friends;
    public int friendRights;
    public int otherRights;
    public WDBrowser browser;
    public ArrayList<ItemStack> upgrades;
    public boolean doTurnOnAnim;
    public long turnOnTime;
    public Player laserUser;
    /**
     * beta-18: the ONE player currently using the keyboard on this screen
     * side (limit requested by the server owner). Server-side runtime state
     * only - never serialized, always null on the client.
     */
    public Player keyboardUser;
    public final Vector2i lastMousePos = new Vector2i();
    public NibbleArray redstoneStatus; //null on client
    public boolean autoVolume = true;
    public int pictureFade = 12;
    public String syncGroup="";
    public long groupVersion;

    public final dev.svvagga.webhub.sync.Playback playback = new dev.svvagga.webhub.sync.Playback();
    public String lastSyncedUrl;
    public long lastNavigationMs;

    public int mouseType;

    public static ScreenData deserialize(ValueInput in) {
        ScreenData ret = new ScreenData();
        ret.side = BlockSide.values()[in.getByteOr("Side", (byte) 0)];
        ret.size = new Vector2i(in.getIntOr("Width", 1), in.getIntOr("Height", 1));
        ret.resolution = new Vector2i(in.getIntOr("ResolutionX", 0), in.getIntOr("ResolutionY", 0));
        ret.rotation = Rotation.values()[in.getByteOr("Rotation", (byte) 0)];
        ret.url = dev.svvagga.webhub.utilities.serialization.Util.publicAddress(in.getStringOr("URL", ""));
        ret.playback.load(in);
        ret.syncGroup=in.getStringOr("WebHubGroup","");
        ret.groupVersion=in.getLongOr("GroupVersion",0);
        ret.videoType = VideoType.getTypeFromURL(ret.url);

        if (ret.resolution.x <= 0 || ret.resolution.y <= 0) {
            float psx = ((float) ret.size.x) * 16.f - 4.f;
            float psy = ((float) ret.size.y) * 16.f - 4.f;
            float scale = Math.max(2.f, (float) CommonConfig.Screen.resolutionScale);
            psx *= scale;
            psy *= scale;

            ret.resolution.x = (int) psx;
            ret.resolution.y = (int) psy;
        }

        if (!in.getStringOr("OwnerName", "").isEmpty()) {
            String name = in.getStringOr("OwnerName", "");
            UUID uuid = readUUID(in);
            if (!uuid.equals(new UUID(0, 0))) ret.owner = new NameUUIDPair(name, uuid);
        }

        ret.friends = new ArrayList<>();
        var friends = in.childrenListOrEmpty("Friends");
        for (var fin : friends)
            ret.friends.add(new NameUUIDPair(fin.getStringOr("Name", ""), readUUID(fin, "UUID")));

        ret.friendRights = in.getByteOr("FriendRights", (byte) 0);
        ret.otherRights = in.getByteOr("OtherRights", (byte) 0);

        ret.upgrades = new ArrayList<>();
        var upgrades = in.listOrEmpty("Upgrades", ItemStack.CODEC);
        for (ItemStack is : upgrades)
            ret.upgrades.add(is);

        ret.pictureFade = Math.clamp(in.getIntOr("PictureFade",12),0,128);
        ret.autoVolume = in.getBooleanOr("AutoVolume", false);

        return ret;
    }

    private static UUID readUUID(ValueInput in) {
        return new UUID(in.getLongOr("OwnerUUIDMost", 0), in.getLongOr("OwnerUUIDLeast", 0));
    }

    private static UUID readUUID(ValueInput in, String prefix) {
        return new UUID(in.getLongOr(prefix + "Most", 0), in.getLongOr(prefix + "Least", 0));
    }

    public void serialize(ValueOutput out) {
        out.putByte("Side", (byte) side.ordinal());
        out.putInt("Width", size.x);
        out.putInt("Height", size.y);
        out.putInt("ResolutionX", resolution.x);
        out.putInt("ResolutionY", resolution.y);
        out.putByte("Rotation", (byte) rotation.ordinal());
        out.putString("URL", url);
        playback.save(out);
        if(!syncGroup.isEmpty()){
            out.putString("WebHubGroup",syncGroup);
            out.putLong("GroupVersion",groupVersion);
        }

        if (owner != null) {
            out.putString("OwnerName", owner.name);
            out.putLong("OwnerUUIDMost", owner.uuid.getMostSignificantBits());
            out.putLong("OwnerUUIDLeast", owner.uuid.getLeastSignificantBits());
        }

        var friendsOut = out.childrenList("Friends");
        for (NameUUIDPair f : friends) {
            var nf = friendsOut.addChild();
            nf.putString("Name", f.name);
            nf.putLong("UUIDMost", f.uuid.getMostSignificantBits());
            nf.putLong("UUIDLeast", f.uuid.getLeastSignificantBits());
        }

        out.putByte("FriendRights", (byte) friendRights);
        out.putByte("OtherRights", (byte) otherRights);

        var upgradesOut = out.list("Upgrades", ItemStack.CODEC);
        for (ItemStack is : upgrades)
            upgradesOut.add(is);

        out.putInt("PictureFade",pictureFade);
        out.putBoolean("AutoVolume", autoVolume);
    }

    private static final net.minecraft.resources.Identifier MANAGE =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("webhub","screen.manage");
    private static final boolean LUCKPERMS = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("luckperms");
    // Hint for local input only. Never consulted for an authoritative server action.
    public static boolean clientManage;
    public static boolean canControl(Player player) {
        if (player == null || player.isSpectator()) return false;
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            if (serverPlayer.level().getServer().getPlayerList().isOp(
                    new net.minecraft.server.players.NameAndId(serverPlayer.getGameProfile()))) return true;
            // LuckPerms maps the Fabric v1 key webhub:screen.manage to webhub.screen.manage.
            return LUCKPERMS && ((net.fabricmc.fabric.api.permission.v1.PermissionContextOwner)serverPlayer)
                    .checkPermission(MANAGE, false);
        }
        return player.level().isClientSide() && clientManage;
    }

    public int rightsFor(Player player) {
        return canControl(player) ? ScreenRights.ALL : ScreenRights.NONE;
    }

    // A stored owner UUID is not an authenticated player.
    public int rightsFor(UUID uuid) { return ScreenRights.NONE; }

    public void setupRedstoneStatus(Level world, BlockPos start) {
        if (world.isClientSide()) {
            Log.warning("Called Screen.setupRedstoneStatus() on client.");
            return;
        }

        if (redstoneStatus != null) {
            Log.warning("Called Screen.setupRedstoneStatus() on server, but redstone status is non-null");
            return;
        }

        Direction[] VALUES = Direction.values();
        redstoneStatus = new NibbleArray(size.x * size.y);
        final Direction facing = VALUES[side.reverse().ordinal()];
        final ScreenIterator it = new ScreenIterator(start, side, size);

        while (it.hasNext()) {
            int idx = it.getIndex();
            redstoneStatus.set(idx, world.getSignal(it.next(), facing));
        }
    }


    public void clampResolution() {
        if (resolution.x > CommonConfig.Screen.maxResolutionX) {
            float newY = ((float) resolution.y) * ((float) CommonConfig.Screen.maxResolutionX) / ((float) resolution.x);
            resolution.x = CommonConfig.Screen.maxResolutionX;
            resolution.y = Math.max(1,(int)newY);
        }

        if (resolution.y > CommonConfig.Screen.maxResolutionY) {
            float newX = ((float) resolution.x) * ((float) CommonConfig.Screen.maxResolutionY) / ((float) resolution.y);
            resolution.x = Math.max(1,(int)newX);
            resolution.y = CommonConfig.Screen.maxResolutionY;
        }
    }

    /**
     * The browser itself is created by the client proxy: common code must not
     * touch CEF types.
     */
    public void createBrowser(ScreenBlockEntity be, boolean doAnim) {
        WebHub.PROXY.createScreenBrowser(be, this, doAnim);
    }
}
