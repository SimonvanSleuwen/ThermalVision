package nl.simon.warmte;
import android.app.*;
import android.os.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
import java.util.concurrent.*;
public class Warmte extends Activity {
 android.hardware.Camera cam;
 SurfaceTexture sink;
 int rgbFrames,thermalFrames; long lastRGB;
 String camError="";
 void closeCam(){
  if(cam!=null){try{cam.setPreviewCallbackWithBuffer(null);cam.stopPreview();}catch(Exception ignored){}cam.release();cam=null;}
  if(sink!=null){sink.release();sink=null;}lastRGB=0;
 }
 void openCam(){
  if(cam!=null)return;
  try{
   camError="";rgbFrames=0;
   cam=android.hardware.Camera.open(0);
   android.hardware.Camera.Parameters par=cam.getParameters();
   par.setPreviewSize(640,480);par.setPreviewFormat(17);
   if(par.getSupportedFocusModes().contains("continuous-video"))par.setFocusMode("continuous-video");
   cam.setParameters(par);
   sink=new SurfaceTexture(false);cam.setPreviewTexture(sink);
   for(int i=0;i<3;i++)cam.addCallbackBuffer(new byte[640*480*3/2]);
   cam.setPreviewCallbackWithBuffer((data,source)->{
    if(source!=cam||data==null)return;
    long now=SystemClock.elapsedRealtime();
    if(!v.pause&&now-lastRGB>=50){
     lastRGB=now;
     rgbFrames++;
     visible(data);
    }
    source.addCallbackBuffer(data);
   });
   cam.startPreview();
  }catch(Exception e){android.util.Log.e("Warmte2","Camera",e);camError="Camera niet beschikbaar";closeCam();}
 }
 static class Stack {
  int[][] past=new int[4][];
  float[] sx=new float[4],sy=new float[4];
  int used,seen,fused,duplicates;long total,peak,stamp,begin;
  float[] sums=new float[19200],weights=new float[19200];
  static float at(int[] a,float x,float y){
   int i=(int)x,j=(int)y,k=j*80+i;float u=x-i,v=y-j;
   return (1-v)*(a[k]+u*(a[k+1]-a[k]))+v*(a[k+80]+u*(a[k+81]-a[k+80]));
  }
  static float cubic(float a,float b,float c,float d,float t){
   return b+.5f*t*(c-a+t*(2*a-5*b+4*c-d+t*(3*(b-c)+d-a)));
  }
  static float row(int[] a,int i,float f){return cubic(a[i-1],a[i],a[i+1],a[i+2],f);}
  static float sample(int[] a,float x,float y){
   int ix=(int)x,iy=(int)y,i=iy*80+ix;float t=x-ix;
   if(x<1||y<1||x>=78||y>=58)return at(a,Math.max(0,Math.min(78.999f,x)),Math.max(0,Math.min(58.999f,y)));
   return cubic(row(a,i-80,t),row(a,i,t),row(a,i+80,t),row(a,i+160,t),y-iy);
  }
  boolean align(int[] a,int[] b,int slot,float span){
   float best=Float.MAX_VALUE,x=0,y=0,cap=Math.max(15,span*.16f);
   for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){
    float cost=0;
    for(int v=5;v<55;v+=3)for(int u=5;u<75;u+=3){
     int k=v*80+u;cost+=Math.min(cap,Math.abs(a[k]-b[k+80*j+i]));
    }
    if(cost<best){best=cost;x=i;y=j;}
   }
   if(best/408>cap*.55f)return false;
   for(int it=0;it<4;it++){
    float xx=0,xy=0,yy=0,rx=0,ry=0,err=0;
    for(int v=6;v<54;v+=2)for(int u=6;u<74;u+=2){
     float l=u-x*.5f,m=v-y*.5f,r=l+x,n=m+y;
     float delta=at(a,l,m)-at(b,r,n);
     float gx=(at(a,l+1,m)-at(a,l-1,m)+at(b,r+1,n)-at(b,r-1,n))*.25f;
     float gy=(at(a,l,m+1)-at(a,l,m-1)+at(b,r,n+1)-at(b,r,n-1))*.25f;
     float w=1/(1+delta*delta*16/(cap*cap));
     xx+=gx*gx*w;xy+=gx*gy*w;yy+=gy*gy*w;rx+=gx*delta*w;ry+=gy*delta*w;err+=Math.abs(delta);
    }
    float det=xx*yy-xy*xy;
    if(det<1||det<.009f*(xx+yy)*(xx+yy)||err/816>cap*.68f)return false;
    float du=(yy*rx-xy*ry)/det,dv=(xx*ry-xy*rx)/det;
    x+=Math.max(-.55f,Math.min(.55f,du));y+=Math.max(-.55f,Math.min(.55f,dv));
    if(Math.abs(x)>3.6||Math.abs(y)>3.6)return false;
    if(du*du+dv*dv<.0004f)break;
   }
   float fx=x-Math.round(x),fy=y-Math.round(y);
   if(fx*fx+fy*fy<.026f)return false;
   sx[slot]=x;sy[slot]=y;return true;
  }
  float[] add(int[] a,float span){
   used=0;long now=SystemClock.elapsedRealtime();
   if(now-stamp>450)Arrays.fill(past,null);stamp=now;
   for(int k=0;k<4;k++)if(past[k]!=null&&align(a,past[k],k,span))used++;else sx[k]=Float.NaN;
   float[] out=null;
   if(used>0){
    Arrays.fill(sums,0);Arrays.fill(weights,0);out=new float[19200];
    for(int k=0;k<4;k++)if(!Float.isNaN(sx[k])){
     for(int j=0;j<60;j++)for(int i=0;i<80;i++){
      float x=i-sx[k],y=j-sy[k];
      if(x<1||x>=78||y<1||y>=58)continue;
      float residue=past[k][j*80+i]-sample(a,x,y);
      int ci=(int)(y+.5f)*80+(int)(x+.5f);
      float edge=Math.abs(a[ci+1]-a[ci-1])+Math.abs(a[ci+80]-a[ci-80]);
      float texture=Math.min(1,edge/Math.max(14,.05f*span));
      float limit=Math.max(12,span*.14f);
      if(Math.abs(residue)>limit)continue;
      float px=2*x+.5f,py=2*y+.5f;
      for(int v=(int)py;v<=(int)py+1;v++)for(int u=(int)px;u<=(int)px+1;u++){
       float w=(1-Math.abs(px-u))*(1-Math.abs(py-v));int p=v*160+u;
       weights[p]+=w;sums[p]+=w*residue*(.35f+.65f*texture);
      }
     }
    }
    for(int j=0;j<120;j++)for(int i=0;i<160;i++){
     int p=j*160+i;
     float x=i*.5f-.25f,y=j*.5f-.25f;
     float base=sample(a,x,y);
     if(i>2&&i<157&&j>2&&j<117){
      int ci=(j/2)*80+i/2;
      float avg=(a[ci-80]+a[ci+80]+a[ci-1]+a[ci+1])*.25f;
      float delta=avg-base;
      float cutoff=Math.max(9,span*.032f);
      if(Math.abs(delta)<cutoff)base+=.45f*delta*(1-Math.abs(delta)/cutoff);
     }
     out[p]=base+sums[p]/Math.max(1,weights[p]);
    }
   }
   System.arraycopy(past,0,past,1,3);past[0]=a;
   return out;
  }
 }
 static final class Fit {
  static final int W=160,H=120,N=W*H;
  float[] px=new float[4800],py=new float[4800],wt=new float[4800];
  int[] bin=new int[4800];
  float[][] maps=new float[8][N];
  int n,zoom,x,y;float weight,score,contrast,gap;
  static float[] blur(float[] a,int w,int h){
   float[] b=a.clone();
   for(int i=w+1;i<a.length-w-1;i++)
    b[i]=(4*a[i]+2*(a[i-1]+a[i+1]+a[i-w]+a[i+w])+a[i-w-1]+a[i-w+1]+a[i+w-1]+a[i+w+1])/16;
   return b;
  }
  boolean prepare(int[] raw,int[] video,int angle){
   float[] t=new float[4800],v=new float[N];
   for(int i=0;i<4800;i++)t[i]=raw[i];
   t=blur(t,80,60);
   float[] g=new float[4800];
   for(int i=81;i<4719;i++)g[i]=(float)Math.hypot(t[i+1]-t[i-1],t[i+80]-t[i-80]);
   float[] sorted=g.clone();Arrays.sort(sorted);
   float threshold=Math.max(4,Math.max(sorted[4400]*.55f,sorted[2400]*2.7f));
   int ca=(int)Math.round(Math.cos(angle*Math.PI/2)),sa=(int)Math.round(Math.sin(angle*Math.PI/2));
   float sx=0,sy=0,xx=0,yy=0,cc=0,ss=0;
   for(int j=2;j<58;j++)for(int i=2;i<78;i++){
    int p=j*80+i;float a=t[p+1]-t[p-1],b=t[p+80]-t[p-80];
    int step=Math.abs(a)>Math.abs(b)?1:80;
    if(g[p]<threshold||g[p]<g[p-step]||g[p]<=g[p+step])continue;
    float sub=.5f*(g[p-step]-g[p+step])/(g[p-step]+g[p+step]-2*g[p]);
    float tx=i-39.5f+(step==1?sub:0),ty=j-29.5f+(step==80?sub:0);
    float u=2*(ca*tx-sa*ty),r=2*(sa*tx+ca*ty);
    px[n]=u;py[n]=r;
    double phi=Math.atan2(sa*a+ca*b,ca*a-sa*b);
    bin[n]=(int)Math.round(phi*8/Math.PI)&7;
    float w=wt[n]=Math.min(3,g[p]/threshold);
    weight+=w;sx+=w*u;sy+=w*r;xx+=w*u*u;yy+=w*r*r;cc+=w*Math.cos(2*phi);ss+=w*Math.sin(2*phi);n++;
   }
   if(n<26||Math.hypot(cc,ss)>.91*weight||xx/weight-sx*sx/(weight*weight)<85||yy/weight-sy*sy/(weight*weight)<85)return false;
   for(int j=0;j<480;j++)for(int i=0;i<640;i++)v[j/4*W+i/4]+=((video[j*640+i]>>16)&255)/16f;
   v=blur(v,W,H);
   for(int d=0;d<8;d++){
    float c=(float)Math.cos(d*Math.PI/8),s=(float)Math.sin(d*Math.PI/8);
    for(int j=2;j<H-2;j++)for(int i=2;i<W-2;i++){
     int p=j*W+i;float a=v[p+1]-v[p-1],b=v[p+W]-v[p-W],mag=a*a+b*b;
     if(mag<25)continue;
     float dot=a*c+b*s,q=dot*dot/mag;
     maps[d][p]=q*q*Math.min(1,((float)Math.sqrt(mag)-5)/32);
    }
    maps[d]=blur(maps[d],W,H);
   }
   return true;
  }
  float eval(int z,int dx,int dy,boolean fine){
   float sum=0,visible=0;
   for(int i=0;i<n;i++){
    float u=79.5f+px[i]*100/z-dx*.25f,v=59.5f+py[i]*100/z-dy*.25f;
    if(u<1||v<1||u>=158||v>=118)continue;
    int a=(int)u,b=(int)v,k=b*W+a;float[] m=maps[bin[i]];
    float val;
    if(fine){
     float f=u-a,h=v-b;
     val=(1-h)*(m[k]*(1-f)+m[k+1]*f)+h*(m[k+W]*(1-f)+m[k+W+1]*f);
    }else val=m[(int)(v+.5f)*W+(int)(u+.5f)];
    sum+=wt[i]*val;visible+=wt[i];
   }
   return visible<weight*.65f?0:sum/weight;
  }
  boolean solve(int[] raw,int[] video,int angle,float dx,float dy){
   return solve(raw,video,angle,dx,dy,0);
  }
  boolean solve(int[] raw,int[] video,int angle,float dx,float dy,int near){
   int low=near==0?60:Math.max(60,near-20),high=near==0?240:Math.min(240,near+20);
   int radius=near==0?80:40;
   if(!prepare(raw,video,angle))return false;
   float[] peak=new float[241];int[] left=new int[241],up=new int[241];
   double sum=0,sum2=0;int samples=0;
   for(int z=low;z<=high;z+=5){
    for(int j=-radius;j<=radius;j+=8)for(int i=-radius;i<=radius;i+=8){
     int a=Math.round(dx)+i,b=Math.round(dy)+j;
     if(Math.abs(a)>240||Math.abs(b)>180)continue;
     float val=eval(z,a,b,false);
     if(val>0){samples++;sum+=val;sum2+=val*val;}
     if(val>peak[z]){peak[z]=val;left[z]=a;up[z]=b;}
    }
   }
   if(samples<80)return false;
   float runner=0;
   for(int k=low;k<=high;k+=5){
    if(peak[k]<.055)continue;
    float best=0;int bx=0,by=0,bz=0;
    for(int z=Math.max(60,k-3);z<=Math.min(240,k+3);z++)
     for(int j=up[k]-6;j<=up[k]+6;j+=2)for(int i=left[k]-6;i<=left[k]+6;i+=2){
      if(Math.abs(i)>240||Math.abs(j)>180)continue;
      float val=eval(z,i,j,true);
      if(val>best){best=val;bz=z;bx=i;by=j;}
     }
    peak[k]=best;left[k]=bx;up[k]=by;
    if(best>score){score=best;zoom=bz;x=bx;y=by;}
   }
   for(int k=low;k<=high;k+=5)
    if(Math.abs(k-zoom)>Math.max(14,zoom*.11)||Math.abs(left[k]-x)>28||Math.abs(up[k]-y)>28)runner=Math.max(runner,peak[k]);
   double mean=sum/samples;
   contrast=(float)((score-mean)/Math.sqrt(Math.max(.0001,sum2/samples-mean*mean)));
   gap=(score-runner)/Math.max(.001f,score);
   return score>.11f&&gap>.08f&&contrast>3.1f&&Math.abs(x-dx)<radius&&Math.abs(y-dy)<radius&&(near==0||Math.abs(zoom-near)<19);
  }
 }
 Viewer v;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile int session;
 final Binder token=new Binder();
 final android.media.MediaActionSound shutter=new android.media.MediaActionSound();
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  if(e.getKeyCode()==KeyEvent.KEYCODE_CAMERA && v!=null){
   if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 && hasWindowFocus() && !v.adjust)
    v.takePhoto();
   return true;
  }
  return super.dispatchKeyEvent(e);
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  shutter.load(android.media.MediaActionSound.SHUTTER_CLICK);
  getWindow().setStatusBarColor(0xff0c1018);
  getWindow().setNavigationBarColor(0xff0c1018);
  getWindow().addFlags(128);
  setContentView(v=new Viewer());
 }
 public void onResume(){super.onResume();start();}
 public void onPause(){session++;closeCam();super.onPause();}
 public void onDestroy(){shutter.release();v.tracker.shutdown();worker.shutdown();super.onDestroy();}
 public void onRequestPermissionsResult(int a,String[] b,int[] c){if(c.length>0&&c[0]==0)start();}
 void start(){
  if(checkSelfPermission("android.permission.CAMERA")!=0){
   v.state="Camera toestaan";v.invalidate();return;
  }
  int id=++session;v.state="Opstarten";v.raw=null;v.lock=false;v.pause=false;v.invalidate();
  v.resetFit();v.updateCam();worker.execute(()->stream(id));
 }
 byte[] command(IBinder b,int n)throws Exception{
  Parcel d=Parcel.obtain(),r=Parcel.obtain();
  try{
   if(n==1)d.writeStrongBinder(token);
   if(!b.transact(n,d,r,0))throw new Exception("IPC");
   r.readException();
   if(n==1)return new byte[]{(byte)r.readInt()};
   return n==2?r.createByteArray():null;
  }finally{d.recycle();r.recycle();}
 }
 void stream(int id){
  Stack stack=new Stack();int[] previous=null;IBinder b=null;
  try{
   for(int i=0;i<12&&id==session&&b==null;i++){
    b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"bv.lepton.live");
    if(b==null)Thread.sleep(500);
   }
   if(id!=session)return;
   if(b==null)throw new Exception("Bridge offline");
   boolean degrees=command(b,1)[0]==100;Thread.sleep(100);
   int bad=0;
   while(id==session){
    byte[] data=command(b,2);
    if(data!=null&&data.length==10332){
     int[] a=new int[4800];
     for(int i=0;i<a.length;i++){
      int p=i/80*164+4+i%80*2;
      a[i]=(data[p]&255)*256+(data[p+1]&255);
     }
     if(Arrays.equals(previous,a)&&SystemClock.elapsedRealtime()-stack.stamp<450){stack.duplicates++;Thread.sleep(14);continue;}
     int[] sorted=a.clone();Arrays.sort(sorted);
     int lo=sorted[48],hi=sorted[4751];
     if(hi>lo&&hi<65535){
      previous=a;long tick=System.nanoTime();
      if(stack.seen%30==0)stack.begin=tick;
      boolean enable=v.sr&&!v.pause&&v.mode<=2;
      float[] fine=enable?stack.add(a,hi-lo):null;
      if(!enable){Arrays.fill(stack.past,null);stack.stamp=SystemClock.elapsedRealtime();}
      int num=fine==null?1:stack.used+1;
      long elapsed=System.nanoTime()-tick;
      stack.peak=Math.max(stack.peak,elapsed);stack.total+=elapsed;
      if(fine!=null)stack.fused++;
      if(++stack.seen%30==0){
       android.util.Log.i("WarmteSR","unique="+stack.seen+" duplicates="+stack.duplicates+" fused="+stack.fused+" enabled="+enable+" avgMs="+stack.total/30e6+" peakMs="+stack.peak/1e6+" fps="+29e9/(tick-stack.begin));
       stack.total=stack.peak=0;
      }
      bad=0;runOnUiThread(()->{
       if(id==session&&!v.pause){
        v.detail=fine;v.count=num;thermalFrames++;v.celsius=degrees;v.accept(a,lo,hi);v.state="Live";
       }
      });
     }else bad++;
    }else bad++;
    if(bad>300)throw new Exception("Geen geldige frames");
    Thread.sleep(18);
   }
  }catch(Exception e){
   android.util.Log.e("Warmte","stream",e);
   runOnUiThread(()->{if(session==id){v.state="Geen signaal";v.raw=null;v.invalidate();}});
  }finally{if(b!=null)try{command(b,3);}catch(Exception e){android.util.Log.e("Warmte","release",e);}}
 }
 void visible(byte[] data){
  v.cameraFrame(data);
 }
 class Viewer extends View{
  android.content.SharedPreferences prefs=getPreferences(0);
  volatile boolean sr=prefs.getBoolean("sr",true);float[] detail;int count;
  volatile int mode=prefs.getInt("mode",1),profile=prefs.getInt("profile",1),drag=-1;
  boolean adjust;
  float mix=prefs.getFloat("mix",.44f),dx,dy,z;
  int angle;
  String[] modes={"Warmte","Contour","Fusion","Visueel","Randen","Origineel"};
  String[] profiles={"Dichtbij","Normaal","Veraf"};
  Viewer(){
   super(Warmte.this);pal=prefs.getInt("p",0);turn=prefs.getInt("turn",1);loadProfile();
   shader.setInputBuffer("heat",buf(ir,false));
   shader.setInputBuffer("rgb",buf(vis,true));
   shader.setInputBuffer("lut",buf(colors,true));
  }
  BitmapShader buf(Bitmap b,boolean smooth){
   BitmapShader bs=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
   bs.setFilterMode(smooth?BitmapShader.FILTER_MODE_LINEAR:BitmapShader.FILTER_MODE_NEAREST);
   return bs;
  }
  String message="";
  float oldX,oldY,oldZoom;
  boolean follow=prefs.getBoolean("follow",true),working;
  int ticket,failures,confirm,updates;
  int[] lastCheck;int[] light=new int[300];
  long checked;
  float liveX,liveY,liveZ,aimX,aimY,aimZ;
  long nextFit,lastGood;
  String tracking="Zoeken";
  final ExecutorService tracker=Executors.newSingleThreadExecutor();
  boolean active(){return follow&&!adjust&&(mode==1||mode==2);}
  void resetFit(){
   lastCheck=null;checked=0;ticket++;failures=confirm=updates=0;lastGood=nextFit=0;
   liveX=aimX=dx;liveY=aimY=dy;liveZ=aimZ=z;tracking="Zoeken";
  }
  void followFrame(){
   if(!active()||pause)return;
   long now=SystemClock.elapsedRealtime();
   if(lastGood!=0&&now-lastGood<1200){
    liveX+=.52f*(aimX-liveX);liveY+=.52f*(aimY-liveY);liveZ+=.52f*(aimZ-liveZ);
   }
   if(working||now<nextFit||lastRGB==0||now-lastRGB>145)return;
   if(lastCheck!=null&&now-checked<1800&&(confirm>=3||failures>=3)){
    int delta=0;
    for(int i=0;i<4800;i+=13)delta+=Math.abs(raw[i]-lastCheck[i]);
    int diff=0;for(int i=0;i<300;i++)diff+=Math.abs((video[(i/20*32+16)*640+i%20*32+16]>>16&255)-light[i]);
    if(diff<1800&&delta<370*Math.max(5,(hi-lo)/65)&&Math.abs(aimZ-liveZ)<.008f){nextFit=now+180;return;}
   }
   checked=now;lastCheck=raw;for(int i=0;i<300;i++)light[i]=video[(i/20*32+16)*640+i%20*32+16]>>16&255;
   working=true;
   int[] a=raw,b=video.clone();int rot=angle,gen=ticket,sid=session;
   boolean wide=failures>0&&failures%3==2;
   float x0=liveX,y0=liveY;int near=wide?0:Math.round(liveZ*100);
   nextFit=now+(wide?730:300);
   tracker.execute(()->{
    android.os.Process.setThreadPriority(8);
    Fit f=new Fit();
    boolean found=f.solve(a,b,rot,x0,y0,near);
    long elapsed=SystemClock.elapsedRealtime()-now;
    runOnUiThread(()->{
     working=false;
     if(gen!=ticket||sid!=session||pause||!active()||raw==null)return;
     boolean ok=found&&elapsed<650&&Math.abs(f.zoom-100*z)<Math.max(28,26*z)&&Math.abs(f.x-dx)<85&&Math.abs(f.y-dy)<85;
     if(ok){
      float nz=f.zoom*.01f;
      if(confirm==0||Math.abs(f.x-candidateX)>9||Math.abs(f.y-candidateY)>9||Math.abs(nz-candidateZ)>.055f){
       confirm=1;candidateX=f.x;candidateY=f.y;candidateZ=nz;tracking="Controleren";
      }else{
       confirm++;updates++;failures=0;tracking="Volgt";lastGood=SystemClock.elapsedRealtime();
       float nx=(candidateX+f.x)*.5f,ny=(candidateY+f.y)*.5f,sz=(candidateZ+nz)*.5f;
       candidateX=f.x;candidateY=f.y;candidateZ=nz;
       if(Math.abs(nx-aimX)>=2)aimX=nx;
       if(Math.abs(ny-aimY)>=2)aimY=ny;
       if(Math.abs(sz-aimZ)>=.012f)aimZ=sz;
      }
     }else{
      confirm=0;failures++;tracking="Vast";
      if(failures>=4)nextFit=SystemClock.elapsedRealtime()+350;
     }
     android.util.Log.i("FitLive","ms="+elapsed+" wide="+wide+" ok="+ok+" hits="+updates+" z="+f.zoom+" xy="+f.x+","+f.y+" score="+Math.round(f.score*100)+" gap="+Math.round(f.gap*100)+" c="+Math.round(f.contrast*10)+" n="+f.n);
     invalidate();
    });
   });
  }
  float candidateX,candidateY,candidateZ;
  boolean undo,busy;
  void autoFit(){
   if(undo){dx=oldX;dy=oldY;z=oldZoom;undo=false;message="Zoom en positie hersteld";return;}
   if(raw==null||lastRGB==0||(!pause&&SystemClock.elapsedRealtime()-lastRGB>600)){message="Wacht op beide camera's";return;}
   int[] thermal=raw,visible=video.clone();
   int rotation=angle,id=session;
   float x0=dx,y0=dy,z0=z;
   busy=true;message="Zoom en positie zoeken...";
   new Thread(()->{
    Fit f=new Fit();
    boolean found=f.solve(thermal,visible,rotation,x0,y0);
    android.util.Log.i("WarmteFit","ok="+found+" edges="+f.n+" z="+f.zoom+" dx="+f.x+" dy="+f.y+" score="+f.score+" contrast="+f.contrast+" gap="+f.gap);
    runOnUiThread(()->{
     busy=false;
     if(session!=id||!adjust)return;
     if(found){
      oldX=x0;oldY=y0;oldZoom=z0;undo=true;
      dx=f.x;dy=f.y;z=f.zoom/100f;
      message="Zoom "+f.zoom+"% en positie aangepast";save();
     }else message=f.n<26?"Te weinig randen. Instellingen behouden.":"Geen zekere match. Instellingen behouden.";
     invalidate();
    });
   },"WarmteFit").start();
  }
  int ax(){return (int)Math.round(Math.cos((turn-angle)*Math.PI/2));}
  int ay(){return (int)Math.round(Math.sin((turn-angle)*Math.PI/2));}
  float horizontal(){return ax()*dx-ay()*dy;}
  float vertical(){return ay()*dx+ax()*dy;}
  void loadProfile(){
   dx=prefs.getFloat("x"+profile,profile==0?66:profile==1?9:25);dy=prefs.getFloat("y"+profile,profile==1?-21:-4);
   z=prefs.getFloat("z"+profile,profile==1?1.35f:1.10f);angle=prefs.getInt("a"+profile,2);
  }
  void save(){
   prefs.edit().putBoolean("follow",follow).putInt("profile",profile).putFloat("x"+profile,dx).putFloat("y"+profile,dy)
   .putFloat("z"+profile,z).putInt("a"+profile,angle).putInt("turn",turn).putInt("p",pal)
   .putBoolean("sr",sr).putInt("mode",mode).putFloat("mix",mix).apply();
  }
  boolean needCam(){return adjust||mode>=1&&mode<=4;}
  void updateCam(){if(needCam())openCam();else closeCam();}
  Bitmap big=Bitmap.createBitmap(160,120,Bitmap.Config.ARGB_8888); int[] detailPix=new int[19200];
  Bitmap ir=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888);
  Bitmap vis=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888);
  Bitmap colors=Bitmap.createBitmap(256,1,Bitmap.Config.ARGB_8888);
  int[] video=new int[640*480];
  float[] smooth=new float[4800];
  RuntimeShader shader=new RuntimeShader("uniform shader heat;uniform float highRes;\nuniform shader rgb;\nuniform shader lut;\nuniform float mode;\nuniform float strength;\nuniform float2 shift;\nuniform float zoom;\nuniform float2 rot;\nfloat cubic(float4 p,float t){\n return p.y+0.5*t*(p.z-p.x+t*(2.*p.x-5.*p.y+4.*p.z-p.w+t*(3.*(p.y-p.z)+p.w-p.x)));\n}\nfloat H(float2 a){return heat.eval(a).r;}\nfloat row(float2 p,float t){\n return cubic(float4(H(p-float2(1,0)),H(p),H(p+float2(1,0)),H(p+float2(2,0))),t);\n}\nfloat Y(float2 p){return rgb.eval(p).r;}\nhalf4 main(float2 p){\n float2 q=floor(p-0.5)+0.5;\n float2 t=p-q;\n float val=H(p);\n if(highRes>0.5){val=H(p*2.0);}else if(mode<2.5){\n  val=cubic(float4(row(q-float2(0,1),t.x),row(q,t.x),row(q+float2(0,1),t.x),row(q+float2(0,2),t.x)),t.y);\n }\n half4 col=lut.eval(float2(clamp(val,0.,1.)*255.+0.5,0.5));\n if(mode<0.5 || mode>4.5)return col;\n float2 a=(p-float2(40,30))*8.;\n float2 b=float2(a.x*rot.x-a.y*rot.y,a.x*rot.y+a.y*rot.x)/zoom+float2(320,240)-shift;\n if(b.x<0. || b.x>=640. || b.y<0. || b.y>=480.)return (mode>2.5)?half4(0.03,0.04,0.06,1):col;\n if(mode==2. || mode==3.){\n  float3 yuv=rgb.eval(b).rgb-float3(0.06275,0.502,0.502);\n  float3 vis=clamp(1.164*yuv.x+float3(1.596*yuv.z,-0.392*yuv.y-0.813*yuv.z,2.017*yuv.y),0.,1.);\n  return half4(mix(col.rgb,vis,mode==3.?1.:strength),1.);\n }\n float2 dx=float2(1.15,0),dy=dx.yx;\n float tl=Y(b-dx-dy),tr=Y(b+dx-dy),bl=Y(b-dx+dy),br=Y(b+dx+dy);\n float gx=tr+br-tl-bl+2.*(Y(b+dx)-Y(b-dx));\n float gy=bl+br-tl-tr+2.*(Y(b+dy)-Y(b-dy));\n float e=smoothstep(.36,1.42,length(float2(gx,gy)));\n if(mode==4.)return half4(half3(e),1.);\n float ink=dot(col.rgb,float3(.299,.587,.114))>.61?0.:1.;\n return half4(mix(col.rgb,float3(ink),e*strength),1.);\n}");
  void cameraFrame(byte[] data){
   for(int j=0,k=0;j<480;j++){
    int uv=307200+(j/2)*640;
    for(int i=0;i<640;i+=2){
     int c=0xff000000|((data[uv+1]&255)<<8)|(data[uv]&255);uv+=2;
     video[k]=c|((data[k]&255)<<16);k++;
     video[k]=c|((data[k]&255)<<16);k++;
    }
   }
   vis.setPixels(video,0,640,0,0,640,480);
   shader.setInputBuffer("rgb",buf(vis,true));postInvalidateOnAnimation();
  }
  void accept(int[] a,int low,int high){
   if(!lock){
    lo=raw==null?low:Math.round(.7f*lo+.3f*low);
    hi=raw==null?high:Math.round(.7f*hi+.3f*high);
   }
   for(int i=0;i<4800;i++){
    float d=a[i]-smooth[i];
    smooth[i]=raw==null||Math.abs(d)>Math.max(14,(hi-lo)*.09f)?a[i]:smooth[i]+d*.45f;
   }
   raw=a;followFrame();postInvalidateOnAnimation();
  }
  int lastPal=-1;
  long flashUntil,savedUntil;
  boolean saving;
  void photoResult(boolean ok){
   saving=false;
   savedUntil=ok?SystemClock.uptimeMillis()+1450:0;
   invalidate();postInvalidateDelayed(1460);
   if(!ok&&!isDestroyed())android.widget.Toast.makeText(Warmte.this,
    "Foto opslaan mislukt",android.widget.Toast.LENGTH_SHORT).show();
  }
  void takePhoto(){
   if(raw==null||saving)return;
   saving=true;flashUntil=SystemClock.uptimeMillis()+180;invalidate();postInvalidateDelayed(190);
   try{shutter.play(android.media.MediaActionSound.SHUTTER_CLICK);}
   catch(RuntimeException e){android.util.Log.w("Warmtebeeld","Shutter sound",e);}
   try{
    // Render the same shader without any UI, independent of screen dimensions.
    int w=turn%2==0?1280:960,h=turn%2==0?960:1280;
    Picture pic=new Picture();
    Canvas out=pic.beginRecording(w,h);
    out.translate(w/2f,h/2f);out.rotate(90*turn);out.scale(16,16);out.translate(-40,-30);
    prepareShader();
    Paint photo=new Paint();photo.setShader(shader);
    out.drawRect(0,0,80,60,photo);pic.endRecording();
    Bitmap image=Bitmap.createBitmap(pic,w,h,Bitmap.Config.ARGB_8888);
    long taken=System.currentTimeMillis();
    new Thread(()->storePhoto(image,taken),"Warmtebeeld-photo").start();
   }catch(RuntimeException ex){android.util.Log.e("Warmtebeeld","Render",ex);photoResult(false);}
  }
  void storePhoto(Bitmap image,long taken){
   android.content.ContentResolver resolver=getContentResolver();
   android.net.Uri uri=null;
   boolean stored=false;
   try{
    String stamp=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date(taken));
    android.content.ContentValues meta=new android.content.ContentValues();
    meta.put("_display_name","Warmtebeeld_"+stamp+".png");
    meta.put("mime_type","image/png");
    meta.put("relative_path",Environment.DIRECTORY_PICTURES+"/Warmtebeeld");
    meta.put("datetaken",taken);meta.put("is_pending",1);
    uri=resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,meta);
    if(uri==null)throw new java.io.IOException("MediaStore insert");
    try(java.io.OutputStream stream=resolver.openOutputStream(uri)){
     if(stream==null||!image.compress(Bitmap.CompressFormat.PNG,100,stream))throw new java.io.IOException("PNG");
    }
    meta.clear();meta.put("is_pending",0);
    if(resolver.update(uri,meta,null,null)!=1)throw new java.io.IOException("Publish");
    stored=true;
   }catch(Exception ex){android.util.Log.e("Warmtebeeld","Save",ex);}
   finally{
    image.recycle();
    if(!stored&&uri!=null)try{resolver.delete(uri,null,null);}catch(Exception ex){android.util.Log.w("Warmtebeeld","Cleanup",ex);}
    final boolean ok=stored;runOnUiThread(()->photoResult(ok));
   }
  }

  void prepareShader(){
   if(lastPal!=pal){
    int[] ramp=ramps[pal],line=new int[256];
    for(int i=0;i<256;i++){
     float q=i*(ramp.length-1)/255f;int j=Math.min(ramp.length-2,(int)q);
     line[i]=blend(ramp[j],ramp[j+1],q-j);
    }
    colors.setPixels(line,0,256,0,0,256,1);shader.setInputBuffer("lut",buf(colors,true));lastPal=pal;
   }
   boolean fine=sr&&detail!=null&&mode<=2;
   shader.setFloatUniform("highRes",fine?1f:0f);
   if(fine){
    float gain=255f/Math.max(1,hi-lo);
    for(int i=0;i<19200;i++)detailPix[i]=0xff000000|(Math.max(0,Math.min(255,Math.round((detail[i]-lo)*gain)))<<16);
    big.setPixels(detailPix,0,160,0,0,160,120);
    shader.setInputBuffer("heat",buf(big,true));
   }else{
   for(int i=0;i<4800;i++){
    int val=Math.max(0,Math.min(255,Math.round(((mode==5?raw[i]:smooth[i])-lo)*255f/Math.max(1,hi-lo))));
    pix[i]=0xff000000|val<<16;
   }
   ir.setPixels(pix,0,80,0,0,80,60);shader.setInputBuffer("heat",buf(ir,false));
   }
   shader.setFloatUniform("mode",needCam()&&lastRGB==0?0:adjust?2:mode);
   shader.setFloatUniform("strength",adjust?.5f:mix);
   shader.setFloatUniform("shift",active()?liveX:dx,active()?liveY:dy);shader.setFloatUniform("zoom",active()?liveZ:z);
   shader.setFloatUniform("rot",(float)Math.cos(angle*Math.PI/2),(float)Math.sin(angle*Math.PI/2));
  }
  void render(Canvas c){
   prepareShader();
   c.save();c.concat(map);p.setColor(white);p.setShader(shader);c.drawRect(0,0,80,60,p);p.setShader(null);c.restore();
  }
  String state="";
  String[] names={"IJzer","Vuur","Poollicht","Grijs","Invers"};
  int[][] ramps={{0xff090726,0xff561197,0xffc5266e,0xfffa6534,0xffffc746,0xffffffed},
  {0xff000000,0xff940920,0xffff3100,0xffffda28,0xffffffff},
  {0xff101542,0xff215fc4,0xff00c8bb,0xffb6ef67,0xffffffdf},
  {0xff000000,0xffffffff},{0xffffffff,0xff000000}};
  int[] raw,pix=new int[4800];
  int pal,lo,hi,x=40,y=30;
  volatile boolean pause; boolean lock,celsius; int turn; float extra; Matrix map=new Matrix(),back=new Matrix();
  String temp(int z){return String.format(new Locale("nl","NL"),"%.1f",z/100.0-273.15)+(char)176+"C";}
  String point(){
   int[] a=new int[9];
   int n=0;
   for(int j=Math.max(0,y-1);j<=Math.min(59,y+1);j++)
    for(int i=Math.max(0,x-1);i<=Math.min(79,x+1);i++)a[n++]=raw[80*j+i];
   Arrays.sort(a,0,n);return temp(a[n/2]);
  }
  Paint p=new Paint(3);
  Bitmap im=Bitmap.createBitmap(80,60,Bitmap.Config.ARGB_8888);
  int white=0xfff4f6fb,muted=0xffa4afc4,accent=0xffffad60,bg=0xff0c1018,card=0xff1a2231;
  float top,h,s;
  void box(Canvas c,float l,float t,float w,float h,float r,int color){
   p.setColor(color);c.drawRoundRect(l,t,l+w,t+h,r,r,p);
  }
  void label(Canvas c,String a,float x,float y,float size,int color,boolean center){
   p.setTextAlign(center?Paint.Align.CENTER:Paint.Align.LEFT);
   p.setColor(color);p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif-medium",0));c.drawText(a,x,y,p);
  }
  void ramp(Canvas c,float x,float y,float w,float height,int i){
   p.setShader(new LinearGradient(x,y,x+w,y,ramps[i],null,Shader.TileMode.CLAMP));
   box(c,x,y,w,height,4,white);p.setShader(null);
  }
  float level(int a){return Math.max(0,Math.min(1,(a-lo)/(float)(hi-lo)));}

  float bottom,zoom;
  void pill(Canvas c,String name,float l,float t,float w,float height,boolean on){
   box(c,l,t,w,height,10,on?accent:card);
   label(c,name,l+w/2,t+height/2+4,12,on?bg:white,true);
  }
  void slider(Canvas c,String name,float t,float value,String read){
   label(c,name,14,t+5,13,white,false);
   box(c,94,t-2,186,4,2,card);box(c,94,t-2,186*value,4,2,accent);
   p.setColor(white);c.drawCircle(94+186*value,t,7,p);label(c,read,319,t+5,12,muted,true);
  }
  protected void onDraw(Canvas c){
   s=Math.min(getWidth()/360f,getHeight()/640f);h=getHeight()/s;
   top=55;bottom=h-360;
   zoom=Math.min(360f/(turn%2==0?80:60),(bottom-top)/(turn%2==0?60:80));
   map.setTranslate(-40,-30);map.postScale(zoom,zoom);map.postRotate(90*turn);
   map.postTranslate(180,(top+bottom)/2);map.invert(back);
   c.drawColor(bg);c.translate((getWidth()-360*s)/2,0);c.scale(s,s);
   for(int i=0;i<3;i++)box(c,14+i*6,24-i*5,4,12+i*5,2,ramps[0][i+2]);
   label(c,adjust?"Uitlijning":"Warmtebeeld",39,35,18,white,false);
   boolean missing=needCam()&&lastRGB==0;
   label(c,saving?"Opslaan...":SystemClock.uptimeMillis()<savedUntil?"Opgeslagen":pause?"Pauze":raw==null?state:missing?"Alleen IR":"Live",205,34,12,raw!=null&&!pause&&!missing?0xff60e3bb:accent,true);
   pill(c,adjust?"Klaar":"Uitlijnen",263,10,85,36,adjust);
   if(raw!=null){
    render(c);
    float[] pt={x+.5f,y+.5f};map.mapPoints(pt);
    p.setStyle(Paint.Style.STROKE);
    for(int k=0;k<2;k++){p.setStrokeWidth(3-k*1.6f);p.setColor(k==0?bg:white);c.drawCircle(pt[0],pt[1],8,p);c.drawCircle(pt[0],pt[1],1,p);}
    p.setStyle(Paint.Style.FILL);
   }else label(c,state.equals("Opstarten")?"Sensor opwarmen\u2026":"Tik om opnieuw te proberen",180,(top+bottom)/2,15,white,true);
   c.translate(0,bottom);
   label(c,celsius?"Meetpunt":"Relatief",14,25,12,muted,false);
   label(c,raw==null?"--":celsius?point():Math.round(level(raw[80*y+x])*100)+"%",118,26,18,white,true);
   ramp(c,170,13,175,7,pal);
   label(c,celsius&&raw!=null?temp(lo):"Koel",170,36,10,muted,false);
   label(c,celsius&&raw!=null?temp(hi):"Warm",304,36,10,muted,false);
   if(adjust){
    for(int i=0;i<3;i++)pill(c,profiles[i],12+114*i,48,108,34,profile==i);
    slider(c,"Horizontaal",107,.5f+horizontal()/(ax()==0?360:480),Math.round(horizontal())+" px");
    slider(c,"Verticaal",149,.5f+vertical()/(ax()==0?480:360),Math.round(vertical())+" px");
    label(c,"Zoom "+Math.round(z*100)+"%",14,196,13,white,false);
    box(c,94,189,158,4,2,card);float f=(z-.6f)/1.8f;box(c,94,189,158*f,4,2,accent);
    p.setColor(white);c.drawCircle(94+158*f,191,7,p);
    pill(c,"-1",266,174,38,34,false);pill(c,"+1",310,174,38,34,false);
    pill(c,"\u21bb "+angle*90+(char)176,12,218,80,39,false);
    pill(c,busy?"Zoeken":undo?"Terug":"Auto",97,218,80,39,true);pill(c,"Herstel",182,218,80,39,false);
    pill(c,pause?"Hervat":"Pauze",267,218,80,39,pause);
    label(c,message.length()>0?message:"Auto zoekt zoom en positie. Houd de camera stil.",180,285,12,muted,true);return;
   }
   for(int i=0;i<6;i++)pill(c,modes[i],12+114*(i%3),48+39*(i/3),108,34,i==mode);
   if(mode==1||mode==2)slider(c,mode==1?"Contour":"Menging",144,mix,Math.round(mix*100)+"%");
   else label(c,new String[]{"Thermische weergave","","","Achtercamera","Sobel-contouren","Lepton  \u00b7  80 \u00d7 60"}[mode],180,148,12,muted,true);
   for(int i=0;i<5;i++){
    float l=12+i*68;
    box(c,l,168,64,49,10,i==pal?accent:card);ramp(c,l+6,174,52,18,i);
    label(c,names[i],l+32,208,11,i==pal?bg:white,true);
   }
   String[] btn={pause?"Hervat":"Pauze","\u21bb 90\u00b0","\u21bb 180\u00b0",lock?"Schaal los":"Zet vast"};
   for(int i=0;i<4;i++)pill(c,btn[i],12+i*85,230,80,42,i==0&&pause||i==3&&lock);
   boolean pressed=saving||SystemClock.uptimeMillis()<flashUntil;
   int ring=raw==null?muted:pressed?0xff60e3bb:accent;
   p.setColor(ring);c.drawCircle(180,316,32,p);
   p.setColor(bg);c.drawCircle(180,316,29,p);
   p.setColor(ring);c.drawCircle(180,316,pressed?19:25,p);
   box(c,168,309,24,17,4,bg);box(c,175,306,10,5,2,bg);
   p.setColor(ring);c.drawCircle(180,317,6,p);
   p.setColor(bg);c.drawCircle(180,317,3.5f,p);
   pill(c,sr?"SR aan":"SR uit",12,286,112,39,sr);
   String status=mode>2?"Alleen thermisch":!sr?"Bicubisch":detail!=null?count+" beelden":pause?"Pauze":"Wacht op beweging";
   label(c,status,68,343,10,muted,true);
   if(mode==1||mode==2){
    pill(c,follow?"Volgen aan":"Volgen uit",236,286,112,39,follow);
    String a1=missing?"Alleen warmte":(active()?(pause?"Pauze":tracking)+" "+Math.round(liveZ*100)+"%":"Profiel "+Math.round(z*100)+"%");
    label(c,a1,292,343,10,muted,true);
   }else label(c,missing?"Alleen warmte":modes[mode],292,320,12,muted,true);
  }
  int blend(int a,int b,float f){
   return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),(int)(Color.green(a)*(1-f)+Color.green(b)*f),(int)(Color.blue(a)*(1-f)+Color.blue(b)*f));
  }
  float prevX,prevY;
  float clamp(float a,float l,float r){return Math.min(r,Math.max(l,a));}
  public boolean onTouchEvent(MotionEvent e){
   if(busy)return true;
   float u=(e.getX()-(getWidth()-360*s)/2)/s,v=e.getY()/s,t=v-bottom;
   boolean down=e.getAction()==0;
   if(down){
    drag=-1;message="";prevX=u;prevY=v;
    if(!adjust&&t>=278&&t<=356&&u>=140&&u<=220){takePhoto();return true;}
    if(v<top&&u>=259&&raw!=null){
     undo=false;adjust=!adjust;resetFit();if(adjust&&lastRGB==0)pause=false;updateCam();
    }else if(v>=top&&t<0){
     if(raw!=null)drag=0;
     else if(!state.equals("Opstarten")){
      if(checkSelfPermission("android.permission.CAMERA")!=0)requestPermissions(new String[]{"android.permission.CAMERA"},1);else start();
     }
    }else if(adjust){
     if(t>=45&&t<85){undo=false;save();profile=(int)clamp((u-9)/114,0,2);loadProfile();}
     if(t>=86&&t<212){
      if(t>=170&&u>263){undo=false;z=clamp((Math.round(z*100)+(u<307?-1:1))/100f,.6f,2.4f);}
      else drag=1+(int)((t-86)/42);
     }
     if(t>=218&&t<262){
      if(u<94){undo=false;angle=(angle+1)%4;}
      else if(u<180)autoFit();
      else if(u<265){undo=false;dx=profile==0?66:profile==1?9:25;dy=profile==1?-21:-4;z=profile==1?1.35f:1.10f;angle=2;}
      else if(raw!=null)pause=!pause;
     }
    }else if(t>=45&&t<123){
     mode=(int)clamp((u-9)/114,0,2)+(t>=85?3:0);
     resetFit();if(needCam()&&lastRGB==0)pause=false;updateCam();
    }else if(t>=123&&t<165&&(mode==1||mode==2))drag=4;
    else if(t>=165&&t<221)pal=(int)clamp((u-10)/68,0,4);
    else if(t>=278&&u>=230&&(mode==1||mode==2)){follow=!follow;resetFit();}
    else if(t>=278&&u<130)sr=!sr;
    else if(t>=224&&t<278&&raw!=null){
     if(u<94){pause=!pause;ticket++;confirm=0;nextFit=0;}
     else if(u<180)turn=(turn+1)%4;
     else if(u<266)turn=(turn+2)%4;
     else lock=!lock;
    }
   }
   if(drag==0){
    float[] pt={u,v,prevX,prevY};back.mapPoints(pt);
    if(adjust){
     double a=angle*Math.PI/2;float vx=(pt[0]-pt[2])*8/z,vy=(pt[1]-pt[3])*8/z;
     dx=clamp(dx+(float)(vx*Math.cos(a)-vy*Math.sin(a)),-240,240);
     dy=clamp(dy+(float)(vx*Math.sin(a)+vy*Math.cos(a)),-180,180);
    }else if(pt[0]>=0&&pt[0]<80&&pt[1]>=0&&pt[1]<60){x=(int)pt[0];y=(int)pt[1];}
    prevX=u;prevY=v;
   }
   float b=clamp((u-94)/186,0,1);
   if(drag>=0)undo=false;
   if(drag==1){if(ax()!=0)dx=ax()*(b-.5f)*480;else dy=-ay()*(b-.5f)*360;}
   if(drag==2){if(ax()!=0)dy=ax()*(b-.5f)*360;else dx=ay()*(b-.5f)*480;}
   if(drag==3)z=clamp((60+Math.round((u-94)*180/158))/100f,.6f,2.4f);
   if(drag==4)mix=b;
   if(e.getAction()==1||e.getAction()==3){drag=-1;save();}
   invalidate();return true;
  }
 }
}




