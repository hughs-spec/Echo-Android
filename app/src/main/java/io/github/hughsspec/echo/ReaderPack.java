package io.github.hughsspec.echo;

import android.content.Context;
import java.io.File;

// Optional local Mandarin voice files are verified before loading.
final class ReaderPack {
    private static final String NAME="reader-aishell3-v1";
    private static final int[] VOICES={1,6,2,7,16};
    static File root(Context c){return new File(c.getNoBackupFilesDir(),NAME);}
    static int speaker(SpeechStyle style){return style.japanese?-1:VOICES[style.voice%VOICES.length];}
    private static boolean matches(File dir,boolean digest){
        try{
            for(String[] row:ReaderPackData.files){
                File f=new File(dir,row[0]);int n=Integer.parseInt(row[1]);
                if(!f.isFile()||f.length()!=n||digest&&!VoicePack.matches(f,0,n,row[2]))return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
    static boolean selected(Context c){
        return !Lang.ja(c)&&matches(root(c),false)&&!c.getSharedPreferences("local",0).getBoolean("reader69Damaged",false);
    }
    // Called on the serial playback worker before opening any native handle.
    static boolean verified(Context c){
        File dir=root(c);
        if(!dir.isDirectory())return false;
        if(matches(dir,true))return true;
        c.getSharedPreferences("local",0).edit().putBoolean("reader69Damaged",true).apply();
        return false;
    }
}
