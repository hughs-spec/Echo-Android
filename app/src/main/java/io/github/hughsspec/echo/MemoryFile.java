package io.github.hughsspec.echo;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import org.json.*;
import javax.crypto.*;
import javax.crypto.spec.*;

// File keys and names stay inside the encrypted memory vault. Binary blocks are
// authenticated separately, so viewing a large attachment needs little memory.
public final class MemoryFile extends ContentProvider {
    static final int BLOCK=128*1024,LIMIT=64*1024*1024;
    static final String AUTH=BuildConfig.APPLICATION_ID+".memory";
    static Uri uri(String id){return new Uri.Builder().scheme("content").authority(AUTH).appendPath(id).build();}
    static File path(Context c,String id)throws IOException{
        if(id==null||!id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new FileNotFoundException();
        File dir=new File(c.getFilesDir(),"attachments");if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException();
        return new File(dir,id);
    }
    static Cipher block(byte[] key,int i,boolean write)throws Exception{
        Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce=java.nio.ByteBuffer.allocate(12).putLong(0).putInt(i).array();
        aes.init(write?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        return aes;
    }
    static JSONObject store(Context c,String name,String mime,InputStream input)throws Exception{
        if(input==null)throw new IOException();
        String id=UUID.randomUUID().toString();
        byte[] key=new byte[32];new java.security.SecureRandom().nextBytes(key);
        File f=path(c,id);int size=0,seq=0;
        try(FileOutputStream out=new FileOutputStream(f)){
            byte[] data=new byte[BLOCK];
            for(;;){
                int filled=0,n;
                while(filled<data.length&&(n=input.read(data,filled,data.length-filled))>0)filled+=n;
                if(filled==0)break;
                if(size+filled>LIMIT)throw new IOException("size");
                out.write(block(key,seq++,true).doFinal(data,0,filled));size+=filled;
                if(filled<BLOCK)break;
            }
            out.getFD().sync();
            return new JSONObject().put("id",id).put("key",Base64.getEncoder().encodeToString(key))
                 .put("at",System.currentTimeMillis()).put("size",size).put("mime",mime).put("name",name);
        }catch(Exception e){f.delete();throw e;}
    }
    static InputStream read(Context c,JSONObject data)throws Exception{
        final byte[] key=Base64.getDecoder().decode(data.getString("key"));
        int size=data.getInt("size");File f=path(c,data.getString("id"));
        if(size<0||size>LIMIT||!f.isFile()||f.length()!=size+16*((size+BLOCK-1)/BLOCK))throw new IOException();
        DataInputStream in=new DataInputStream(new FileInputStream(f));
        return new InputStream(){
            int remaining=size,index,at;
            byte[] bytes=new byte[0];
            boolean fill()throws IOException{
                if(at<bytes.length)return true;
                if(remaining==0)return false;
                int n=Math.min(remaining,BLOCK);byte[] raw=new byte[n+16];in.readFully(raw);
                try{bytes=block(key,index++,false).doFinal(raw);}
                catch(Exception ex){throw new IOException(ex);}
                at=0;remaining-=n;return true;
            }
            public int read()throws IOException{return fill()?bytes[at++]&255:-1;}
            public int read(byte[] b,int off,int len)throws IOException{
                if(len==0)return 0;
                if(!fill())return -1;
                int n=Math.min(len,bytes.length-at);System.arraycopy(bytes,at,b,off,n);at+=n;return n;
            }
            public void close()throws IOException{in.close();}
        };
    }
    public boolean onCreate(){return true;}
    JSONObject item(Uri u)throws Exception{
        String id=u.getLastPathSegment();
        if(id==null||!uri(id).equals(u))throw new FileNotFoundException();
        return PetMind.get(getContext()).file(id);
    }
    public String getType(Uri u){try{return item(u).getString("mime");}catch(Exception ex){return null;}}
    public Cursor query(Uri u,String[] projection,String where,String[] args,String order){
        try{
            JSONObject o=item(u);String[] p=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor result=new MatrixCursor(p);MatrixCursor.RowBuilder r=result.newRow();
            for(String k:p)r.add(OpenableColumns.DISPLAY_NAME.equals(k)?o.getString("name"):OpenableColumns.SIZE.equals(k)?o.get("size"):null);
            return result;
        }catch(Exception ex){return null;}
    }
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        try{
            JSONObject data=item(uri);
            File f=File.createTempFile("view",null,getContext().getCacheDir());
            // Open an unlinked file. The OS discards its contents on last close.
            try(FileOutputStream out=new FileOutputStream(f);InputStream in=read(getContext(),data)){
                ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
                try{
                    if(!f.delete())throw new IOException();
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1)out.write(buf,0,n);
                    return fd;
                }catch(Exception ex){fd.close();throw ex;}
            }finally{f.delete();}
        }catch(Exception ex){throw new FileNotFoundException();}
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
