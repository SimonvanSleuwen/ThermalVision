import java.util.Arrays;
import java.util.concurrent.*;
public class TestMotion {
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
 static int field(double x,double y){
  if(x>12&&x<65&&y>9&&y<49){
   if(x>20&&x<32&&y>15&&y<24)return 65;
   if((x-47)*(x-47)+(y-35)*(y-35)<64)return 215;
   return 140;
  }
  return 20;
 }

 static class SystemClock {static long now=2000;static long elapsedRealtime(){return now;}}
 boolean pause,adjust; int session,mode=1,angle=2,hi=29600,lo=29000;float z=1.35f,dx=0,dy=0;long lastRGB;
 int[] raw=new int[4800],video=new int[307200];
 void invalidate(){}
 void runOnUiThread(Runnable r){r.run();}
   boolean follow=true,working;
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
   runOnUiThread(()->{
    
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
     
     invalidate();
    });
   });
  }
  float candidateX,candidateY,candidateZ;

 public static void main(String[] args){new TestMotion().test();}
 void test(){
  resetFit();
  for(int n=0;n<150;n++){
   int frame=n<60?n:n<80?60:n<130?140-n:10;
   int zoom=127+frame/3,x=frame/3-9,y=frame/4-7;
   int pan=(int)(6*Math.sin(frame*.1));
   raw=new int[4800];
   for(int i=0;i<4800;i++)raw[i]=29000+field(i%80+.5+pan,i/80+.5)*3;
   for(int i=0;i<video.length;i++)video[i]=n>=130?0:(255-field(40-(i%640-319.5+x)*zoom/800+pan,30-(i/640-239.5+y)*zoom/800))<<16;
   SystemClock.now+=116;lastRGB=SystemClock.now;followFrame();
   if(n%15==14||n==129)System.out.println(n+" zoom="+zoom+" live="+Math.round(liveZ*100)+" x="+Math.round(liveX)+" y="+Math.round(liveY)+" updates="+updates+" "+tracking);
  }
  tracker.shutdown();
 }
}
