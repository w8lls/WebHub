package dev.svvagga.webhub.sync;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.svvagga.webhub.entity.*;
import dev.svvagga.webhub.net.WDNetworkRegistry;
import dev.svvagga.webhub.utilities.Multiblock;
import dev.svvagga.webhub.utilities.data.BlockSide;
import dev.svvagga.webhub.utilities.math.Vector3i;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Explicit groups are scoped to one dimension. No matching by URL or owner. */
public final class ScreenGroups {
    private static boolean copying;
    private static long version;
    public static void register(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->
            dispatcher.register(Commands.literal("webhubgroup")
                .then(Commands.argument("name",StringArgumentType.word()).executes(ctx->{
                    var player=ctx.getSource().getPlayerOrException();
                    if(!ScreenData.canControl(player))return 0;
                    String name=StringArgumentType.getString(ctx,"name");
                    if(!name.matches("[a-zA-Z0-9_-]{1,32}"))return 0;
                    if(!(player.pick(12,1,false) instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK)return 0;
                    var side=BlockSide.values()[hit.getDirection().ordinal()];
                    var pos=new Vector3i(hit.getBlockPos());
                    Multiblock.findOrigin(player.level(),pos,side,null);
                    if(!(player.level().getBlockEntity(pos.toBlock()) instanceof ScreenBlockEntity be))return 0;
                    var s=be.getScreen(side);
                    if(s==null)return 0;
                    s.syncGroup=name.equals("off")?"":name;
                    s.groupVersion=0;be.setChanged();
                    if(!s.syncGroup.isEmpty()&&!refresh(be,s))publish(be,s);
                    player.sendSystemMessage(Component.literal("WebHub • "+name));
                    return 1;
                }))));
    }
    static boolean refresh(ScreenBlockEntity dest,ScreenData s){
        ScreenData newest=s;
        for(var be:MediaPacket.screens){
            if(be.isRemoved()||be.getLevel()!=dest.getLevel())continue;
            for(int i=0;i<be.screenCount();i++){
                var candidate=be.getScreen(i);
                if(candidate.groupVersion>newest.groupVersion && candidate.syncGroup.equals(s.syncGroup))
                    newest=candidate;
            }
        }
        if(newest==s)return false;
        copy(newest,dest,s);
        return true;
    }
    public static void publish(ScreenBlockEntity source,ScreenData s){
        if(copying||s.syncGroup.isEmpty()||source.getLevel()==null||source.getLevel().isClientSide())return;
        s.groupVersion=version=Math.max(System.currentTimeMillis(),Math.max(version,s.groupVersion)+1);
        for(var be:MediaPacket.screens){
            if(be.isRemoved()||be.getLevel()!=source.getLevel())continue;
            for(int i=0;i<be.screenCount();i++){
                var target=be.getScreen(i);
                if(target!=s&&target.syncGroup.equals(s.syncGroup))copy(s,be,target);
            }
        }
    }
    private static void copy(ScreenData from,ScreenBlockEntity dest,ScreenData to){
        copying=true;
        try{
            if(!from.url.equals(to.url))dest.setScreenURL(to.side,from.url);
            to.groupVersion=from.groupVersion;
            var state=to.playback;
            double at=from.playback.position();
            if(at>=0){
                state.set(at,from.playback.paused);
                state.expanded=from.playback.expanded;
                state.revision++;
                var msg=new MediaPacket(MediaPacket.RESTORE,dest.getBlockPos(),to.side,to.url,at,state.paused,
                        state.expanded,System.nanoTime(),0,state.revision);
                for(var p:PlayerLookup.tracking(dest))WDNetworkRegistry.sendToPlayer(msg,p);
            }else state.reset();
            dest.setChanged();
        }catch(java.io.IOException ignored){}
        finally{copying=false;}
    }
}
