import java.util.Arrays;

public class TestStack {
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
   used=0;long now=System.nanoTime()/1000000L;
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

 static double field(double x,double y){
  return 29800+140*Math.sin(.28*x+.04*y)+110*Math.cos(.32*y)+60*Math.sin(.15*x-.18*y)+35*Math.sin(2.4*x+.1*y)+28*Math.cos(2.2*y-.3*x);
 }
 public static void main(String[] args){
  Stack s=new Stack();
  double a=0,b=0;int count=0,active=0;
  long[] times=new long[120];
  for(int n=0;n<140;n++){
   int[] input=new int[4800];double dx=(n%2)*.5,dy=((n/2)%2)*.5;
   for(int i=0;i<4800;i++)input[i]=(int)Math.round(field(i%80+dx,i/80+dy));
   long t=System.nanoTime();float[] f=s.add(input,700);
   if(n<20)continue;
   times[n-20]=System.nanoTime()-t;
   if(f!=null)active++;
   for(int y=8;y<112;y++)for(int x=8;x<152;x++){
    float u=.5f*x-.25f,v=.5f*y-.25f;
    double target=field(u+dx,v+dy),base=Stack.sample(input,u,v);
    a+=Math.pow(base-target,2);b+=Math.pow((f==null?base:f[y*160+x])-target,2);count++;
   }
  }
  java.util.Arrays.sort(times);
  System.out.println("active="+active+" rmsBase="+Math.sqrt(a/count)+" rmsStack="+Math.sqrt(b/count)+" medianMs="+times[60]/1e6+" p95="+times[113]/1e6);
 }
}

