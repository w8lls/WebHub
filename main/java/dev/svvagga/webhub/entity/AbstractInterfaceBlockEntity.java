package dev.svvagga.webhub.entity;

import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.core.IComputerArgs;
import dev.svvagga.webhub.core.IUpgrade;
import dev.svvagga.webhub.utilities.data.Rotation;
import dev.svvagga.webhub.utilities.math.Vector2i;
import dev.svvagga.webhub.utilities.serialization.NameUUIDPair;
import dev.svvagga.webhub.utilities.serialization.TypeData;
import dev.svvagga.webhub.utilities.serialization.Util;
import dev.svvagga.webhub.utilities.serialization.TypeData.Action;

public abstract class AbstractInterfaceBlockEntity extends AbstractPeripheralBlockEntity {
   private NameUUIDPair owner;
   private static final Object[] TRUE = new Object[]{true};
   private static final Object[] FALSE = new Object[]{false};

   public AbstractInterfaceBlockEntity(BlockEntityType<?> arg, BlockPos arg2, BlockState arg3) {
      super(arg, arg2, arg3);
   }

   @Override
   protected void loadAdditional(ValueInput in) {
      super.loadAdditional(in);
      this.owner = Util.readOwnerFromNBT(in);
   }

   @Override
   protected void saveAdditional(ValueOutput out) {
      super.saveAdditional(out);
      Util.writeOwnerToNBT(out, this.owner);
   }

