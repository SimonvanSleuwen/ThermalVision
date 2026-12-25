import android.os.*;
import android.content.Context;
import java.lang.reflect.*;
public class Bridge extends Binder {
 public static void powerLepton(PowerManager pm,String path,int level) throws Exception {
   if(!"/sys/class/lepton_power/lepton_power".equals(path)||(level!=1 && level!=0))throw new SecurityException();
   try(java.io.FileOutputStream f=new java.io.FileOutputStream(path)){ f.write(48+level); }
 }
 static IBinder target;
 static int uid,block; static Context context;
 static String name="bv.lepton.live";

 static void write(int reg,int value,int len)throws Exception{
  byte[] a=new byte[len];a[0]=(byte)value;a[1]=(byte)(value>>8);
  target.getClass().getMethod("i2cWrite",int.class,byte[].class).invoke(target,reg,a);
 }
 static void config(int cmd,int val)throws Exception{
  write(8,val,4);write(6,2,2);write(4,cmd,2);Thread.sleep(55);
 }
 static int read(int reg,int n)throws Exception{
  byte[] a=(byte[])target.getClass().getMethod("i2cRead",int.class,int.class).invoke(target,reg,n);
  if(a==null||a.length<2)return -1;
  return (a[0]&255)+((a[1]&255)<<8);
 }
 static int get(int cmd)throws Exception{
  write(6,2,2);write(4,cmd,2);Thread.sleep(60);
  int st=read(2,1),val=read(8,2);
  System.out.println("cmd="+cmd+" st="+st+" result="+val);
  return (st&0xff01)==0?val:-1;
 }
 static int scale;
 static void setup()throws Exception{
  scale=0;
  Thread.sleep(1500);
  config(0x4859,2);config(0x4855,5);
  config(0x0219,1);config(0x021d,1);if(get(0x4e10)==1 && get(0x4ec0)==1 && get(0x4ec4)==1)scale=100;
 }

 protected synchronized boolean onTransact(int n,Parcel d,Parcel r,int f)throws RemoteException{
  if(n<1||n>3||r==null||getCallingUid()!=uid||context.checkCallingPermission("android.permission.CAMERA")!=0&&n!=3)throw new SecurityException();
  long token=clearCallingIdentity();
  try{
   Class<?> c=target.getClass();
   if(n==1){
    if(!context.getPackageManager().hasSigningCertificate(uid,android.util.Base64.decode("6cjwZd8vEw76sATH2/Xz7sFmKScIdz4rrMYo/PUaAlg=",0),1))throw new SecurityException();
    int result=(Integer)c.getMethod("open",IBinder.class,String.class).invoke(target,d.readStrongBinder(),"MyFLIR");
    setup();r.writeNoException(); r.writeInt(scale);
   }else if(n==2){
    int status=(Integer)c.getMethod("getFrameStatus").invoke(target);
    byte[] b=status!=1?null:(byte[])c.getMethod("readFrame").invoke(target);
    r.writeNoException();r.writeByteArray(b);
   }else{c.getMethod("release").invoke(target);r.writeNoException();}
   return true;
  }catch(Exception e){e.printStackTrace();throw new IllegalStateException("Lepton");}
  finally{restoreCallingIdentity(token);}
 }
 public static void main(String[] args)throws Exception{
  Looper.prepareMainLooper();
  Class<?> t=Class.forName("android.app.ActivityThread");
  Object thread=t.getMethod("systemMain").invoke(null);
  Context ctx=(Context)t.getMethod("getSystemContext").invoke(thread);
  context=ctx; Class<?> svc=Class.forName("com.android.server.lepton.LeptonService");
  target=(IBinder)svc.getConstructor(Context.class).newInstance(ctx);
  System.out.println("Loaded "+target.getInterfaceDescriptor());
  Field field=svc.getSuperclass().getDeclaredField("TRANSACTION_writeCalibrationData");
  field.setAccessible(true);block=field.getInt(null);
  System.out.println("Calibration write excluded "+block);
  Class<?> sm=Class.forName("android.os.ServiceManager");
  IBinder hw=(IBinder)sm.getMethod("checkService",String.class).invoke(null,"ThermalCameraService");
  System.out.println("Native binder available="+(hw!=null));
  if(args.length==0 || hw==null)return;
  uid=Integer.parseInt(args[0]);
  if(uid<10000 || ctx.getPackageManager().getPackageUid("nl.simon.warmte",0)!=uid)throw new SecurityException();
  sm.getMethod("addService",String.class,IBinder.class).invoke(null,name,new Bridge());
  Looper.loop();
 }
}


