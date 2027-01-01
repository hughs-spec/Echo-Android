package io.github.hughsspec.echo;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import java.io.*;

// Only personal photos are still.
final class ChatPortrait extends ImageView {
    static final String MODE="chat_profile3", REVISION="chat_photo_revision";
    static final int DEFAULT=1, PERSONAL=2;
    private static Bitmap art;
    int current=-1;
    static int mode(Context context){
        return context.getSharedPreferences("local",0).getInt(MODE,Roles.defaultRole);
    }
    static boolean fixed(Context context){return mode(context)==PERSONAL;}
    static void select(Context context,int which){
        context.getSharedPreferences("local",0).edit().putInt(MODE,which).apply();
    }
    ChatPortrait(Context context,int radius){
        super(context);
        GradientDrawable d=new GradientDrawable();
        d.setColor(Color.TRANSPARENT);
        d.setCornerRadius(radius*getResources().getDisplayMetrics().density);
        setBackground(d);setClipToOutline(true);
        load();
    }
    void load(){
        current=mode(getContext());
        if(current!=PERSONAL){
            setImageDrawable(null);setVisibility(GONE);return;
        }
        Bitmap value=current==PERSONAL?PetPhoto.get(getContext()):null;
        boolean custom=value!=null;
        if(!custom){
            if(art==null)try(InputStream file=getContext().getAssets().open("ripple-idle.png")){
                BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;
                art=BitmapFactory.decodeStream(file,null,o);
            }catch(IOException e){throw new IllegalStateException(e);}
            value=art;
        }
        setClipToOutline(custom);
        setScaleType(ScaleType.FIT_CENTER);
        setContentDescription(custom?"个人聊天头像":"泡泡");
        setImageBitmap(value);setVisibility(VISIBLE);
    }
}
