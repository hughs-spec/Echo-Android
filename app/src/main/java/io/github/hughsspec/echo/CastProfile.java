package io.github.hughsspec.echo;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** A local, read-only introduction. No persona prompts or account data are displayed. */
final class CastProfile extends LinearLayout {
    final TextView title,bio,example;
    private final Main host;
    private Roles.Role current;
    private boolean japanese,reveal;

    CastProfile(Main a){
        super(a);host=a;setOrientation(VERTICAL);
        setPadding(a.dp(14),a.dp(9),a.dp(14),a.dp(10));
        title=a.words(this,"",16,a.ink,true);
        bio=a.words(this,"",14,a.ink,false);
        example=a.words(this,"",14,a.blue,true);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    void bind(Roles.Role role,boolean ja){
        if(role==current&&ja==japanese)return;
        current=role;japanese=ja;
        JSONObject profile=CastPicker.profile(role,ja);
        String story=profile==null?"":profile.optString("bio").trim();
        String line=profile==null?"":profile.optString("try").trim();
        title.setText(CastPicker.displayName(role,ja));
        bio.setText(story);
        example.setText(line.isEmpty()?"":ja?"「"+line+"」と入力してみて":"试着说「"+line+"」");
        example.setVisibility(line.isEmpty()?GONE:VISIBLE);
        setVisibility(story.isEmpty()?GONE:VISIBLE);
        int accent=CastPicker.shade(role,"primary",host.blue);
        title.setTextColor(CastPicker.shade(role,"ink",host.ink));
        GradientDrawable paper=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{CastPicker.tint(accent,.10f),0xbeffffff});
        paper.setCornerRadius(host.dp(16));paper.setStroke(host.dp(1),0xcfffffff);
        setBackground(paper);
    }

    // Only deliberate taps should scroll a partially hidden introduction into view.
    // Wait for its new line breaks, especially when a pet reserves space on one side.
    void reveal(){
        if(isShown()){reveal=true;requestLayout();}
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        super.onLayout(changed,l,t,r,b);
        if(!reveal)return;
        reveal=false;
        post(()->{
            if(isShown()&&getHeight()<host.settingsPage.getHeight())
                requestRectangleOnScreen(new Rect(0,0,getWidth(),getHeight()),false);
        });
    }
}
