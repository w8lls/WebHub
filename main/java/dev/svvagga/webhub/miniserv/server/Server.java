package dev.svvagga.webhub.miniserv.server;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.HashMap;
import dev.svvagga.webhub.WebHub;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.serialization.Util;

public class Server implements Runnable {
   private static Server instance;
   private ServerSocketChannel server;
   private Selector selector;
   private int port = 25566;
   private final ArrayList<ServerClient> clientList = new ArrayList<>();
   private final HashMap<SocketChannel, ServerClient> clientMap = new HashMap<>();
   private final ByteBuffer readBuffer = ByteBuffer.allocateDirect(8192);
   private final ClientManager clientMgr = new ClientManager();
   private File directory;
   private volatile boolean running;
   private volatile Thread thread;

   public static Server getInstance() {
      if (instance == null) {
         instance = new Server();
      }

      return instance;
   }

   public int getPort() {
      return this.port;
   }

   public void setPort(int p) {
      this.port = p;
   }

   public void start() {
      this.thread = new Thread(this);
      this.thread.setName("MiniServServer");
      this.thread.setDaemon(true);

      try {
         this.server = ServerSocketChannel.open();
         this.server.bind(new InetSocketAddress(this.port));
         this.server.configureBlocking(false);
      } catch (Throwable var5) {
         var5.printStackTrace();
         Util.silentClose(this.server);
         this.server = null;
         return;
      }

      try {
         this.selector = Selector.open();
         this.server.register(this.selector, 16);
      } catch (Throwable var4) {
         var4.printStackTrace();
         Util.silentClose(this.selector);
         Util.silentClose(this.server);
         this.selector = null;
         this.server = null;
         return;
      }

      synchronized (this) {
         this.running = true;
      }

      this.thread.start();
   }

   public void stopServer() throws IOException {
      if (this.getRunning()) {
         Thread thread = this.thread;
         synchronized (this) {
            this.running = false;
            this.selector.wakeup();
            this.server.close();
         }

         while (thread.isAlive()) {
            try {
               thread.join();
            } catch (InterruptedException var4) {
            }
         }

         Log.info("Miniserv server stopped", new Object[0]);
      }
   }

   private boolean getRunning() {
      synchronized (this) {
         return this.running;
      }
   }

   @Override
   public void run() {
      while (this.getRunning()) {
         try {
            this.loopUnsafe();
         } catch (Throwable var4) {
            Log.errorEx("Miniserv Server crashed", var4, new Object[0]);
            break;
         }
      }

      synchronized (this) {
         this.running = false;
      }

      for (ServerClient cli : this.clientList) {
         Util.silentClose(cli.getChannel());
      }

      this.clientList.clear();
      this.clientMap.clear();
      Util.silentClose(this.selector);
      Util.silentClose(this.server);
      this.selector = null;
      this.server = null;
      this.thread = null;
   }

   private void loopUnsafe() throws Throwable {
      this.selector.select(1000L);

      for (SelectionKey key : this.selector.selectedKeys()) {
         if (key != null) {
            try {
               if (key.isAcceptable()) {
                  SocketChannel chan;
                  try {
                     chan = this.server.accept();
                  } catch (Throwable var5) {
                     Log.warningEx("Could not accept client", var5, new Object[0]);
                     chan = null;
                  }

                  if (chan != null) {
                     chan.configureBlocking(false);
                     ServerClient toAdd = new ServerClient(chan, this.selector);
                     this.clientMap.put(chan, toAdd);
                     this.clientList.add(toAdd);
                  }
               }

               if (key.isReadable()) {
                  ServerClient cli = this.clientMap.get(key.channel());
                  if (cli == null) {
                     Log.warning("Received read info from unknown client", new Object[0]);
                  } else {
                     try {
                        this.readBuffer.clear();
                        int read = cli.getChannel().read(this.readBuffer);
                        if (read < 0) {
                           cli.setShouldRemove();
                        } else if (read > 0) {
                           this.readBuffer.position(0);
                           this.readBuffer.limit(read);
                           cli.readyRead(this.readBuffer);
                        }
                     } catch (Throwable var7) {
                        Log.warningEx("Could not read data from client", var7, new Object[0]);
                        cli.setShouldRemove();
                     }
                  }
               }

               if (key.isWritable()) {
                  ServerClient cli = this.clientMap.get(key.channel());
                  if (cli == null) {
                     Log.warning("Received write info from unknown client", new Object[0]);
                  } else {
                     try {
                        cli.readyWrite();
                     } catch (Throwable var6) {
                        Log.warningEx("Could not write data to client", var6, new Object[0]);
                        cli.setShouldRemove();
                     }
                  }
               }
            } catch (Throwable var8) {
            }
         }
      }

      long ctime = System.currentTimeMillis();

      for (int i = this.clientList.size() - 1; i >= 0; i--) {
         ServerClient cli = this.clientList.get(i);
         if (cli.shouldRemove()) {
            this.removeClient(cli);
         } else if (cli.hasTimedOut(ctime)) {
            Log.info("Client %s has timed out!", new Object[]{cli.getUUIDString()});
            this.removeClient(cli);
         }
      }
   }

   private void removeClient(ServerClient cli) {
      this.clientMap.remove(cli.getChannel());
      this.clientList.remove(cli);
      Util.silentClose(cli.getChannel());
   }

   public ClientManager getClientManager() {
      return this.clientMgr;
   }

   public void setDirectory(File dir) {
      if (!dir.exists() && !dir.mkdir()) {
         Log.warning("Could not create miniserv storage directory %s", new Object[]{dir.getAbsolutePath()});
      }

      this.directory = dir;
   }

   public File getDirectory() {
      return this.directory;
   }

   public long getMaxQuota() {
      return WebHub.INSTANCE.miniservQuota;
   }
}