   public void setOwner(Player ep) {
      this.owner = new NameUUIDPair(ep.getGameProfile());
      this.setChanged();
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] isLinked(IComputerArgs args) {
      return new Object[]{this.isLinked()};
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] isScreenChunkLoaded(IComputerArgs args) {
      return new Object[]{this.isScreenChunkLoaded()};
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getScreenPos(IComputerArgs args) {
      return this.isLinked() ? new Object[]{this.screenPos.x, this.screenPos.y, this.screenPos.z} : null;
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getScreenSide(IComputerArgs args) {
      return this.isLinked() ? new Object[]{this.screenSide.toString().toLowerCase()} : null;
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getOwner(IComputerArgs args) {
      return this.owner == null ? null : new Object[]{this.owner.name, this.owner.uuid.toString()};
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] can(IComputerArgs args) {
      String what = args.checkString(0).toLowerCase();

      int right = switch (what) {
         case "click", "type" -> 2;
         case "seturl", "js", "javascript", "runjs" -> 1;
         case "setresolution", "setrotation" -> 32;
         default -> throw new IllegalArgumentException("invalid right name");
      };
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      if (this.owner != null && tes != null) {
         return (tes.getScreen(this.screenSide).rightsFor(this.owner.uuid) & right) == 0 ? FALSE : TRUE;
      } else {
         return null;
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] hasUpgrade(IComputerArgs args) {
      String name = args.checkString(0);
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      if (this.owner != null && tes != null) {
         return tes.getScreen(this.screenSide).upgrades.stream().anyMatch(is -> ((IUpgrade)is.getItem()).getJSName(is).equalsIgnoreCase(name)) ? TRUE : FALSE;
      } else {
         return null;
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getSize(IComputerArgs args) {
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      if (this.owner != null && tes != null) {
         Vector2i sz = tes.getScreen(this.screenSide).size;
         return new Object[]{sz.x, sz.y};
      } else {
         return null;
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getResolution(IComputerArgs args) {
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      if (this.owner != null && tes != null) {
         Vector2i res = tes.getScreen(this.screenSide).resolution;
         return new Object[]{res.x, res.y};
      } else {
         return null;
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getRotation(IComputerArgs args) {
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      return this.owner != null && tes != null ? new Object[]{tes.getScreen(this.screenSide).rotation.getAngleAsInt()} : null;
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] getURL(IComputerArgs args) {
      ScreenBlockEntity tes = this.getConnectedScreenEx();
      return this.owner != null && tes != null ? new Object[]{tes.getScreen(this.screenSide).url} : null;
   }

   private static Object[] err(String str) {
      return new Object[]{false, str};
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] click(IComputerArgs args) {
      int x = args.checkInteger(0);
      int y = args.checkInteger(1);
      String action = "click";
      if (args.count() > 2) {
         action = args.checkString(2).toLowerCase();
      }

      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         ScreenData scrscr = scr.getScreen(this.screenSide);
         if ((scrscr.rightsFor(this.owner.uuid) & 2) == 0) {
            return err("restrictions");
         } else {
            switch (scrscr.rotation) {
               case ROT_90:
                  y = scrscr.resolution.y - y;
                  break;
               case ROT_180:
                  x = scrscr.resolution.x - x;
                  y = scrscr.resolution.y - y;
                  break;
               case ROT_270:
                  x = scrscr.resolution.x - x;
            }

            return TRUE;
         }
      } else {
         return err("notlinked");
      }
   }

   private Object[] realType(String what) {
      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         if ((scr.getScreen(this.screenSide).rightsFor(this.owner.uuid) & 2) == 0) {
            return err("restrictions");
         } else {
            scr.type(this.screenSide, what, null);
            return TRUE;
         }
      } else {
         return err("notlinked");
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] type(IComputerArgs args) {
      String text = args.checkString(0);
      if (text.length() > 64) {
         return err("toolong");
      } else {
         return text.indexOf(1) >= 0 ? err("badchar") : this.realType("t" + text);
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] typeAdvanced(IComputerArgs args) {
      ArrayList<TypeData> data = new ArrayList<>();
      Map map = args.checkTable(0);
      int maxEvents = 0;

      for (Object o : map.values()) {
         if (!(o instanceof Map)) {
            return err("badinput");
         }

         if (++maxEvents >= 16) {
            return err("toomany");
         }

         Map event = (Map)o;
         Object action = event.get("action");
         Object chr = event.get("char");
         int code = 0;
         if (!(action instanceof String)) {
            return err("badaction");
         }

         if (!(chr instanceof String)) {
            return err("badchar");
         }

         String strAction = (String)action;
         String strChr = (String)chr;
         Action dataAction;
         if (strAction.equalsIgnoreCase("press")) {
            dataAction = Action.PRESS;
         } else if (strAction.equalsIgnoreCase("release")) {
            dataAction = Action.RELEASE;
         } else {
            if (!strAction.equalsIgnoreCase("type")) {
               return err("unknownaction");
            }

            dataAction = Action.TYPE;
         }

         if (strChr.isEmpty()) {
            return err("emptychar");
         }

         if (dataAction != Action.TYPE) {
            Object oCode = event.get("code");
            if (!(oCode instanceof Double)) {
               return err("badcode");
            }

            code = ((Double)oCode).intValue();
         }

         data.add(new TypeData(dataAction, code, 0, 0));
      }

      return this.realType(WebHub.GSON.toJson(data));
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] setURL(IComputerArgs args) {
      String url = args.checkString(0);
      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         if ((scr.getScreen(this.screenSide).rightsFor(this.owner.uuid) & 1) == 0) {
            return err("restrictions");
         } else {
            try {
               scr.setScreenURL(this.screenSide, url);
            } catch (IOException var5) {
               throw new RuntimeException(var5);
            }

            return TRUE;
         }
      } else {
         return err("notlinked");
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] setResolution(IComputerArgs args) {
      int rx = args.checkInteger(0);
      int ry = args.checkInteger(1);
      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         if ((scr.getScreen(this.screenSide).rightsFor(this.owner.uuid) & 32) == 0) {
            return err("restrictions");
         } else {
            scr.setResolution(this.screenSide, new Vector2i(rx, ry));
            return TRUE;
         }
      } else {
         return err("notlinked");
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] setRotation(IComputerArgs args) {
      int rot = args.checkInteger(0);
      if (rot < 0) {
         int toAdd = rot / -360 + 1;
         rot += toAdd * 360;
      }

      rot /= 90;
      rot &= 3;
      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         if ((scr.getScreen(this.screenSide).rightsFor(this.owner.uuid) & 32) == 0) {
            return err("restrictions");
         } else {
            scr.setRotation(this.screenSide, Rotation.values()[rot]);
            return TRUE;
         }
      } else {
         return err("notlinked");
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] runJS(IComputerArgs args) {
      String code = args.checkString(0);
      ScreenBlockEntity scr = this.getConnectedScreenEx();
      if (this.owner != null && scr != null) {
         return (scr.getScreen(this.screenSide).rightsFor(this.owner.uuid) & 1) == 0 ? err("restrictions") : TRUE;
      } else {
         return err("notlinked");
      }
   }

   @AbstractInterfaceBlockEntity.ComputerFunc
   public Object[] unlink(IComputerArgs args) {
      if (this.isLinked()) {
         this.screenPos = null;
         this.screenSide = null;
         this.setChanged();
      }

      return null;
   }

   @Target({ElementType.METHOD})
   @Retention(RetentionPolicy.RUNTIME)
   public @interface ComputerFunc {
   }
}
