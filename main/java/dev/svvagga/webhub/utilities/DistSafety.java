package dev.svvagga.webhub.utilities;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import dev.svvagga.webhub.SharedProxy;

public class DistSafety {
   public static SharedProxy createProxy() {
      if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
         return new SharedProxy();
      } else {
         try {
            return (SharedProxy)Class.forName("dev.svvagga.webhub.client.ClientProxy").getDeclaredConstructor().newInstance();
         } catch (Throwable var1) {
            Log.warningEx("DistSafety: could not create the client proxy, falling back to the shared one", var1, new Object[0]);
            return new SharedProxy();
         }
      }
   }
}
