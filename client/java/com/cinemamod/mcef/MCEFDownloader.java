// CinemaMod Group (C) 2023. MCEF, LGPL-2.1-or-later. See licenses/MCEF.txt.
// Modified for WebHub by svvagga, 2026-12-27. Fabric 26.1.2 browser integration.
package com.cinemamod.mcef;

// Modified for WebHub on 2026-12-29. Install a SHA-256 pinned native CEF host.
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.apache.commons.compress.archivers.tar.*;
import java.util.zip.GZIPInputStream;

public final class MCEFDownloader {
   // SHA-256 of the specific Windows archive packaged with this build.
   private static final Map<String,String> HASH=Map.of(
       "windows_amd64","16e70884f2c690f5dd7daf035d080fbbe986a06b68f8e99cf77e065ef60e6035"
   );
   private static String sha(Path file) throws IOException,GeneralSecurityException {
      var md=MessageDigest.getInstance("SHA-256");
      try(var s=new DigestInputStream(Files.newInputStream(file),md)){s.transferTo(OutputStream.nullOutputStream());}
      return HexFormat.of().formatHex(md.digest());
   }
   private static boolean verified(Path root) throws IOException,GeneralSecurityException {
      try(var lines=new BufferedReader(new InputStreamReader(MCEFDownloader.class.getResourceAsStream("/webhub-cef.sha256"),java.nio.charset.StandardCharsets.US_ASCII))){
         String line;
         while((line=lines.readLine())!=null){
            Path file=root.resolve(line.substring(65)).normalize();
            if(!file.startsWith(root) || !Files.isRegularFile(file) || !sha(file).equals(line.substring(0,64)))return false;
         }
         return true;
      }
   }
   public static void prepare(Path dir,MCEFPlatform platform,MCEFSettings settings) throws Exception {
      String name=platform.getNormalizedName(),expected=HASH.get(name);
      if(expected==null)throw new IOException("No sandboxed host for "+name);
      Path folder=dir.resolve(name), stamp=folder.resolve(".verified");
      if(Files.isRegularFile(stamp) && expected.equals(Files.readString(stamp)) && verified(folder))return;
      Path archive=dir.resolve(name+".tar.gz");
      boolean embedded=!Files.isRegularFile(archive);
      if(embedded){
         archive=Files.createTempFile(dir,"jcef-", ".part");
         try(var in=MCEFDownloader.class.getResourceAsStream("/webhub-natives/"+name+".tar.gz")){
            if(in==null)throw new IOException("Missing native archive "+name);
            Files.copy(in,archive,StandardCopyOption.REPLACE_EXISTING);
         }
      }
      if(!expected.equals(sha(archive)))throw new IOException("CEF host archive SHA-256 mismatch: "+archive);
      Path temp=Files.createTempDirectory(dir,"unpack-").toAbsolutePath().normalize();
      Path top=temp.resolve(name);
      try(var tar=new TarArchiveInputStream(new GZIPInputStream(new BufferedInputStream(Files.newInputStream(archive))))){
         TarArchiveEntry e;
         while((e=tar.getNextEntry())!=null){
            if(e.isFile() && ".hash".equals(e.getName()))continue; // upstream manifest, also embedded separately
            Path to=temp.resolve(e.getName()).normalize();
            if(!to.startsWith(top) || e.isSymbolicLink() || e.isLink())throw new IOException("Invalid CEF host archive entry");
            if(e.isDirectory()){Files.createDirectories(to);continue;}
            if(!e.isFile())throw new IOException("Unexpected CEF host archive entry");
            Files.createDirectories(to.getParent());
            Files.copy(tar,to);
            if(!platform.isWindows() && (e.getMode()&0111)!=0)to.toFile().setExecutable(true,true);
         }
      }
      if(!verified(top))throw new IOException("CEF host installation does not match the supplied manifest");
      Files.writeString(top.resolve(".verified"),expected);
      if(Files.exists(folder))Files.move(folder,dir.resolve(name+"-incomplete-"+UUID.randomUUID()));
      Files.move(top,folder);
      Files.deleteIfExists(temp);
      if(embedded)Files.deleteIfExists(archive);
   }
}
