package io.github.hughsspec.echo;

import android.graphics.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.*;

final class PetPhoto {
    static final String CHOICE="pet_portrait";
    static volatile Bitmap photo;
    private static boolean attempted;
    static AtomicFile file(Context c){return new AtomicFile(new File(c.getFilesDir(),"my-portrait.png"));}
    static synchronized Bitmap get(Context c){
        if(!attempted){
            attempted=true;
            if(c.getSharedPreferences("local",0).getBoolean(CHOICE,false))
                try(InputStream f=file(c).openRead()){photo=BitmapFactory.decodeStream(f);}catch(IOException ignored){}
        }
        return photo;
    }
    static Bitmap decode(InputStream in)throws IOException{
        if(in==null)throw new IOException();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] block=new byte[8192];int n;
        while((n=in.read(block))>0){
            if(bytes.size()+n>12*1024*1024)throw new IOException();
            bytes.write(block,0,n);
        }
        byte[] data=bytes.toByteArray();
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,opt);
        if(opt.outWidth<16||opt.outHeight<16||Math.max(opt.outWidth,opt.outHeight)>16000)throw new IOException();
        opt.inJustDecodeBounds=false;opt.inSampleSize=1;
        while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>896)opt.inSampleSize*=2;
        Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length,opt);
        if(result==null)throw new IOException();
        return result;
    }
    static synchronized void save(Context c,Bitmap bitmap)throws IOException{
        AtomicFile dest=file(c);FileOutputStream out=dest.startWrite();
        try{
            if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
            dest.finishWrite(out);
        }catch(Exception ex){dest.failWrite(out);throw new IOException();}
        attempted=true;photo=bitmap;c.getSharedPreferences("local",0).edit().putBoolean(CHOICE,true)
            .putInt(ChatPortrait.MODE,ChatPortrait.PERSONAL).putLong(ChatPortrait.REVISION,System.nanoTime()).apply();
    }
    static synchronized void reset(Context c){
        file(c).delete();photo=null;attempted=true;
        SharedPreferences.Editor edit=c.getSharedPreferences("local",0).edit().remove(CHOICE).remove(ChatPortrait.REVISION);
        if(ChatPortrait.mode(c)==ChatPortrait.PERSONAL)edit.putInt(ChatPortrait.MODE,Roles.defaultRole);
        edit.apply();
    }
}
