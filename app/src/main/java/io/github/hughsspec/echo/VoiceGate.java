package io.github.hughsspec.echo;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

// A real user-visible, single-purpose activity for a pet restored by the OS.
// Never request audio at boot or resume a recording across a focus change.
public final class VoiceGate extends Activity implements PressVoice.Host {
    static Intent intent(Context c){
        return new Intent(c,VoiceGate.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }
    final Handler ui=new Handler(Looper.getMainLooper());
    TextView message;
    Button button;
    PressVoice voice;
    boolean visible,pending,asked,backFromSettings,ready,inWindow,delivered;
    String words;
    boolean japanese;
    int sequence;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    boolean unlocked(){return getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();}
    boolean granted(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    protected void onCreate(Bundle state){
        super.onCreate(state);japanese=Lang.ja(this);
        if(state!=null)asked=state.getBoolean("asked");
        setFinishOnTouchOutside(true);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(22),dp(19),dp(22),dp(18));
        GradientDrawable fill=new GradientDrawable();fill.setColor(0xfff5f6ff);fill.setCornerRadius(dp(25));box.setBackground(fill);
        TextView title=new TextView(this);title.setText(japanese?"Echo  ·  ペットと話す":"Echo  ·  桌宠语音");title.setTextSize(18);title.setTextColor(0xff292840);title.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(title);
        message=new TextView(this);message.setTextSize(15);message.setTextColor(0xff514e6c);
        message.setPadding(0,dp(10),0,dp(10));message.setLineSpacing(dp(3),1);box.addView(message);
        message.setText(granted()?(japanese?"音声入力を再開しています…":"正在恢复桌宠语音…"):(japanese?"長押しで話すにはマイクの権限が必要です。":"按住说话需要使用麦克风。"));
        button=new Button(this);button.setVisibility(View.GONE);button.setAllCaps(false);button.setTextColor(Color.WHITE);
        button.setStateListAnimator(null);box.addView(button,new LinearLayout.LayoutParams(-1,dp(48)));
        light(false);setContentView(box);
        getWindow().setLayout(Math.min(dp(328),getResources().getDisplayMetrics().widthPixels-dp(34)),WindowManager.LayoutParams.WRAP_CONTENT);
        if(getSharedPreferences("local",0).getBoolean(FloatPet.PROTECT_CHAT,false))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        voice=new PressVoice(this,new LocalVoice(this),getResources().getDisplayMetrics().density);
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("asked",asked);}
    protected void onStart(){super.onStart();FloatPet.page(true);}
    protected void onResume(){
        super.onResume();visible=true;
        if(japanese!=Lang.ja(this)){words=null;finish();return;}
        if(backFromSettings){backFromSettings=false;pending=false;}
        ui.post(()->{if(hasWindowFocus())advance();});
    }
    public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(focus)advance();else if(voice!=null&&voice.working())voice.abort(japanese?"キャンセルしました。もう一度長押ししてください。":"已取消，按住重新说。");
    }
    void advance(){
        if(!visible||isFinishing()||pending||inWindow)return;
        if(!unlocked()||!FloatPet.on||!FloatPet.wanted(this)){finish();return;}
        if(!granted()){
            if(!asked&&(!getSharedPreferences("local",0).getBoolean("micAsked35",false)||shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))){
                asked=pending=true;
                getSharedPreferences("local",0).edit().putBoolean("micAsked35",true).apply();
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},14);
            }else needPermission();
            return;
        }
        if(FloatPet.needsWindow()){windowMode();return;}
        pending=true;
        int id=++sequence;
        button.setVisibility(View.GONE);message.setText(japanese?"許可されました。音声入力を再開しています…":"已授权，正在恢复桌宠语音…");
        ResultReceiver result=new ResultReceiver(ui){
            protected void onReceiveResult(int code,Bundle data){complete(id,code==1);}
        };
        try{
            startForegroundService(new Intent(this,FloatPet.class).setAction(FloatPet.ARM).putExtra("result",result));
            ui.postDelayed(()->complete(id,false),3000);
        }catch(RuntimeException unavailable){complete(id,false);}
    }
    void complete(int id,boolean ok){
        if(id!=sequence||!pending||isFinishing()||!visible)return;
        pending=false;sequence++;
        if(!granted()){needPermission();return;}
        if(ok&&FloatPet.microphone){ready=true;finish();}
        else windowMode();
    }
    void needPermission(){
        message.setText(japanese?"マイクの使用を許可すると、長押しで話せます。":"Echo 还没有麦克风权限。允许后就可以按住说话。");
        button.setVisibility(View.VISIBLE);button.setText(japanese?"アプリの権限を開く":"打开应用权限");
        button.setOnClickListener(v->{
            try{backFromSettings=pending=true;startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
            catch(RuntimeException missing){pending=backFromSettings=false;hint(japanese?"端末の設定で Echo にマイクの使用を許可してください。":"请在系统设置中允许 Echo 使用麦克风。");}
        });
    }
    public void onRequestPermissionsResult(int id,String[] names,int[] result){
        super.onRequestPermissionsResult(id,names,result);
        if(id==14){pending=false;if(!granted())needPermission();else if(hasWindowFocus())advance();}
    }
    void windowMode(){
        inWindow=true;pending=false;
        hint(japanese?"マイクは許可済みです。ホーム画面では録音できないため、ここで長押しして話し、離して送信してください。日本語は文字入力のみです。":"已授权。桌面录音暂不可用，在这里按住说话，松开发送。");
        button.setVisibility(View.VISIBLE);button.setText(japanese?"長押しして話す":"按住说话");button.setOnClickListener(null);button.setOnTouchListener(voice);
    }
    public void hint(String text){message.setText(text);}
    public void light(boolean active){
        GradientDrawable bg=new GradientDrawable();bg.setColor(active?0xff985675:0xff6258cd);bg.setCornerRadius(dp(24));button.setBackground(bg);
        if(active)button.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }
    public boolean available(){
        PetMind m=PetMind.get(this);
        return visible&&inWindow&&granted()&&unlocked()&&!m.busy&&!m.testing&&FloatPet.on&&FloatPet.wanted(this);
    }
    public void voiceUnavailable(){hint(granted()?(japanese?"今は録音できません。少しお待ちください。":"请稍等，当前没法开始录音。"):(japanese?"Echo にマイクの使用を許可してください。":"请先允许 Echo 使用麦克风。"));}
    public void submit(String text){if(available()){words=text;finish();}}
    protected void onPause(){
        visible=false;
        if(granted()&&pending&&!backFromSettings){sequence++;pending=false;}
        if(voice.working())voice.abort(japanese?"キャンセルしました。もう一度長押ししてください。":"已取消，按住重新说。");
        super.onPause();
    }
    protected void onStop(){
        FloatPet.page(false);
        if(isFinishing()&&!delivered&&japanese==Lang.ja(this)){delivered=true;FloatPet.returnToPet(words,ready);}
        super.onStop();
    }
    protected void onDestroy(){ui.removeCallbacksAndMessages(null);voice.abort(null);super.onDestroy();}
}
