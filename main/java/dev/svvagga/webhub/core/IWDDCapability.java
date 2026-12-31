package dev.svvagga.webhub.core;

public interface IWDDCapability {
   boolean isFirstRun();

   void clearFirstRun();

   void cloneTo(IWDDCapability var1);
}
