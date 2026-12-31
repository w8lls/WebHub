package dev.svvagga.webhub.miniserv.client;

import java.util.function.Consumer;
import dev.svvagga.webhub.WebHub;

public abstract class ClientTask<T extends ClientTask> {
   private Consumer<T> finishCallback;
   private volatile boolean canceled;
   protected boolean runCallbackOnMcThread;
   protected final Client client = Client.getInstance();

   public abstract void start();

   public abstract void abort();

   public void onFinished() {
      if (this.finishCallback != null && !this.isCanceled()) {
         if (this.runCallbackOnMcThread) {
            WebHub.PROXY.enqueue(() -> this.finishCallback.accept((T)this));
         } else {
            this.finishCallback.accept((T)this);
         }
      }
   }

   public void setFinishCallback(Consumer<T> finishCallback) {
      this.finishCallback = finishCallback;
   }

   public void setRunCallbackOnMinecraftThread(boolean runCallbackOnMcThread) {
      this.runCallbackOnMcThread = runCallbackOnMcThread;
   }

   public final void cancel() {
      synchronized (this) {
         this.canceled = true;
      }

      Client.getInstance().wakeup();
   }

   public final boolean isCanceled() {
      synchronized (this) {
         return this.canceled;
      }
   }
}
