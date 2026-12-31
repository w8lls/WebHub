package dev.svvagga.webhub.miniserv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

public class SyncPlugin {
   private static final Map<ServerPlayer, List<ServerPlayer>> syncedPlayers = new HashMap<>();
   private static final Map<ServerPlayer, String> URL = new HashMap<>();

   public static void syncPlayers(List<ServerPlayer> players) {
      syncedPlayers.keySet().retainAll(players);
      URL.keySet().retainAll(players);

      for (ServerPlayer player : players) {
         List<ServerPlayer> syncedPlayersList = new ArrayList<>(players);
         syncedPlayersList.remove(player);
         syncedPlayers.put(player, syncedPlayersList);
      }
   }

   public static String getPlayerString(ServerPlayer player) {
      return URL.get(player);
   }

   public static void setPlayerString(ServerPlayer player, String value) {
      URL.put(player, value);
   }
}
