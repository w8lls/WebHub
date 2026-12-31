package dev.svvagga.webhub.mixins;

import java.io.DataInput;
import java.util.Set;
import net.minecraft.nbt.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Upgrade disk data before registry codecs see it. No legacy registrations or duplicate items. */
@Mixin(NbtIo.class)
public abstract class LegacyDataMixin {
    @Inject(method="read(Ljava/io/DataInput;Lnet/minecraft/nbt/NbtAccounter;)Lnet/minecraft/nbt/CompoundTag;",
            at=@At("RETURN"))
    private static void webhub$migrate(DataInput in, NbtAccounter limit, CallbackInfoReturnable<CompoundTag> cir) {
        dev.svvagga.webhub.LegacyData.convert(cir.getReturnValue());
    }
}
