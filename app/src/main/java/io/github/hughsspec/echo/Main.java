package io.github.hughsspec.echo;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
    final int ink=0xff232440,blue=0xff5349a3,muted=0xff555976;
    LinearLayout page;
    FrameLayout root;
    ScrollView settingsPage;
    Journal home;
    Button homeGuide;
    Switch readReply,readTyped;
    Button sampleVoice;
    TextView speechHint,voiceGuide;
    Roles.Role sampleRole;
    boolean syncingSpeech;
    String ui(String zh,String ja){return Lang.pick(this,zh,ja);}
    private String currentVoice(){
        return CastPicker.displayName(Roles.current(this),Lang.ja(this));
    }
    private String voiceLabel(){
        return RoleSpeech.previewing()?ui("停止试听","試聴を停止"):ui("试听 · ","試聴 · ")+currentVoice();
    }
    private String voicePrompt(){
        return RoleSpeech.typed(this)
            ?ui("语音和打字提问都会朗读回复。","マイクでも文字入力でも、声で返事をします。")
            :ui("按住麦克风提问，角色会读出回复。","マイクで質問すると、声で返事をします。");
    }
    void speechChanged(){
        if(home!=null)home.updateButton();
        if(sampleVoice!=null){
            sampleVoice.setText(voiceLabel());
            if(RoleSpeech.previewStarted())speechHint.setText(ui("正在试听 · ","試聴中 · ")+currentVoice());
        }
    }
    private void refreshVoice(){
        boolean enabled=RoleSpeech.enabled(this);
        if(readReply.isChecked()!=enabled)sampleRole=null;
        syncingSpeech=true;
        try{
            readReply.setChecked(enabled);
            readTyped.setChecked(enabled&&RoleSpeech.typed(this));
        }finally{syncingSpeech=false;}
        int visible=enabled?View.VISIBLE:View.GONE;
        sampleVoice.setVisibility(visible);
        readTyped.setVisibility(visible);
        voiceGuide.setVisibility(visible);
        Roles.Role role=Roles.current(this);
        if(role!=sampleRole){
            sampleRole=role;
            sampleVoice.setText(voiceLabel());
            speechHint.setTextColor(enabled?blue:muted);
            String failure=RoleSpeech.feedback(this);
            speechHint.setText(enabled?(failure.isEmpty()?voicePrompt():failure):ui("开启后，桌宠和应用内的语音提问都能听到回复。","オンにすると、ペットもアプリもマイクでの質問に声で答えます。"));
        }
    }
    private Switch voiceSwitch(LinearLayout box,String title,boolean heading){
        Switch toggle=new Switch(this);
        toggle.setText(title);toggle.setTextColor(ink);toggle.setTextSize(heading?18:16);
        if(heading)toggle.setTypeface(Typeface.DEFAULT_BOLD);
        toggle.setMinHeight(dp(48));toggle.setSwitchPadding(dp(12));
        box.addView(toggle,new LinearLayout.LayoutParams(-1,-2));
        return toggle;
    }
    private void speechControls(LinearLayout sound){
        readReply=voiceSwitch(sound,ui("角色语音回复","声で返事する"),true);
        sampleVoice=action(sound,ui("试听","試聴"),true,v->{
            if(RoleSpeech.previewing()){RoleSpeech.stop();return;}
            Roles.Role role=Roles.current(this);
            speechHint.setText(ui("正在准备声音…","音声を準備中…"));
            RoleSpeech.preview(this,role,msg->{
                if(!isDestroyed()&&showingSettings&&role==Roles.current(this)&&RoleSpeech.enabled(this))
                    speechHint.setText(msg==null||msg.isEmpty()?voicePrompt():msg);
            });
        });
        speechHint=words(sound,"",14,muted,false);
        speechHint.setPadding(0,dp(8),0,dp(5));
        speechHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        readTyped=voiceSwitch(sound,ui("打字提问也朗读回复","文字入力にも声で返事"),false);
        voiceGuide=words(sound,ui("优先使用设备上已安装的离线声线。22 点至次日 8 点、铃声静音或勿扰时暂停自动朗读。记忆、文件和敏感内容只显示文字。","22 時から翌朝 8 時までと、マナーモードやおやすみモード中は自動で読み上げません。記憶やファイル、個人情報は文字のみです。"),13,muted,false);
        readTyped.setOnCheckedChangeListener((v,on)->{
            if(syncingSpeech||!RoleSpeech.enabled(this))return;
            boolean defaultHint=voicePrompt().contentEquals(speechHint.getText());
            RoleSpeech.typed(this,on);
            if(defaultHint)speechHint.setText(voicePrompt());
        });
        readReply.setOnCheckedChangeListener((v,on)->{
            if(syncingSpeech)return;
            if(!on)RoleSpeech.typed(this,false);
            RoleSpeech.enable(this,on);
            sampleRole=null;refreshVoice();
        });
        refreshVoice();
    }
    Button permission;
    TextView micInfo;
    Button language;
    boolean pendingStart,continueOverlay;
    long pendingStop;
    void deviceSettings(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(Exception e){toast(ui("请到系统设置的应用管理中找到Echo，打开麦克风权限。","端末のアプリ設定で Echo のマイクを許可してください。"));}
    }
    void micSettings(){
        if(!allowed()){
            if(!prefs.getBoolean("micAsked35",false)||shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)){
                pendingStart=false;askVoice();return;
            }
            toast(ui("在系统权限中选择「麦克风」，允许使用。","アプリの権限でマイクを許可してください。"));deviceSettings();return;
        }
        if(FloatPet.wanted(this)&&FloatPet.on&&!FloatPet.microphone){startPet(false);return;}
        deviceSettings();
    }
    boolean showingSettings,resumed;
    private final int[] at=new int[2];
    int petBottom(){
        if(root==null||root.getHeight()<=0)return 0;
        root.getLocationOnScreen(at);
        int limit=at[1]+root.getHeight()-root.getPaddingBottom();
        if(!showingSettings&&home!=null){
            View bar=(View)home.input.getParent();
            if(bar.getVisibility()==View.VISIBLE&&bar.getHeight()>0){
                bar.getLocationOnScreen(at);
                if(at[1]>0)limit=Math.min(limit,at[1]);
            }
        }
        return limit;
    }
    // Reserve only the missing space. On a tablet the centred page already
    // has wide gutters. The scroll viewport, including its hit area, moves
    // with the content so all switches remain accessible when scrolled.
    void reserveSide(int side,int screenLeft,int screenRight){
        if(settingsPage==null)return;
        FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)settingsPage.getLayoutParams();
        root.getLocationOnScreen(at);
        int l=at[0]+root.getPaddingLeft(),r=at[0]+root.getWidth()-root.getPaddingRight();
        int left=side<0?Math.max(0,screenLeft-side-l):0;
        int right=side>0?Math.max(0,r-screenRight+side):0;
        if(p.leftMargin!=left||p.rightMargin!=right){
            p.leftMargin=left;p.rightMargin=right;settingsPage.setLayoutParams(p);
        }
        int pad=side!=0&&r-l-left-right<dp(334)?dp(8):dp(18);
        if(page.getPaddingLeft()!=pad)page.setPadding(pad,dp(18),pad,dp(32));
    }
    void secure(){
        if(prefs.getBoolean(FloatPet.PROTECT_CHAT,false))
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    void showSettings(boolean settings){
        if(showingSettings!=settings){FloatPet.cancelPress();RoleSpeech.stop();sampleRole=null;}
        showingSettings=settings;
        if(settings&&settingsPage!=null){settingsPage.post(()->settingsPage.scrollTo(0,0));refresh();}
        if(home==null){home=new Journal(this);root.addView(home,new FrameLayout.LayoutParams(-1,-1));}
        settingsPage.setVisibility(settings?View.VISIBLE:View.GONE);home.setVisibility(settings?View.GONE:View.VISIBLE);
        if(settings){home.leaveManagement();home.cancelVoice();home.dismissKeyboard();}else home.refresh();
        secure();root.requestApplyInsets();FloatPet.layoutChanged(this);
    }
    public void onBackPressed(){if(showingSettings)showSettings(false);else if(!home.back())super.onBackPressed();}
    protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);showSettings(i.getBooleanExtra("settings",false));Attachments.share(this,i);
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("settings",showingSettings);home.saveState(b);b.putBoolean("pendingStart",pendingStart);b.putBoolean("continueOverlay",continueOverlay);b.putLong("pendingStop",pendingStop);}
    Button button;
    Switch protectChat;
    SharedPreferences prefs;
    CompanionSettings companion;
    Handler h=new Handler(Looper.getMainLooper());
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    GradientDrawable bg(int color,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;}
    LinearLayout stack(LinearLayout root,int orient){
        LinearLayout l=new LinearLayout(this);l.setOrientation(orient);l.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    LinearLayout card(){
        LinearLayout l=stack(page,LinearLayout.VERTICAL);Glass.put(l,28,1);l.setPadding(dp(18),dp(16),dp(18),dp(16));
        ((LinearLayout.LayoutParams)l.getLayoutParams()).topMargin=dp(14);return l;
    }
    TextView words(LinearLayout root,String s,int size,int col,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(col);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0,dp(3),0,dp(3));t.setLineSpacing(dp(2),1f);root.addView(t);return t;
    }
    Button action(LinearLayout root,String label,boolean primary,View.OnClickListener cb){
        Button v=new Button(this);v.setText(label);v.setAllCaps(false);v.setTextColor(primary?0xffffffff:blue);v.setTextSize(15);
        v.setPadding(dp(6),0,dp(6),0);v.setTypeface(Typeface.DEFAULT_BOLD);v.setOnClickListener(cb);v.setMinWidth(0);v.setMinimumWidth(0);
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed},bg(primary?0xff6759bd:0xffe8e5f9,24));
        d.addState(new int[]{android.R.attr.state_selected},new Glass(v,24,3));
        d.addState(new int[]{},new Glass(v,24,primary?3:4));v.setBackground(d);v.setStateListAnimator(null);
        boolean row=root.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(row?0:-1,dp(48),row?1:0);p.topMargin=dp(10);if(row&&root.getChildCount()>0)p.leftMargin=dp(8);
        root.addView(v,p);return v;
    }
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    public void onCreate(Bundle bundle){
        super.onCreate(bundle);
        prefs=getSharedPreferences("local",0);
        prefs.edit().remove("pair").remove("pet_first").remove("assistant33").apply();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        root=new FrameLayout(this);settingsPage=scroll;Glass.put(root,0,0);
        root.getViewTreeObserver().addOnGlobalLayoutListener(()->FloatPet.layoutChanged(this));
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        root.setOnApplyWindowInsetsListener((v,in)->{
            int top=0,bottom=0,l=0,r=0;
            if(Build.VERSION.SDK_INT>=35){
                Insets bar=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                top=bar.top;bottom=bar.bottom;l=bar.left;r=bar.right;
            }
            int width=v.getWidth()==0?getResources().getDisplayMetrics().widthPixels:v.getWidth();
            int gap=Math.max(dp(4),(width-dp(720))/2);
            v.setPadding(l+gap,top+dp(4),r+gap,bottom+dp(4));return in;
        });
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(18),dp(18),dp(32));scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll);setContentView(root);
        action(page,ui("返回记忆","記憶に戻る"),false,v->showSettings(false));
        Lang.selector(this,page);
        speechControls(card());
        LinearLayout sound=card();
        words(sound,ui("麦克风","マイク"),19,ink,true);
        micInfo=words(sound,"",14,muted,false);
        permission=action(sound,ui("开启麦克风","マイクを許可"),true,v->micSettings());
        language=action(sound,ui("重试离线识别","音声認識を再試行"),false,v->{
            if(LocalVoice.requestRetry()){
                refresh();
                toast(ui("已安排重试。下次按住麦克风再说一次。","次にマイクを長押ししたときに再試行します。"));return;
            }
        });
        LinearLayout status=card();
        words(status,ui("屏幕桌宠","画面のペット"),19,ink,true);
        words(status,ui("开启后在桌面和 Echo 内显示，拖动可换位置。轻碰手心，再碰一次或摸摸头，看看她的回应。按住脚下的麦克风说话，松开发送，上滑取消。录音在本机识别。麦克风变成琥珀色时，轻点恢复语音。","ホーム画面と Echo に表示します。ドラッグで移動、手のひらや頭に触れると反応します。足元のマイクを長押しし、離すと送信、上にスライドでキャンセル。音声認識は端末内で行います。マイクがオレンジになったらタップして再開できます。"),14,muted,false);
        button=action(status,ui("开启悬浮桌宠","ペットを表示"),true,v->{
            if(!v.isEnabled())return;
            v.setEnabled(false);
            v.postDelayed(()->v.setEnabled(true),400);
            if(FloatPet.wanted(this)){
                continueOverlay=pendingStart=false;
                FloatPet.stopPet(this);refresh();return;
            }
            pendingStop=FloatPet.stopRevision(this);
            if(!Settings.canDrawOverlays(this)){
                continueOverlay=true;
                try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){continueOverlay=false;toast(ui("请在系统设置中允许Echo显示在其他应用上层","端末の設定で他のアプリの上に表示することを許可してください。"));}
                return;
            }
            enablePet();
        });
        words(status,ui("开启后会尝试在重启或更新后恢复。小米设备请允许自启动，电池策略选「无限制」。","再起動や更新のあとに表示を再開します。Xiaomi では自動起動を許可し、バッテリー設定で「制限なし」を選んでください。"),13,muted,false);
        homeGuide=action(status,ui("开启桌面图标互动","アイコン遊びをオン"),false,v->{
            if(HomeGuide.connected()){HomeGuide.disable();homeGuide.setText(ui("开启桌面图标互动","アイコン遊びをオン"));return;}
            new AlertDialog.Builder(this).setTitle(ui("让桌宠自己去找图标？","アイコンを探しに行かせますか？"))
                .setMessage(ui("需要你在系统无障碍设置中开启「Echo 桌面图标互动」。这项授权允许检查窗口内容。Echo 只在悬浮桌宠开启时匹配小米桌面上可见的图标名称和位置。\n\n在本机即时处理，不截图、不保存或上传图标信息，也不会点击、启动应用。可随时在这里关闭。","ユーザー補助で「Echo 桌面图标互动」を有効にしてください。画面内の情報にアクセスできる権限です。Echo はペットの表示中のみ、Xiaomi ホームで見えるアイコンの名前と位置を照合します。\n\n処理は端末内で行い、撮影・保存・送信はしません。タップやアプリの起動も行いません。いつでもここでオフにできます。"))
                .setNegativeButton(ui("取消","キャンセル"),null).setPositiveButton(ui("去系统设置","端末の設定へ"),(d,which)->{
                    try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
                    catch(RuntimeException e){toast(ui("请在系统设置中搜索「无障碍」，找到 Echo 桌面图标互动。","ユーザー補助で「Echo 桌面图标互动」を探してください。"));}
                }).show();
        });
        words(status,ui("在小米桌面，她偶尔会找图标玩。回来后可以问「带回来什么了？」说「别再碰图标」暂停自主探索，或说「恢复图标互动」。","Xiaomi ホームで時々アイコンと遊びます。ここでいつでもオフにできます。"),13,muted,false);
        action(status,ui("系统应用设置","アプリのシステム設定"),false,v->deviceSettings());
        protectChat=new Switch(this);
        protectChat.setText(ui("记忆和气泡防截屏","記憶と吹き出しの画面保護"));protectChat.setTextColor(ink);protectChat.setTextSize(16);
        protectChat.setMinHeight(dp(48));protectChat.setSwitchPadding(dp(12));
        protectChat.setChecked(prefs.getBoolean(FloatPet.PROTECT_CHAT,false));
        status.addView(protectChat,new LinearLayout.LayoutParams(-1,-2));
        TextView captureHint=words(status,captureDescription(protectChat.isChecked()),14,muted,false);
        protectChat.setOnCheckedChangeListener((v,checked)->{
            prefs.edit().putBoolean(FloatPet.PROTECT_CHAT,checked).apply();
            captureHint.setText(captureDescription(checked));secure();
        });
        companion=new CompanionSettings(this);
        LinearLayout memory=card();
        Switch remember=new Switch(this);remember.setText(ui("记住我的称呼和喜好","呼び方や好みを覚える"));remember.setTextColor(ink);remember.setTextSize(16);
        remember.setChecked(prefs.getBoolean(Recall.AUTO,true));remember.setMinHeight(dp(46));
        remember.setOnCheckedChangeListener((v,enabled)->prefs.edit().putBoolean(Recall.AUTO,enabled).apply());
        memory.addView(remember,new LinearLayout.LayoutParams(-1,-2));
        words(memory,ui("从简短的自我介绍和喜好里记住你。保存在这台设备上。关掉后仍可说「记住……」，旧记忆也会保留。","自己紹介や好みをこの端末に記憶します。オフでも「覚えて、…」で追加できます。以前の記憶は残ります。"),14,muted,false);

        words(page,Community.enabled()?ui("对话和附件加密存在本机。联网回复会用到近期对话和相关历史、记忆、文件文字摘录。输入「仅保存」加正文，内容只留在本机。","会話と添付は端末内で暗号化します。オンラインの返事には最近の会話や関連する履歴・記憶・ファイルの抜粋を使います。「保存のみ」に続けて入力すると端末にだけ残せます。"):
            ui("当前为离线版。对话和附件在本机加密保存，未连接云端模型。","オフライン版です。会話と添付ファイルは端末内に暗号化して保存し、クラウドには接続しません。"),13,muted,false);
        showSettings(bundle==null?getIntent().getBooleanExtra("settings",false):bundle.getBoolean("settings"));
        root.setOnDragListener((v,e)->Attachments.drag(this,e));
        if(bundle!=null){home.restoreState(bundle);pendingStart=bundle.getBoolean("pendingStart");continueOverlay=bundle.getBoolean("continueOverlay");pendingStop=bundle.getLong("pendingStop");}
        else Attachments.share(this,getIntent());
        refresh();
    }
    String captureDescription(boolean enabled){
        return enabled?ui("打开记忆或显示回复时限制截屏和录屏。","記憶や返事の表示中はスクリーンショットと録画を制限します。"):ui("录屏或共享屏幕时，请留意记忆和回复内容。","録画や画面共有の際は、記憶や返事の映り込みにご注意ください。");
    }
    boolean allowed(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    void askVoice(){
        prefs.edit().putBoolean("micAsked35",true).apply();
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},14);
    }
    void enablePet(){
        pendingStart=true;
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!prefs.getBoolean("asked",false)){
            prefs.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},13);return;
        }
        begin();
    }
    void begin(){
        if(!pendingStart||pendingStop!=FloatPet.stopRevision(this)){pendingStart=false;return;}
        if(!allowed()&&!prefs.getBoolean("micAsked35",false)){askVoice();return;}
        startPet(true);
    }
    void startPet(boolean explicit){
        if(explicit){
            if(!pendingStart)return;
            pendingStart=false;
            if(pendingStop!=FloatPet.stopRevision(this))return;
        }else if(!FloatPet.wanted(this))return;
        if(!Settings.canDrawOverlays(this))return;
        // Commit the user's choice here, never in a delayed service callback.
        if(explicit)prefs.edit().putBoolean(FloatPet.KEEP,true).apply();
        try{startForegroundService(new Intent(this,FloatPet.class).setAction(FloatPet.REQUEST));}
        catch(Exception e){
            if(explicit)prefs.edit().putBoolean(FloatPet.KEEP,false).apply();
            toast(ui("启动失败，请检查悬浮窗权限","起動できません。他のアプリの上に表示する権限を確認してください。"));
        }
        refresh();
    }
    public void onRequestPermissionsResult(int id,String[] p,int[] grant){
        super.onRequestPermissionsResult(id,p,grant);
        if(id==13)begin();
        if(id==14){
            if(pendingStart)startPet(true);
            else if(allowed()&&FloatPet.wanted(this)&&!FloatPet.microphone)startPet(false);
            pendingStart=false;refresh();
            if(!allowed())toast(ui("麦克风未获授权。点击「开启麦克风」可再试。","マイクの使用が許可されていません。もう一度お試しください。"));
        }
        if(id==74){if(grant.length>0&&grant[0]==PackageManager.PERMISSION_GRANTED)toast(ui("已允许通知，请再说一遍提醒。","通知が許可されました。もう一度リマインダーを伝えてください。"));else toast(ui("还没有通知权限，提醒未设置。","通知が許可されていないため登録できません。"));}
    }
    protected void onActivityResult(int id,int result,Intent data){
        super.onActivityResult(id,result,data);
        if(id==Attachments.PICK&&result==RESULT_OK)Attachments.receive(this,Attachments.items(data),null);
    }
    void refresh(){
        if(readReply!=null)refreshVoice();
        homeGuide.setText(HomeGuide.connected()?ui("关闭桌面图标互动","アイコン遊びをオフ"):ui("开启桌面图标互动","アイコン遊びをオン"));
        boolean wanted=FloatPet.wanted(this),started=wanted&&FloatPet.on;
        button.setText(wanted?ui("收起悬浮桌宠","ペットを隠す"):Settings.canDrawOverlays(this)?ui("开启悬浮桌宠","ペットを表示"):ui("允许显示在其他应用上层","他のアプリの上に表示"));
        boolean ok=allowed();
        permission.setText(!ok?ui("开启麦克风","マイクを許可"):started&&!FloatPet.microphone?ui("恢复桌宠语音","音声入力を再開"):ui("麦克风已允许 · 管理权限","許可済み · 権限を管理"));
        boolean bilingual=VoicePack.installed(VoicePack.root(this));
        language.setEnabled(LocalVoice.safeMode);
        language.setVisibility(LocalVoice.safeMode?View.VISIBLE:View.GONE);
        micInfo.setText(!ok?ui("允许麦克风后，按住桌宠脚下或输入框右侧的麦克风说话。普通话可在本机识别。","許可後、足元か入力欄のマイクを長押ししてください。音声入力は中国語に対応します。日本語はキーボードで入力してください。"):
            (started&&FloatPet.needsWindow()?ui("已允许。点桌宠麦克风，在小窗里按住说话。","許可済み。足元のマイクをタップし、小窓で長押ししてください。"):
            started&&!FloatPet.microphone?ui("已允许。点下方恢复桌宠语音。","許可済み。下のボタンから再開できます。"):ui("已允许 · ","許可済み · "))+VoicePack.modeDescription(this,bilingual));
        if(companion!=null)companion.refresh();
    }
    final Runnable tick=new Runnable(){public void run(){
        if(showingSettings)refresh();
        h.postDelayed(this,1100);
    }};
    protected void onStart(){super.onStart();FloatPet.reading(this,true);}
    protected void onStop(){FloatPet.reading(this,false);super.onStop();}
    protected void onResume(){
        super.onResume();resumed=true;secure();
        h.post(tick);FileText.warm(PetMind.get(this));
        if(continueOverlay){
            continueOverlay=false;if(pendingStop==FloatPet.stopRevision(this)&&Settings.canDrawOverlays(this))enablePet();
        }else if(FloatPet.wanted(this)&&Settings.canDrawOverlays(this)&&(!FloatPet.on||allowed()&&!FloatPet.microphone))startPet(false);
        home.refresh();
    }
    protected void onDestroy(){super.onDestroy();}
    protected void onPause(){
        RoleSpeech.stop();
        resumed=false;
        if(home!=null)home.cancelVoice();h.removeCallbacks(tick);super.onPause();
    }
}
