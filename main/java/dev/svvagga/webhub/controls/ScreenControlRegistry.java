package dev.svvagga.webhub.controls;

import java.util.HashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import dev.svvagga.webhub.controls.builtin.FadeControl;
import dev.svvagga.webhub.controls.builtin.ClickControl;
import dev.svvagga.webhub.controls.builtin.JSRequestControl;
import dev.svvagga.webhub.controls.builtin.KeyTypedControl;
import dev.svvagga.webhub.controls.builtin.LaserControl;
import dev.svvagga.webhub.controls.builtin.ManageRightsAndUpdgradesControl;
import dev.svvagga.webhub.controls.builtin.ModifyFriendListControl;
import dev.svvagga.webhub.controls.builtin.MouseControl;
import dev.svvagga.webhub.controls.builtin.OwnerControl;
import dev.svvagga.webhub.controls.builtin.ScreenModifyControl;
import dev.svvagga.webhub.controls.builtin.ScrollControl;
import dev.svvagga.webhub.controls.builtin.SetURLControl;
import dev.svvagga.webhub.controls.builtin.TurnOffControl;
import dev.svvagga.webhub.utilities.Log;

public class ScreenControlRegistry {
   private static final HashMap<Identifier, ScreenControlType<?>> CONTROL_TYPES = new HashMap<>();

   public static void register(Identifier name, ScreenControlType<?> type) {
      if (CONTROL_TYPES.containsKey(name)) {
         Log.warning("ScreenControlRegistry#CONTROL_TYPES already contains an entry with name " + name, new Object[0]);
         throw new IllegalArgumentException("Cannot have two entries with the same name.");
      } else {
         CONTROL_TYPES.put(name, type);
      }
   }

   public static ScreenControl parse(FriendlyByteBuf buf) {
      ScreenControlType<?> type = CONTROL_TYPES.get(Identifier.parse(buf.readUtf()));
      return type == null ? null : type.deserializer.apply(buf);
   }

   public static void init() {
   }

   static {
      register(SetURLControl.id, new ScreenControlType<>(SetURLControl.class, SetURLControl::new));
      register(KeyTypedControl.id, new ScreenControlType<>(KeyTypedControl.class, KeyTypedControl::new));
      register(FadeControl.id, new ScreenControlType<>(FadeControl.class, FadeControl::new));
      register(JSRequestControl.id, new ScreenControlType<>(JSRequestControl.class, JSRequestControl::new));
      register(LaserControl.id, new ScreenControlType<>(LaserControl.class, LaserControl::new));
      register(ScreenModifyControl.id, new ScreenControlType<>(ScreenModifyControl.class, ScreenModifyControl::new));
      register(ModifyFriendListControl.id, new ScreenControlType<>(ModifyFriendListControl.class, ModifyFriendListControl::new));
      register(ManageRightsAndUpdgradesControl.id, new ScreenControlType<>(ManageRightsAndUpdgradesControl.class, ManageRightsAndUpdgradesControl::new));
      register(ClickControl.id, new ScreenControlType<>(ClickControl.class, ClickControl::new));
      register(ScrollControl.id, new ScreenControlType<>(ScrollControl.class, ScrollControl::new));
      register(MouseControl.id, new ScreenControlType<>(MouseControl.class, MouseControl::new));
      register(OwnerControl.id, new ScreenControlType<>(OwnerControl.class, OwnerControl::new));
      register(TurnOffControl.id, new ScreenControlType<>(TurnOffControl.class, buf -> TurnOffControl.INSTANCE));
   }
}
