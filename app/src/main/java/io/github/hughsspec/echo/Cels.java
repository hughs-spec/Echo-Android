package io.github.hughsspec.echo;
import android.graphics.*;
import android.content.*;
import android.content.res.AssetManager;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.concurrent.*;

// Native transparent animation sheets. Anchor feet and wall contact independently
// for each cel. The wall sequence is played in reverse before leaving the wall.
final class Cels {
    static final int WALL=13,HAND=14,YAWN=15;
    private static final int[] wallRight={378,705,1037,1394,1750};
    private static final int[] wallLeft={42,333,690,1080,1436};
    private static final int[] wallBase={872,870,869,868,869};
    private static final int[] handFoot={195,552,910,1266,1624,1980};
    static final android.util.LruCache<String,Bitmap> sheets=new android.util.LruCache<>(3);
    static final ExecutorService loader=Executors.newSingleThreadExecutor();
    private static AssetManager assets;
    private static final HashMap<String,Boolean> available=new HashMap<>();
    static synchronized void init(Context c){
        assets=c.getApplicationContext().getAssets();
        available.clear();
    }
    // Only inspect files referenced by the role. Do not decode pages at startup.
    static synchronized boolean available(String file){
        if(assets==null||file==null||file.isEmpty())return false;
        Boolean known=available.get(file);
        if(known!=null)return known;
        boolean exists;
        try(InputStream in=assets.open(file)){exists=true;}
        catch(IOException e){exists=false;}
        available.put(file,exists);
        return exists;
    }
    static Bitmap load(android.util.LruCache<String,Bitmap> cache,Context context,String file){
        if(file==null||file.isEmpty())return null;
        Bitmap ready=cache.get(file);
        if(ready!=null)return ready;
        // A draw of an already warm page should never wait on an unrelated decoder.
        if(!available(file))return null;
        Bitmap decoded=Sprite.bitmap(context,file);
        if(decoded==null)return null;
        decoded.prepareToDraw();
        synchronized(cache){
            ready=cache.get(file);
            if(ready!=null)return ready;
            cache.put(file,decoded);return decoded;
        }
    }
    static Bitmap get(Context c,Roles.Role role,int mode){return load(sheets,c,role.file(mode));}
    private static volatile Object generation;
    static void cancelWarm(){generation=null;}
    static void warm(Context c){
        Context app=c.getApplicationContext();Roles.Role role=Roles.current(c);
        Object token=new Object();generation=token;
        loader.execute(()->{
            if(generation!=token)return;
            if(role.sheet.has("binding")){
                try{
                    Acting.page(app,Skeleton.read(app,role.sheet.getString("binding")).getString("file"));
                }catch(Exception ignored){}
                if(generation!=token)return;
            }
            if(role.skin.quiet!=null){
                Acting.page(app,role.skin.quiet.file);
                if(generation!=token)return;
                Acting.page(app,role.skin.quiet.restFile);
            }
            if(generation==token&&role.skin.handling!=null)Acting.page(app,role.skin.handling.file);
            Acting.Rig rig=role.skin.rig;
            if(rig!=null)for(int p=rig.files.length-1;p>=0&&generation==token;p--)rig.prepare(app,p);
            for(int id:new int[]{13,14,15,17})if(generation==token&&role.allowed[id])get(app,role,id);
        });
    }
    static void fish(Canvas c,Sprite s,Bitmap art){
        int w=s.getWidth(),h=s.getHeight(),f=s.frame,n=c.save();
        if(s.mode==WALL){
            if(s.facing<0)c.scale(-1,1,w/2f,0);
            int right=new int[]{410,834,1249,1680,2106}[f];
            float scale=h*.707f/492f;
            c.translate(w-(f==0?w*.12f:0),h*.937f);c.scale(scale,scale);c.translate(-right,-601);
            c.clipRect(434*f,0,434*(f+1),724);
        }else{
            int center=new int[]{215,565,913,1257,1610,1959}[f];
            float scale=h*.707f/445f;
            c.translate(w/2f,h*.937f);c.scale(scale,scale);c.translate(-center,-586);
            c.clipRect(center-172,0,center+174,724);
        }
        c.drawBitmap(art,0,0,s.paint);c.restoreToCount(n);
    }
    static void draw(Canvas c,Sprite s){
        int m=s.mode,f=s.frame;
        Bitmap art=get(s.getContext(),s.role,m);
        if(art==null){s.drawFallback(c);return;}
        if(!s.pink){fish(c,s,art);return;}
        int w=s.getWidth(),h=s.getHeight(),n=c.save();
        float floor=h*199f/208f;
        if(m==WALL){
            int j=Math.min(4,f);
            float k=h*.817f/859f;
            if(s.facing<0)c.scale(-1,1,w/2f,0);
            float rx=w-new float[]{.086f,.032f,.008f,.003f,.003f}[j]*h;
            c.translate(rx,floor);c.scale(k,k);c.translate(-wallRight[j],-wallBase[j]);
            int l=wallLeft[j],r=wallRight[j];
            c.clipRect(l,0,r,art.getHeight());
            if(j==0)c.clipOutRect(317,705,r,887);
            if(j==1){c.clipOutRect(l,0,396,709);c.clipOutRect(674,755,r,887);}
            if(j==2)c.clipOutRect(l,0,749,730);
            c.drawBitmap(art,0,0,s.paint);
        }else{
            int j=Math.min(f,5);boolean hand=m==HAND;
            int center=hand?handFoot[j]:190+362*j;
            float k=h*.817f/(hand?701f:706f);
            c.translate(w/2f,floor);c.scale(k,k);c.translate(-center,hand?-712:-718);
            c.clipRect(j*362,0,j*362+362,724);c.drawBitmap(art,0,0,s.paint);
        }
        c.restoreToCount(n);
    }
    static int hit(Sprite s,float x,float y){
        float a=(s.facing<0?x:s.getWidth()-x)/s.getHeight();
        float b=y/s.getHeight();
        if(s.frame<3)return b<.12f||b>.99f?-2:b<.34f?11:b<.60f?3:10;
        if(a<0||a>.40f||b<.12f||b>.98f)return -2;
        if(b<.30f)return a<.17f?11:-2;
        if(b<.52f)return a<.21f?3:-2;
        if(b<.77f)return a<.28f?10:-2;
        return a>.12f&&a<.39f?10:-2;
    }
}
