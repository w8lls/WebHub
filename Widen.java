import org.objectweb.asm.*;
import java.util.zip.*;
import java.nio.file.*;
class Widen {
 public static void main(String[] args)throws Exception{
 try(var z=new ZipFile(args[0])){
 for(String n:("world/phys/AABB world/level/chunk/LevelChunk world/level/chunk/ChunkAccess world/item/CreativeModeTab world/item/CreativeModeTab$Output client/gui/screens/inventory/AbstractContainerScreen client/renderer/RenderPipelines client/renderer/rendertype/RenderType world/entity/player/Player").split(" ")){
 String f="net/minecraft/"+n+".class";
 var cr=new ClassReader(z.getInputStream(z.getEntry(f)));
 var cw=new ClassWriter(0);
 cr.accept(new ClassVisitor(Opcodes.ASM9,cw){
 int pub(int a){return (a&~6)|1;}
 public void visit(int v,int a,String s,String sig,String sup,String[] i){
 if(n.endsWith("/Player")){
 i=java.util.Arrays.copyOf(i,i.length+1); i[i.length-1]="net/fabricmc/fabric/api/attachment/v1/AttachmentTarget";
 }
 super.visit(v,pub(a),s,sig,sup,i);}
 public void visitInnerClass(String i,String o,String s,int a){super.visitInnerClass(i,o,s,pub(a));}
 public FieldVisitor visitField(int a,String s,String d,String sig,Object v){return super.visitField(pub(a),s,d,sig,v);}
 public MethodVisitor visitMethod(int a,String s,String d,String sig,String[] e){return super.visitMethod(s.equals("create")?pub(a):a,s,d,sig,e);}
 },0);
 var p=Path.of("widened",f);Files.createDirectories(p.getParent());Files.write(p,cw.toByteArray());
 }}}
}
