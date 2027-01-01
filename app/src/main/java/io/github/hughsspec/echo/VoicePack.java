package io.github.hughsspec.echo;

import android.content.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.security.MessageDigest;

// Optional, locally provisioned bilingual model. The bundled model is Mandarin.
final class VoicePack {
    static final String NAME="speech-zh-en-160-1";
    static File root(Context c){return new File(c.getNoBackupFilesDir(),NAME);}
    static boolean installed(File dir){
        for(String[] row:VoicePackData.files)if(new File(dir,row[0]).length()!=Long.parseLong(row[1]))return false;
        return true;
    }
    static String modeDescription(Context context,boolean installed){
        if(Lang.ja(context))return "端末内で中国語を認識します。長押しで話し、離すと送信します。";
        return installed?"已启用本机中英双语识别。":"本机识别普通话，长按说话，松开发送，上滑取消。";
    }
    static boolean matches(File f,int off,int length,String hex)throws Exception{
        if(f.length()<off+length)return false;
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            in.seek(off);byte[] buf=new byte[65536];
            while(length>0){int n=in.read(buf,0,Math.min(buf.length,length));if(n<=0)return false;
                hash.update(buf,0,n);length-=n;}
        }
        return hex.equals(hex(hash.digest()));
    }
    static String hex(byte[] bytes){
        StringBuilder b=new StringBuilder();for(byte v:bytes)b.append(Integer.toHexString(256+(v&255)).substring(1));return b.toString();
    }
    static OnlineRecognizerConfig settings(File dir){
        OnlineRecognizerConfig cfg=new OnlineRecognizerConfig();
        cfg.setDecodingMethod("greedy_search");cfg.setEnableEndpoint(false);
        cfg.getFeatConfig().setSampleRate(16000);cfg.getFeatConfig().setFeatureDim(80);
        OnlineModelConfig mc=cfg.getModelConfig();
        mc.setProvider("cpu");mc.setModelType("zipformer2");mc.setNumThreads(2);
        mc.setTokens(new File(dir,"tokens.txt").getAbsolutePath());
        OnlineTransducerModelConfig t=mc.getTransducer();
        t.setEncoder(new File(dir,"encoder.int8.onnx").getAbsolutePath());
        t.setDecoder(new File(dir,"decoder.onnx").getAbsolutePath());
        t.setJoiner(new File(dir,"joiner.int8.onnx").getAbsolutePath());
        return cfg;
    }
}
