package io.github.hughsspec.echo;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static android.view.WindowManager.LayoutParams.*;

public class FloatPet extends Service implements Pocket.Host, PressVoice.Host, SharedPreferences.OnSharedPreferenceChangeListener {
    static final String PROTECT_CHAT="protect_chat";
    static volatile boolean on,microphone;
    static final String KEEP="keep_pet36",RESTORE=BuildConfig.APPLICATION_ID+".RESTORE";
    static final String REQUEST=BuildConfig.APPLICATION_ID+".REQUEST",STOP_REV="pet_stop_revision";
    static boolean wanted(Context c){return c.getSharedPreferences("local",0).getBoolean(KEEP,false);}
    static long stopRevision(Context c){return c.getSharedPreferences("local",0).getLong(STOP_REV,0);}
    static void closeOverlay(Context c){
        RoleSpeech.stop();
        c.getSharedPreferences("local",0).edit().putBoolean(KEEP,false).putLong(STOP_REV,stopRevision(c)+1).commit();
        if(active!=null)active.visibility(false);
        Main page=reader.get();
        if(page!=null)page.refresh();
    }
    static void stopPet(Context c){
        closeOverlay(c);
        c.stopService(new Intent(c,FloatPet.class));
    }
    static void restore(Context c){
        if(!wanted(c)||on||!Settings.canDrawOverlays(c))return;
        try{c.startForegroundService(new Intent(c,FloatPet.class).setAction(RESTORE));}
        catch(RuntimeException e){Reminders.notify(c,42,Lang.ja(c)?"タップして「記憶」を開き、ペットを再表示します。":"点此打开记忆，恢复桌宠。");}
    }
    private static FloatPet active;
    static boolean attached(Play play){return active!=null&&active.mind.play==play;}
    static boolean displays(Play p,Motive.Pastime item,long now){
        return attached(p)&&active.displays(item,now);
    }
    boolean displays(Motive.Pastime item,long now){
        if(hidden||sprite==null||item==null||sprite.striding||sprite.dizzy||sprite.leaving)return false;
        return item.pose!=0?sprite.mode==item.pose:sprite.performing(now)&&item.action.equals(sprite.performance);
    }
    static void endVisit(){
        FloatPet s=active;
        if(s==null)return;
        if(s.mind!=null&&s.mind.play!=null){
            Play p=s.mind.play;p.cancelGoal();
            if(p.trips.recalls(s.sprite.role,p.context,SystemClock.elapsedRealtime())){p.context=p.why="";p.remember=0;}
            p.trips.reset();
        }
        s.walk.stop(true);
    }
    final DeskWalk walk=new DeskWalk(this);
    final EdgeDock edge=new EdgeDock(this);
    final TouchFeel feel=new TouchFeel();
    String touchPrompt="";
    void dismissPrompt(){
        if(!touchPrompt.isEmpty()&&bubble!=null&&touchPrompt.contentEquals(bubble.getText()))clear();
        touchPrompt="";
    }
    void interruptStory(){feel.interrupt();dismissPrompt();}
    boolean canPlayByTouch(long now){
        return !hidden&&!own&&!mind.busy&&!mind.testing&&!mind.play.priority(now)&&!walk.running()
            &&!voice.working()&&!ChatPortrait.fixed(this)&&sprite.settled()&&wall==0;
    }
    long awaySince,noticedAt,returnAt;
    boolean wokeOnPress;
    boolean hushed(){return Presence.quiet(mind,System.currentTimeMillis());}
    void greetReturn(long now){
        if(returnAt==0||now<returnAt)return;
        if(now-returnAt>6000||hushed()||ChatPortrait.fixed(this)){returnAt=0;return;}
        if(!mind.busy&&!mind.testing&&!own&&!touch.held&&!voice.working()&&!walk.running()&&sprite.settled()&&
            !sprite.performing(now)&&!mind.play.priority(now)&&bubble.getVisibility()!=View.VISIBLE){
            sprite.welcomeSide=QuietAttention.inward(this,-1);
            if(sprite.cue("welcome")){noticedAt=now;returnAt=0;walk.next=Math.max(walk.next,now+14000);}
        }
    }
    int offsetX,offsetY;
    static final String ARM=BuildConfig.APPLICATION_ID+".ARM";
    boolean foregroundOnly,gatePress,amber;
    float gateX,gateY;
    static boolean needsWindow(){return active!=null&&active.foregroundOnly;}
    static void returnToPet(String words,boolean restored){
        FloatPet s=active;
        if(s==null||s.hidden||!s.unlocked())return;
        if(words!=null)s.submit(words);
        else if(restored&&s.available())s.hint(Lang.ja(s)?"マイクの長押しで録音、離すと送信。日本語は文字入力のみ。":"可以说话了。按住麦克风，松开发送。");
    }
    boolean needsGate(){return !microphone||foregroundOnly||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED;}
    public void captureProblem(String explanation){
        foregroundOnly=true;light(false);
        hint(Lang.ja(this)?"録音できません。マイクをタップして小窓で話してください。":"桌面没录到声音。点一下麦克风，在小窗里说话。");
    }
    public void voiceUnavailable(){if(!hidden&&unlocked())openGate();}
    final Runnable fallback=()->{
        if(!this.hidden&&unlocked()&&needsGate())hint(Lang.ja(this)?"小窓が開かない場合は Echo の通知をタップしてください。":"如果小窗没打开，请点 Echo 通知，或在 App 输入框右侧长按说话。");
    };
    void openGate(){
        if(hidden||!unlocked()||!wanted(this)||mind.busy||mind.testing)return;
        h.removeCallbacks(fallback);
        try{
            startActivity(VoiceGate.intent(this));
            h.postDelayed(fallback,1600);
        }catch(RuntimeException e){fallback.run();}
    }
    boolean gateTouch(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            gatePress=!voice.working()&&needsGate();
            if(gatePress){gateX=event.getRawX();gateY=event.getRawY();light(false);}
        }
        if(!gatePress)return false;
        if(action==MotionEvent.ACTION_CANCEL||event.getPointerCount()!=1||Math.hypot(event.getRawX()-gateX,event.getRawY()-gateY)>dp(36)){
            gatePress=false;return true;
        }
        if(action==MotionEvent.ACTION_UP){gatePress=false;openGate();}
        return true;
    }
    // Register each started Main once. A repeated onStart must not leave
    // Play in reading mode after the last activity stops. VoiceGate is
    // singleTask and may overlap Main while permissions are being handled.
    private static final java.util.ArrayList<java.lang.ref.WeakReference<Main>> readers=new java.util.ArrayList<>();
    private static volatile java.lang.ref.WeakReference<Main> reader=new java.lang.ref.WeakReference<>(null);
    private static volatile boolean voicePage;
    static boolean pageVisible(){
        Main page=reader.get();
        return voicePage||page!=null&&!page.isDestroyed();
    }
    static Sprite speaker(int role){
        FloatPet f=active;
        if(f==null||!on||f.hidden||f.sprite==null||f.sprite.role==null||f.sprite.role.id!=role
            ||f.touch.held||f.voice.working()||ChatPortrait.fixed(f))return null;
        return f.sprite;
    }
    static void speechChanged(){
        FloatPet f=active;
        if(f!=null&&f.mic!=null)f.mic.speech(RoleSpeech.live());
        for(java.lang.ref.WeakReference<Main> ref:readers){
            Main page=ref.get();
            if(page!=null&&!page.isDestroyed())page.speechChanged();
        }
    }
    static boolean recording(){return active!=null&&active.voice!=null&&active.voice.working();}
    static void cancelPress(){
        FloatPet s=active;
        if(s==null)return;
        s.interruptStory();
        s.gatePress=false;
        s.h.removeCallbacks(s.fallback);
        if(s.voice.working()){s.voice.abort(null);s.clear();}
    }
    static void reading(Main page,boolean open){
        Main before=reader.get();
        boolean started=false;
        for(int i=readers.size()-1;i>=0;i--){
            Main item=readers.get(i).get();
            if(item==null||item.isDestroyed()||item==page&&!open)readers.remove(i);
            else if(item==page)started=true;
        }
        if(open&&!started&&!page.isDestroyed())readers.add(new java.lang.ref.WeakReference<>(page));
        reader=readers.isEmpty()?new java.lang.ref.WeakReference<>(null):readers.get(readers.size()-1);
        if(before!=reader.get())pageChanged(reader.get()!=null);
        if(open)page.speechChanged();
        if(active!=null)active.fitPage();
    }
    static void layoutChanged(Main page){
        if(reader.get()==page&&active!=null)active.fitPage();
    }
    static void page(boolean open){
        if(open==voicePage)return;
        voicePage=open;
        pageChanged(open);
    }
    private static void pageChanged(boolean open){
        FloatPet s=active;
        if(s==null)return;
        if(open){s.walk.stop(true);s.touch.cancel();cancelPress();}
        boolean asleep=s.hidden;
        s.visibility(s.unlocked()&&wanted(s));
        if(asleep&&!s.hidden)s.wakeTimer();
    }
    SharedPreferences prefs;
    PetMind mind;
    WindowManager wm;
    // Flip5 cover-only build. Never attach the pet to HDMI or a virtual display.
    private Context coverWindows;
    private int coverWidth;
    private WindowManager petWindows(){
        if(Build.VERSION.SDK_INT>=31 && "SM-F731U".equals(Build.MODEL)){
            android.hardware.display.DisplayManager dm=getSystemService(android.hardware.display.DisplayManager.class);
            Display cover=dm.getDisplay(1);
            if(cover!=null){
                Point size=new Point();
                cover.getRealSize(size);
                Display.Mode mode=cover.getMode();
                if((mode.getPhysicalWidth()==748 && mode.getPhysicalHeight()==720)
                    ||(size.x==748 && size.y==720)||(size.x==720 && size.y==748)){
                    coverWindows=createWindowContext(cover,TYPE_APPLICATION_OVERLAY,null);
                    WindowManager windows=coverWindows.getSystemService(WindowManager.class);
                    coverWidth=windows.getCurrentWindowMetrics().getBounds().width();
                    return windows;
                }
            }
        }
        return getSystemService(WindowManager.class);
    }
    @Override public android.content.res.Resources getResources(){
        return coverWindows==null?super.getResources():coverWindows.getResources();
    }
    private float pageScale(Main page){
        if(coverWindows==null || page==null || page.root==null || page.root.getWidth()<1)return 1;
        return page.root.getWidth()/(float)width;
    }
    private int coverUnit(int original) {
        return coverWindows==null?dp(original):Math.round(original*coverWidth/770f);
    }
    WindowManager.LayoutParams pos,button,caption;
    FrameLayout body;
    Sprite sprite;
    ChatPortrait photo;
    MicPill mic;
    ReplyBubble bubble;
    Pocket touch;
    PressVoice voice;
    private final Object microphoneTurn=new Object();
    final Handler h=new Handler(Looper.getMainLooper());
    int width,height,wall;
    boolean own,hidden,journalTurn;
    private boolean screenOff,preloadOnWake;
    private int wakeRetries;
    int seenReply,deferredPose=-1;
    // 0 not started, 1 already presented, -1 interrupted by a higher priority gesture.
    private int readingTurn;
    long quiet,check,inspect,nextTouch,waitUntil,lastEvent,poseBy;
    final Runnable beg=()->{
        if(hidden||hushed()||wall==0||!sprite.role.allowed[Roles.EAT]||Roles.fed(this)||mind.busy||voice.working()||bubble.getVisibility()==View.VISIBLE)return;
        long now=System.currentTimeMillis();
        if(prefs.getLong("noRice36",0)>now||now-prefs.getLong("beg36",0)<600000)return;
        prefs.edit().putLong("beg36",now).apply();hint(touchLine(feel.begLine(sprite.role)));
    };
    int idle;
    String rest=""; // Visible truncation suffix only. Never retain or replay the omitted text.
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    public IBinder onBind(Intent i){return null;}
    private void wakeTimer(){
        h.removeCallbacks(tick);
        if(active==this&&on&&wanted(this)&&!screenOff)h.post(tick);
    }
    final BroadcastReceiver screen=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){
            screenOff=Intent.ACTION_SCREEN_OFF.equals(i.getAction());
            if(screenOff){wakeRetries=0;visibility(false);}
            else{
                // On some devices the keyguard and power services trail the
                // broadcast. Bound retries, then wait for USER_PRESENT.
                wakeRetries=2;wakeTimer();
            }
        }
    };
    public void onCreate(){
        super.onCreate();prefs=getSharedPreferences("local",0);mind=PetMind.get(this);
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_USER_PRESENT);registerReceiver(screen,filter);
    }
    Notification notification(){
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("float",Lang.ja(this)?"画面上のペット":"悬浮桌宠",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,10,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
        if(!microphone)open=PendingIntent.getActivity(this,12,VoiceGate.intent(this),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,11,new Intent(this,FloatPet.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"float").setSmallIcon(R.drawable.status).setContentTitle("Echo")
            .setContentText(Lang.ja(this)?(microphone?"ここにいるよ。タップで「記憶」を開く":"タップで音声入力を再開")
                :!microphone?"点一下恢复桌宠语音":"我在。点此打开记忆")
            .setContentIntent(open).setOngoing(true).setShowWhen(false).setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_SECRET).addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,R.drawable.status),Lang.ja(this)?"ペットを隠す":"收起桌宠",stop).build()).build();
    }
    void foreground(boolean manual){
        microphone=(manual||pageVisible()||Build.VERSION.SDK_INT<30)&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;
        Notification n=notification();
        if(Build.VERSION.SDK_INT<29){startForeground(7,n);return;}
        int kind=Build.VERSION.SDK_INT>=34?ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE:0;
        if(Build.VERSION.SDK_INT>=30&&microphone){
            try{startForeground(7,n,kind|ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);return;}
            catch(RuntimeException e){microphone=false;n=notification();}
        }
        startForeground(7,n,kind);
    }
    public int onStartCommand(Intent i,int f,int id){
        boolean recover=i==null||RESTORE.equals(i.getAction());
        boolean requested=i!=null&&REQUEST.equals(i.getAction());
        if(i!=null&&"stop".equals(i.getAction())){
            closeOverlay(this);stopSelf();return START_NOT_STICKY;
        }
        if(i!=null&&ARM.equals(i.getAction())){
            ResultReceiver result=i.getParcelableExtra("result");
            if(!wanted(this)||!Settings.canDrawOverlays(this)||!on||body==null){
                if(result!=null)result.send(0,null);
                if(!on)stopSelf();
                return on?START_STICKY:START_NOT_STICKY;
            }
            try{foreground(true);}catch(RuntimeException denied){microphone=false;}
            light(false);
            if(result!=null)result.send(microphone?1:0,null);
            return START_STICKY;
        }
        if((recover||requested)&&!wanted(this)){stopSelf();return START_NOT_STICKY;}
        if(!Settings.canDrawOverlays(this)){closeOverlay(this);stopSelf();return START_NOT_STICKY;}
        if(recover&&on)return START_STICKY;
        try{
            foreground(!recover);
            if(body==null){
                wm=petWindows();
                createViews();
                active=this;fitPage();visibility(unlocked());
                wm.addView(body,pos);wm.addView(mic,button);wm.addView(bubble,caption);
                // A new window cannot replay a scene from a previous session.
                seenReply=mind.replySerial;mind.play.pending="";
                on=true;mind.watch(observer);prefs.registerOnSharedPreferenceChangeListener(this);
            }
            if(!recover&&microphone)foregroundOnly=false;
            if(!voice.working())light(false);
            if(!recover&&!requested)prefs.edit().putBoolean(KEEP,true).apply();
            if(!recover&&hidden)visibility(unlocked());
            if(!hidden)wakeTimer();
            return START_STICKY;
        }catch(RuntimeException e){if(requested)closeOverlay(this);stopSelf();return START_NOT_STICKY;}
    }
    WindowManager.LayoutParams window(int w,int h){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(w,h,TYPE_APPLICATION_OVERLAY,FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.windowAnimations=0;
        if(coverWindows!=null && Build.VERSION.SDK_INT>=28){
            // A non-focusable overlay with ALT_FOCUSABLE_IM sits below the keyboard.
            p.flags|=FLAG_ALT_FOCUSABLE_IM;
            p.layoutInDisplayCutoutMode=LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER;
            p.setTitle("EchoCover");
        }
        return p;
    }
    void createViews(){
        body=new FrameLayout(this);
        if(coverWindows!=null && Build.VERSION.SDK_INT>=29){
            // Limit the gesture exception to the small draggable sprite window.
            body.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(r>l&&b>t)v.setSystemGestureExclusionRects(
                    java.util.Collections.singletonList(new Rect(0,0,r-l,b-t)));
            });
        }
        body.setOnDragListener((v,e)->{
            if(e.getAction()==DragEvent.ACTION_DRAG_STARTED)return !hidden&&e.getClipDescription()!=null;
            if(e.getAction()==DragEvent.ACTION_DROP&&!hidden&&unlocked())Attachments.dropPet(this,e);
            return true;
        });
        sprite=new Sprite(this);sprite.large=true;photo=new ChatPortrait(this,18);
        body.addView(sprite,new FrameLayout.LayoutParams(-1,-1));
        body.addView(photo,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        touch=new Pocket(this,Math.max(dp(9),ViewConfiguration.get(this).getScaledTouchSlop()));
        body.setOnTouchListener((v,e)->{
            boolean down=e.getActionMasked()==MotionEvent.ACTION_DOWN;
            if(down&&voice!=null&&voice.down){voice.abort(Lang.ja(this)?"キャンセルしました":"已取消");return true;}
            boolean handled=touch.onTouch(v,e); // hit-test against the frame under the finger
            if(down&&touch.held){
                if(RoleSpeech.live())RoleSpeech.stop();
                if(mind.busy&&readingTurn!=0)readingTurn=-1;
                long now=SystemClock.elapsedRealtime();returnAt=0;
                wokeOnPress=sprite.still.resting();
                walk.interrupt();mind.play.pause(now);
                pressCenter=pos.x+pos.width/2;pressY=pos.y;pressWall=wall;
                if(wokeOnPress||!sprite.performing(now))sprite.stopScene();
                if(wokeOnPress)sprite.cue("wake");
                else if(sprite.mode==0&&touch.hit==11)sprite.cue("blink");
            }
            return handled;
        });
        mic=new MicPill(this);light(false);mic.speech(RoleSpeech.live());
        voice=new PressVoice(this,new LocalVoice(this),getResources().getDisplayMetrics().density);
        mic.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                if(RoleSpeech.live()&&(mind.busy||mind.testing||needsGate())){
                    gatePress=false;RoleSpeech.stop();return true;
                }
                if(mind.busy||mind.testing||needsGate())RoleSpeech.stop();
                Main page=reader.get();
                if(voicePage||page!=null&&page.home!=null&&page.home.voice.working())return true;
                if(touch.held){touch.cancel();return true;}
                if(mind.busy||mind.testing){hint(Lang.ja(this)?"ちょっと待ってね。今、返事を書いてるよ。":"等我回完这一句。");return true;}
                if(!voice.working()){returnAt=0;walk.interrupt();}
            }
            if(gateTouch(e))return true;
            boolean handled=voice.onTouch(v,e);
            boolean warning=mic.warning;
            mic.finger(voice.down,voice.y-e.getRawY());
            if(voice.down&&warning!=mic.warning){
                if(mic.warning)hint(Lang.ja(this)?"さらに上でキャンセル、離すと送信":"继续上滑取消，松手会发送");
                else if(mic.recording)hint(Lang.ja(this)?"録音中。離して送信 · 上にスワイプでキャンセル":"在听，松开发送 · 上滑取消");
                else if(mic.opening)hint(Lang.ja(this)?"マイクを起動中…":"正在打开麦克风…");
                else clear();
            }
            return handled;
        });
        bubble=new ReplyBubble(this);
        int micSide=coverWindows==null?dp(48):coverUnit(70);
        pos=window(dp(82),dp(156));button=window(micSide,micSide);caption=window(WRAP_CONTENT,WRAP_CONTENT);
        caption.flags|=FLAG_NOT_TOUCHABLE;secure();
        resize();pos.x=prefs.getInt("x",width-pos.width-dp(24));pos.y=prefs.getInt("y",height/3);
        wall=prefs.getInt("wall36",0);skin();quiet=SystemClock.elapsedRealtime()+40000;waitUntil=quiet;
    }
    void secure(){if(prefs.getBoolean(PROTECT_CHAT,false))caption.flags|=FLAG_SECURE;else caption.flags&=~FLAG_SECURE;}
    void resize(){
        width=getResources().getDisplayMetrics().widthPixels;height=getResources().getDisplayMetrics().heightPixels;
        if(Build.VERSION.SDK_INT>=30){
            WindowMetrics m=wm.getCurrentWindowMetrics();
            Insets in=m.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            offsetX=in.left;offsetY=in.top;
            width=m.getBounds().width()-in.left-in.right;height=m.getBounds().height()-in.top-in.bottom;
            if(coverWindows!=null){
                coverWidth=m.getBounds().width();
                button.width=button.height=coverUnit(70);
                // Keep Palm's bottom tabs available to the user.
                height-=Math.round(coverWidth*0.12f);
            }
        }else height-=dp(48);
        bubble.fit(this);
    }
    void skin(){
        walk.stop(true);
        boolean anchor=sprite.role!=Roles.current(this)&&body.getWidth()>0&&wall==0;
        int center=pos.x+pos.width/2;
        if(sprite.role!=Roles.current(this)){
            if(!mind.entrance.switching)discardReply();
            else deferredPose=-1;
            interruptStory();feel.reset();mind.conversation.reset();returnAt=0;clear();
        }
        preloadOnWake=hidden||!unlocked();
        if(!preloadOnWake)Cels.warm(this);
        idle=0;
        photo.load();sprite.refreshSkin();boolean fixed=ChatPortrait.fixed(this);
        sprite.setVisibility(fixed?View.GONE:View.VISIBLE);
        pos.width=coverUnit(fixed?92:Math.min(156,Math.max(72,sprite.role.sheet.optInt("width",100))));pos.height=coverUnit(fixed?100:156);
        if(wall!=0)pos.x=wall<0?0:width-pos.width;
        else if(anchor)pos.x=center-pos.width/2;
        sprite.wall(wall);
        naturalWidth=pos.width;naturalHeight=pos.height;
        edge.reset();
        fitPage();
        place();
        if(anchor&&rail==0)prefs.edit().putInt("x",pos.x).apply();
    }
    void update(View v,WindowManager.LayoutParams p){
        if(v.isAttachedToWindow())try{wm.updateViewLayout(v,p);}catch(RuntimeException ex){stopSelf();}
    }
    // Keep the same overlay alive in Echo. Reserve the real composer and IME
    // area without saving a temporary upward displacement as a user drag.
    int sheetBottom,freeY=-1,freeCenter=-1,naturalWidth,naturalHeight;
    // Signed width of an outside lane reserved beside the settings list.
    // Only a completed drag can change sides or replace the desktop anchor.
    int rail,pressCenter,pressY,pressWall;
    int room(){return sheetBottom<=0?height:Math.min(height,sheetBottom);}
    void fitPage(){
        if(pos==null||naturalHeight<=0)return;
        Main page=reader.get();
        int next=page==null?0:page.petBottom();
        float units=pageScale(page);
        if(next>0)next=Math.max(1,Math.round(next/units)-offsetY);
        int center=freeCenter>=0?freeCenter:pos.x+pos.width/2;
        int side=0;
        if(page!=null&&(page.showingSettings||coverWindows!=null)&&!hidden){
            int size=Math.max(dp(80),Math.min(dp(232),width*26/100));
            side=wall<0||wall==0&&center<width/2?-size:size;
        }
        if(page!=null)page.reserveSide(page.showingSettings?Math.round(side*units):0,
            Math.round(offsetX*units),Math.round((offsetX+width)*units));
        int previous=sheetBottom;
        sheetBottom=next;
        int targetHeight=edge.heightFor(side);
        if(coverWindows!=null){
            // On the cover the keyboard can leave just one line above Echo's
            // composer. Its own voice button remains accessible while typing.
            int space=room()-coverUnit(5);
            boolean compact=page!=null&&next>0&&space<targetHeight+button.height+dp(4);
            if(compact)targetHeight=Math.max(1,Math.min(space,targetHeight));
            body.setVisibility(hidden||targetHeight<coverUnit(36)?View.GONE:View.VISIBLE);
            mic.setVisibility(hidden||compact?View.GONE:View.VISIBLE);
        }
        int targetWidth=Math.max(1,Math.round((float)naturalWidth*targetHeight/naturalHeight));
        if(previous==next&&rail==side&&pos.height==targetHeight&&pos.width==targetWidth)return;
        // A settings lane may be active before the first measured bottom.
        // Capture the desktop anchor before either constraint moves the pet.
        boolean constrained=next>0||side!=0;
        if(freeY<0&&constrained)freeY=pos.y;
        if(freeCenter<0&&constrained)freeCenter=center;
        if(freeY>=0)pos.y=freeY;
        if(!constrained)freeY=freeCenter=-1;
        rail=side;
        pos.width=targetWidth;
        pos.height=targetHeight;
        pos.x=wall<0?0:wall>0?width-pos.width:center-pos.width/2;
        if(rail!=0&&wall==0)pos.x=(rail<0?0:width-rail)+(Math.abs(rail)-pos.width)/2;
        bubble.fit(this);
        place();
    }
    void releaseSide(){
        Main page=reader.get();
        if(page!=null)page.reserveSide(0,0,0);
    }
    void place(){
        pos.x=Math.max(0,Math.min(width-pos.width,pos.x));pos.y=Math.max(0,Math.min(room()-pos.height-button.height-dp(12),pos.y));
        button.x=pos.x+(pos.width-button.width)/2+wall*dp(8);button.y=pos.y+pos.height+dp(4);
        button.x=DeskWalk.clamp(button.x,width-button.width);
        update(body,pos);update(mic,button);
        if(bubble.getVisibility()==View.VISIBLE)locate();
    }
    int textLines(){
        int usable=room()-pos.height-button.height-dp(48);
        if(rail!=0){
            int below=room()-button.y-button.height;
            usable=Math.max(pos.y,below)-bubble.getPaddingTop()-bubble.getPaddingBottom()-dp(9);
        }
        return Math.max(rail==0?2:1,Math.min(rail==0?3:6,usable/Math.max(1,bubble.getLineHeight())));
    }
    void measureBubble(int lines,int limit){
        if(bubble.getMaxLines()!=lines)bubble.setMaxLines(lines);
        bubble.measure(View.MeasureSpec.makeMeasureSpec(limit,View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
    }
    void locate(){
        int height=room();
        caption.width=WRAP_CONTENT;
        measureBubble(textLines(),width);
        int bw=bubble.getMeasuredWidth(),bh=bubble.getMeasuredHeight();
        caption.x=Math.max(dp(4),Math.min(width-bw-dp(4),pos.x+(pos.width-bw)/2));
        caption.y=pos.y-bh-dp(4);
        if(rail!=0){
            caption.x=(rail<0?0:width-rail)+(Math.abs(rail)-bw)/2;
            int below=button.y+button.height+dp(4);
            if(caption.y<dp(4)&&height-below>pos.y)caption.y=below;
            caption.y=Math.max(0,Math.min(height-bh,caption.y));
        }else if(wall!=0&&width>=pos.width+bw+dp(12)){
            caption.x=wall<0?pos.width+dp(2):width-pos.width-bw-dp(2);
            caption.y=Math.max(dp(4),Math.min(height-bh-dp(4),pos.y+dp(26)-bh/2));
        }else if(caption.y<0){
            caption.y=Math.min(height-bh-dp(4),button.y+button.height+dp(6));
            if(caption.y<button.y+button.height){
                // The keyboard can leave no vertical gap. Use the larger free
                // side of both touch targets and constrain the actual window.
                int left=Math.min(pos.x,button.x);
                int right=width-Math.max(pos.x+pos.width,button.x+button.width);
                int gap=dp(3),limit=Math.max(1,Math.max(left,right)-2*gap);
                if(bw>limit){
                    int usable=height-2*gap-bubble.getPaddingTop()-bubble.getPaddingBottom();
                    int lines=Math.max(1,Math.min(voice.down?6:3,usable/Math.max(1,bubble.getLineHeight())));
                    measureBubble(lines,limit);
                    caption.width=bw=bubble.getMeasuredWidth();bh=bubble.getMeasuredHeight();
                }
                caption.x=left>right?gap:width-bw-gap;
                caption.y=Math.max(0,Math.min(pos.y,height-bh));
            }
        }
        update(bubble,caption);
    }
    public void onSharedPreferenceChanged(SharedPreferences p,String k){
        if("ja68".equals(k)&&on&&active==this){
            // Drop a preview in the previous language, including an in-flight
            // response. Its journal entry stays intact. Do not re-arm the mic.
            cancelPress();discardReply();clear();mic.refresh();h.removeCallbacks(beg);
            try{getSystemService(NotificationManager.class).notify(7,notification());}
            catch(SecurityException ignored){} // notifications may be disabled
        }
        if(PROTECT_CHAT.equals(k)){secure();update(bubble,caption);}
        if(ChatPortrait.MODE.equals(k)||ChatPortrait.REVISION.equals(k)){voice.abort(null);touch.cancel();skin();}
    }
    boolean unlocked(){return !screenOff&&getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked();}
    void visibility(boolean show){
        // Also cancel a pending unlock check when already hidden.
        if(!show){h.removeCallbacks(tick);h.removeCallbacks(beg);h.removeCallbacks(fallback);}
        if(body==null||show==!hidden)return;
        hidden=!show;
        if(hidden){
            Cels.cancelWarm();discardReply();interruptStory();mind.play.leavePastime();awaySince=SystemClock.elapsedRealtime();returnAt=0;
            walk.stop(true);sprite.stopScene();sprite.still.clear();sprite.handling.clear();
            gatePress=false;touch.cancel();voice.abort(null);clear();
        }
        else {
            if(preloadOnWake){preloadOnWake=false;Cels.warm(this);}
            long now=SystemClock.elapsedRealtime();
            if(awaySince>0&&now-awaySince>180000&&(noticedAt==0||now-noticedAt>900000)){
                returnAt=now+1300;walk.next=Math.max(walk.next,now+16000);
                if(mind.play.follow.isEmpty())mind.play.due=Math.max(mind.play.due,now+24000);
            }
            awaySince=0;waitUntil=now+25000;
        }
        body.setVisibility(show?View.VISIBLE:View.GONE);mic.setVisibility(body.getVisibility());
        if(show){edge.reset();fitPage();}else{edge.stop();releaseSide();}
    }
    public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);if(body!=null){walk.stop(true);touch.cancel();voice.abort(null);clear();resize();skin();}
    }
    public int region(float x,float y){return ChatPortrait.fixed(this)?-1:sprite.region(x,y);}
    public boolean blocked(){return hidden||voice.working();}
    public void move(int dx,int dy){
        if(mind.busy&&readingTurn!=0)readingTurn=-1;
        interruptStory();
        mind.play.leavePastime();
        int startX=pos.x,startY=pos.y;
        pos.x=DeskWalk.clamp(pos.x+dx,width-pos.width);
        pos.y=DeskWalk.clamp(pos.y+dy,room()-pos.height-button.height-dp(12));
        if(startX==pos.x&&startY==pos.y)return;
        if(wall<0&&pos.x>dp(16)||wall>0&&pos.x<width-pos.width-dp(16)){
            wall=0;sprite.wall(0);edge.settle();
        }
        place();
        int x=pos.x-startX,y=pos.y-startY;
        if((x!=0||y!=0)&&!ChatPortrait.fixed(this)){
            h.removeCallbacks(beg);quiet=SystemClock.elapsedRealtime()+40000;
            float unit=getResources().getDisplayMetrics().density;
            sprite.stride(x/unit,y/unit,pos.x+pos.width/2<width/2?1:-1);
        }
    }
    public void cancelDrag(){
        // CANCEL (including an extra finger) never commits the provisional
        // drag. The original wall may already have been cleared on departure.
        wall=pressWall;if(active==this)Presence.rail=wall!=0;
        sprite.motion.clear();sprite.finishStride(false);sprite.wall(wall);
        pos.x=wall<0?0:wall>0?width-pos.width:pressCenter-pos.width/2;
        if(rail!=0&&wall==0)pos.x=(rail<0?0:width-rail)+(Math.abs(rail)-pos.width)/2;
        pos.y=pressY;
        place();
        if(!hidden)edge.settle(wall==0?-1:pressY);
    }
    public void save(){
        quiet=SystemClock.elapsedRealtime()+40000;
        wall=pos.x<=dp(10)?-1:pos.x+pos.width>=width-dp(10)?1:0;
        boolean dizzy=sprite.motion.release(SystemClock.elapsedRealtime())&&sprite.role.dizzy!=null&&!mind.busy&&!voice.working()&&!ChatPortrait.fixed(this);
        wokeOnPress=false;sprite.finishStride(wall==0&&!dizzy);
        if(wall!=0){
            pos.x=wall<0?0:width-pos.width;
            if(!mind.busy&&sprite.wall!=wall&&sprite.mode<10)sprite.show(0,0);
        }
        sprite.wall(wall);Presence.rail=wall!=0;
        int savedX=edge.walkX();
        if(sheetBottom>0||rail!=0){
            freeY=pos.y;freeCenter=savedX+naturalWidth/2;
        }
        if(rail!=0){
            fitPage();
            if(wall==0)pos.x=(rail<0?0:width-rail)+(Math.abs(rail)-pos.width)/2;
        }
        place();
        edge.settle();
        h.removeCallbacks(beg);
        if(dizzy){
            sprite.dizzy();waitUntil=quiet;
            if(bubble.getVisibility()!=View.VISIBLE&&!Presence.quiet(mind,System.currentTimeMillis()))hint(touchLine(sprite.role.dizzy.line));
        }else if(sprite.role.allowed[Roles.EAT]&&wall!=0){
            if(!Roles.fed(this))h.postDelayed(beg,700);
            else if(!hushed()&&!mind.busy&&bubble.getVisibility()!=View.VISIBLE)hint(Lang.ja(this)?"おなかいっぱい。ここでちょっと休むね。":"吃饱啦，趴在这里歇一歇。");
        }
        prefs.edit().putInt("wall36",wall).putInt("x",savedX).putInt("y",pos.y).apply();
    }
    void respond(int action){
        if(sprite.role.allowed[Roles.EAT]&&wall!=0&&action==11){sprite.show(13,0);return;}
        if(action==16){
            if(sprite.mode==10||sprite.mode==12||sprite.mode==14)sprite.exitTo(0,0);
            else if(sprite.mode!=13)sprite.show(0,0);
            return;
        }
        if(action==0&&sprite.mode>=10)return;
        if(action==0&&sprite.mode==0)return;
        if(wall!=0&&sprite.mode==13&&(action==11||action==7||action==0||action==13)){if(sprite.frame>=3)sprite.show(13,1);return;}
        sprite.show(action,DialogueRules.duration(action));
    }
    public boolean strokeStart(){
        long now=SystemClock.elapsedRealtime();
        boolean ownScene=feel.waiting(now)&&!feel.scene.isEmpty()&&feel.scene.equals(sprite.performance);
        if(wokeOnPress||hidden||ChatPortrait.fixed(this)||!sprite.handling.enabled()||
            !sprite.settled()||wall!=0||sprite.mode!=0||sprite.performing(now)&&!ownScene||
            mind.busy||mind.testing||voice.working())return false;
        interruptStory();
        sprite.stopScene();sprite.still.clear();sprite.handling.pet(now);
        quiet=now+48000;waitUntil=quiet;
        return true;
    }
    public float strokeDistance(){return dp(sprite.handling.duration("strokeThreshold"));}
    public void strokeMove(float dx){sprite.handling.brush(dx,SystemClock.elapsedRealtime());}
    public void strokeEnd(boolean cancelled){
        if(!sprite.handling.touch())return;
        long now=SystemClock.elapsedRealtime();
        boolean rubbed=sprite.handling.swipes>=2;
        sprite.handling.release(cancelled,now);sprite.schedule();
        if(cancelled)return;
        if(rubbed&&canPlayByTouch(now))feel.brushed(sprite.role,now);
        Presence.touched(rubbed?"对方轻轻来回摸了摸你的头":"对方把手轻轻放在你头上");
        Vitals.event(this,0,5);quiet=now+50000;waitUntil=quiet;nextTouch=now+250;
    }
    public void contact(boolean touching){
        if(ChatPortrait.fixed(this))return;
        if(touching){
            interruptStory();
            if(sprite.performing(SystemClock.elapsedRealtime())&&sprite.acting.holdMillis()>0)return;
            sprite.stopScene();
        }
        if(!sprite.role.allowed[14]){
            if(touching){
                Presence.touched("对方把手停在你的掌心");
                quiet=SystemClock.elapsedRealtime()+60000;waitUntil=quiet;
                if(sprite.mode!=0&&sprite.mode!=13)sprite.play(0,0);
                sprite.holding=true;
                if(!sprite.cue("palm"))sprite.scene("highfive");
                body.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }else if(sprite.holding){
                sprite.holding=false;
                if(sprite.still.held())sprite.cue("pleased");
            }return;
        }
        if(touching){
            Presence.touched("对方把手停在你的掌心");
            quiet=SystemClock.elapsedRealtime()+60000;waitUntil=quiet;
            sprite.holding=true;
            if(sprite.mode!=14)sprite.show(14,2750);
            else if(sprite.frame==4)sprite.schedule();
            body.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }else{
            sprite.holding=false;
            if(sprite.mode==14&&sprite.frame==4){
                sprite.end=SystemClock.elapsedRealtime()+670;sprite.schedule();
            }
        }
    }
    public void react(int hit){
        long now=SystemClock.elapsedRealtime();
        quiet=now+52000;waitUntil=now+90000;
        if(hit==-2||now<nextTouch)return;
        nextTouch=now+390;
        if(!feel.waiting(now)||!canPlayByTouch(now)||wokeOnPress||hit>=Acting.BALL||
                sprite.performing(now)&&!sprite.performance.equals(feel.scene))interruptStory();
        else dismissPrompt();
        if(wokeOnPress){wokeOnPress=false;Presence.touched("对方刚把你轻轻唤醒");return;}
        if(hit==3&&mind.play.joinHand(this,now))return;
        if(hit>=Acting.BALL){
            if(!mind.busy&&!mind.testing&&!own&&mind.play.awaiting(now)&&
               Acting.offerCode(mind.play.invite)==hit&&Acting.offerCode(sprite.performance)==hit&&sprite.performing(now)){
                LocalActions.Answer reply=mind.play.accept(mind,"",true);
                if(reply!=null){mind.play.show(this,now);hint(reply.text);}
            }
            return;
        }
        if(sprite.performing(now)&&sprite.acting.holdMillis()>0){ // Only the visible prop accepts a tap.
            if(hit==11)Presence.touched("对方摸了摸你的头，还没接手里的东西");
            nextTouch=now+75;
            return;
        }
        if(!sprite.performance.isEmpty())sprite.stopScene();
        boolean speak=!own&&!mind.busy&&!mind.testing&&bubble.getVisibility()!=View.VISIBLE&&!hushed();
        if(ChatPortrait.fixed(this)){if(speak&&Vitals.respond())hint(Lang.ja(this)?"うん、聞いてるよ。":"我听着呢。");return;}
        boolean seated=sprite.mode==10&&sprite.frame==5;
        TouchFeel.Reaction r=feel.tap(sprite.role,hit,now,seated,wall!=0,Roles.fed(this),Vitals.energy(this),speak,canPlayByTouch(now));
        if(wall!=0&&sprite.bones.ink!=null)sprite.bones.ink.caught(now,hit);
        boolean caught=wall!=0&&sprite.bones.costume!=null&&sprite.bones.costume.window.touch(now,hit);
        Presence.touched(r.context);
        if(caught)sprite.invalidate();
        else if(seated&&hit==11)sprite.show(10,14000);
        else if(!r.scene.isEmpty())sprite.scene(r.scene);
        else if(r.pose!=0){
            // Keep the original mode for other observers. An optional silent
            // variant is used for the first, gentle touch on this skin.
            String silent=hit==11&&r.pose==3?sprite.role.skin.spec.optString("headCue",""):"";
            if(silent.isEmpty()||sprite.mode!=0||!sprite.cue(silent))respond(r.pose);
        }
        if(!mind.busy&&!mind.play.awaiting(now)){
            if(!r.scene.isEmpty()&&r.scene.equals(sprite.performance))mind.play.contact(r.scene,hit,now);
            else if(r.scene.isEmpty()&&!r.context.isEmpty())mind.play.contact("",hit,now);
        }
        Vitals.event(this,r.pose,r.mood);
        if(speak&&!r.line.isEmpty()){
            String line=touchLine(r.line);
            if(feel.waiting(now))touchPrompt=line;
            hint(line);
        }
    }
    public boolean available(){return microphone&&!hidden&&unlocked()&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    String touchLine(String line){return Lang.ja(this)?TouchPhrasesJa.line(line):line;}
    public void captureReady(){mic.ready();}
    public void light(boolean active){
        long now=SystemClock.elapsedRealtime();
        boolean keep=active&&mind.play.keepForVoice(this,now);
        if(active){
            interruptStory();mind.play.pause(now);
            if(!keep){sprite.stopScene();sprite.still.clear();}
        }
        boolean restore=amber=!active&&needsGate();
        mic.state(active,restore);
        if(!active&&sprite!=null&&sprite.still.held()&&!sprite.holding)sprite.cue("breathe");
        if(active){waitUntil=SystemClock.elapsedRealtime()+90000;touch.cancel();if(!keep&&!sprite.cue("listen")&&sprite.mode==0)respond(11);mic.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);}
    }
    // The automatic preview timeout may pass while a voice reply is still
    // loading or playing. Only deliberate dismissal should interrupt it.
    final Runnable hideBubble=this::hidePreview;
    void clear(){
        mind.spoken.cancel(microphoneTurn);
        hidePreview();
    }
    private void hidePreview(){
        h.removeCallbacks(hideBubble);rest="";touchPrompt="";
        bubble.cancelPendingInputEvents();bubble.setClickable(false);
        bubble.setVisibility(View.GONE);bubble.setText("");
        if((caption.flags&FLAG_NOT_TOUCHABLE)==0){
            caption.flags|=FLAG_NOT_TOUCHABLE;update(bubble,caption);
        }
    }
    public void hint(String message){
        if(hidden||message==null||message.isEmpty()){clear();return;}
        boolean japanese=Lang.ja(this);
        if(mic!=null&&voice!=null&&voice.down&&mic.warning)
            message=japanese?"さらに上でキャンセル、離すと送信":"继续上滑取消，松手会发送";
        if(rail!=0){
            // Keep the two possible results on separate lines in the narrow
            // settings lane. The gesture and recording state stay unchanged.
            if(japanese&&voice!=null&&voice.down&&mic.warning)message="上で取消\n離すと送信";
            else if(japanese&&voice!=null&&voice.down&&message.endsWith("離して送信 · 上にスワイプでキャンセル"))
                message=message.substring(0,message.length()-"離して送信 · 上にスワイプでキャンセル".length()).trim()+"\n離して送信\n上で取消";
            else if(message.equals("继续上滑取消，松手会发送"))message="上滑取消\n松手发送";
            else if(voice!=null&&voice.down&&message.endsWith("松开发送 · 上滑取消"))
                message=message.replace("，松开发送 · 上滑取消","\n松手发送\n上滑取消")
                    .replace("松开发送 · 上滑取消","松手发送\n上滑取消");
        }
        h.removeCallbacks(hideBubble);
        bubble.cancelPendingInputEvents();
        String preview=ReplyBubble.preview(message,japanese);
        touchPrompt=message.equals(touchPrompt)?preview:"";
        rest=preview.endsWith("…")&&!preview.equals(message)?"…":"";
        caption.flags&=~FLAG_NOT_TOUCHABLE;
        bubble.setText(preview);bubble.setClickable(true);bubble.setVisibility(View.VISIBLE);locate();
        quiet=SystemClock.elapsedRealtime()+40000;
        if(!voice.listening||voice.waiting)h.postDelayed(hideBubble,bubble.timeout());
    }
    // Mark the source before send(): a local answer can finish synchronously.
    // Journal turns share the pose dispatcher but never give the overlay text.
    static void fromJournal(PetMind m){
        FloatPet s=active;
        if(s==null||s.mind!=m)return;
        s.own=false;s.deferredPose=-1;s.readingTurn=0;
        s.journalTurn=!s.hidden&&s.unlocked();
        if(s.journalTurn){Presence.pose=s.sprite.mode;Presence.rail=s.wall!=0;}
    }
    void discardReply(){
        own=journalTurn=false;deferredPose=-1;mind.play.pending="";readingTurn=0;
    }
    boolean presentReply(long now){
        if(touch.held||voice.working())return false;
        if(!mind.play.pending.isEmpty()){
            // A named action owns its own queue, including delayed starts.
            deferredPose=-1;return mind.play.show(this,now);
        }
        if(deferredPose<0)return false;
        if(now>=poseBy||mind.replyRole!=sprite.role.id){deferredPose=-1;return false;}
        if(sprite.striding||sprite.dizzy||walk.running()||sprite.mode==Roles.EAT)return false;
        int action=deferredPose;deferredPose=-1;
        sprite.handling.clear();sprite.stopScene();sprite.still.clear();respond(action);
        if(sprite.mode==action||sprite.queue==action||action==Roles.STAND)
            mind.play.poseShown(action,now);
        return true;
    }
    public void submit(String text){
        if(hidden||!unlocked())return;
        interruptStory();
        walk.interrupt();
        if(mind.busy||mind.testing){hint(Lang.ja(this)?"前の返事を考え中です。今回は送信できませんでした。":"还在处理上一条，这句没发出去。");return;}
        journalTurn=false;deferredPose=-1;readingTurn=0;
        Presence.pose=sprite.mode;Presence.rail=wall!=0;own=true;
        if(!mind.send(text,microphoneTurn)){own=false;hint(Lang.t(this,mind.status));}
    }
    // Presentation only. Never create a Play offer, update activity memory,
    // consume an explicit request or replay a reading cue after a drag.
    boolean readingBeat(int phase,long now){
        if(hidden||!unlocked()||ChatPortrait.fixed(this)||touch.held||voice.working()||
                walk.running()||wall!=0||!sprite.natural()||!sprite.bones.ready()||
                !sprite.settled()||sprite.handling.active()||sprite.still.resting()||
                sprite.mode!=0||sprite.performing(now)&&sprite.reading.phase==0||
                mind.play.priority(now)||mind.play.requested(now)||Presence.systemQuiet(mind)||
                mind.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis())return false;
        sprite.reading.begin(phase,now,pos.x+pos.width/2<width/2);
        return sprite.reading.phase!=0;
    }
    final Runnable observer=()->{
        int beat=mind.readingPhase;
        if(mind.busy){
            if((own||journalTurn)&&(beat==ReadingBeat.START||beat==ReadingBeat.AGAIN)){
                if(readingTurn==0)readingTurn=readingBeat(beat,SystemClock.elapsedRealtime())?1:-1;
            }else if(own&&!mind.play.continueDrawing(this,SystemClock.elapsedRealtime())){sprite.handling.clear();sprite.stopScene();}
            if(own)hint("…");
            return;
        }
        boolean fresh=seenReply!=mind.replySerial;
        seenReply=mind.replySerial;
        boolean speak=own,expected=own||journalTurn;
        boolean interrupted=readingTurn<0;
        readingTurn=0;
        own=journalTurn=false;
        if(expected&&!mind.status.isEmpty()&&sprite.reading.phase!=0)sprite.stopScene();
        if(!fresh&&!speak)return; // a journal refresh, reminder or other non-reply
        if(!expected||hidden||!unlocked()||fresh&&mind.replyRole!=sprite.role.id){
            discardReply();if(speak)clear();return;
        }
        long now=SystemClock.elapsedRealtime();
        if(fresh&&mind.status.isEmpty()&&!ChatPortrait.fixed(this)){
            if(!speak&&!voice.working()){interruptStory();clear();}
            int act=mind.action;
            if(mind.play.continueDrawing(this,now)){
                deferredPose=-1;
            }else if(beat>=ReadingBeat.FOUND&&beat<=ReadingBeat.UNSURE&&mind.play.pending.isEmpty()&&
                    (act==0||act==6||act==7||act==8||act==11)){
                deferredPose=-1;
                if(!interrupted)readingBeat(beat,now);
            }else{
                deferredPose=mind.play.pending.isEmpty()?act:-1;
                poseBy=now+8000;presentReply(now);
            }
        }
        waitUntil=now+100000;
        if(speak)hint(mind.status.isEmpty()?mind.lastAnswer:Lang.t(this,mind.status));
    };
    final Runnable tick=new Runnable(){public void run(){
        if(active!=FloatPet.this||!on)return;
        if(!wanted(FloatPet.this)){visibility(false);return;}
        if(!Settings.canDrawOverlays(FloatPet.this)){closeOverlay(FloatPet.this);stopSelf();return;}
        visibility(unlocked());
        if(hidden){
            if(!screenOff&&wakeRetries>0)h.postDelayed(this,--wakeRetries==1?240:960);
            return;
        }
        wakeRetries=0;
        long now=SystemClock.elapsedRealtime();
        if(!hidden){
            if(!voice.working()&&needsGate()!=amber)light(false);
            Main page=reader.get();
            if(page!=null&&page.home!=null&&page.home.voice.working()){h.postDelayed(this,900);return;}
            if(!mind.busy&&presentReply(now))quiet=now+25000;
            if(!RoleSpeech.live())greetReturn(now);
            if(!pageVisible()&&(mind.play.requested(now)||!RoleSpeech.live()&&!hushed()&&mind.play.unobstructed(now)&&!sprite.still.active()))walk.poll(HomeGuide.current(),now);
            if(walk.running()){if(!walk.invited&&hushed())walk.stop(true);h.postDelayed(this,900);return;}
            Presence.pose=sprite.mode;Presence.rail=wall!=0;
            sprite.state(mind.busy&&wall==0&&mind.readingPhase==0?7:0);
            if(!RoleSpeech.live()&&!mind.busy&&!touch.held&&!voice.working()&&bubble.getVisibility()!=View.VISIBLE&&!ChatPortrait.fixed(FloatPet.this)&&!sprite.dizzy&&!sprite.striding){
                if(now>=inspect&&now>waitUntil&&!mind.play.priority(now)&&!sprite.performing(now)&&!sprite.still.resting()){
                    inspect=now+45000;
                    try{
                        String text=Presence.due(mind,System.currentTimeMillis());
                        if(!text.isEmpty()){respond(text.endsWith("？")?11:3);hint(text);}
                    }catch(Exception ignored){}
                }
                long clock=System.currentTimeMillis();
                if(mind.play.idle(FloatPet.this,now,clock,java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),Presence.quiet(mind,clock))){
                    h.postDelayed(this,900);return;
                }
                if(!sprite.natural()&&!touch.held&&wall==0&&sprite.mode==0&&now>=quiet&&!hushed()){
                    int[] choices=Vitals.night()||Vitals.energy(FloatPet.this)<32?sprite.role.sleepy:sprite.role.ambient;
                    int action=choices[idle++%choices.length];
                    sprite.show(action,action==10?26000:DialogueRules.duration(action));
                    quiet=now+52000+(int)(Math.random()*68000);
                }
            }
        }
        if(!hidden)h.postDelayed(this,900);
    }};
    public void onDestroy(){
        if(active==this)mind.play.leavePastime();
        mind.spoken.cancel(microphoneTurn);
        walk.stop(true);
        edge.stop();
        if(active==this){releaseSide();active=null;Presence.pose=0;Presence.rail=false;}
        on=false;microphone=false;unregisterReceiver(screen);prefs.unregisterOnSharedPreferenceChangeListener(this);
        mind.unwatch(observer);if(touch!=null)touch.cancel();if(voice!=null)voice.abort(null);h.removeCallbacksAndMessages(null);
        for(View v:new View[]{body,mic,bubble})if(v!=null&&v.isAttachedToWindow())try{wm.removeViewImmediate(v);}catch(RuntimeException ignored){}
        Cels.cancelWarm();Acting.pages.evictAll();Sprite.cache.evictAll();Cels.sheets.evictAll();
        stopForeground(true);super.onDestroy();
    }
}

// Only prewritten contact, hunger and dizzy cues from the bundled skins.
// Never call this on journal entries, speech transcripts or AI responses.
final class TouchPhrasesJa {
    private TouchPhrasesJa(){}
    static String line(String original){
        if(original==null)return "";
        switch(original){
            case "再碰一下。你来打拍子。":return "もう一度。今度はあなたが拍子を取って。";
            case "手给你。再来一拍，好吗？":return "はい、手。もう一拍、いい？";
            case "慢一点。":return "ゆっくりね。";
            case "让我缓一下。":return "ちょっと待ってね。";
            case "有点困了。":return "少し眠くなってきた。";
            case "我想闭一会儿眼睛。":return "少しだけ目を閉じていたいな。";
            case "嗯。这样就好。":return "うん。このままでいい。";
            case "这样，很安心。":return "こうしてると、ほっとする。";
            case "手给你。":return "はい、手をどうぞ。";
            case "嗯，碰到了。":return "うん、触れたね。";
            case "等等……让我站稳一下。":return "待って……足元がふらふらするの。";
            case "再击个掌，给你变泡泡！":return "もう一回ハイタッチしたら、泡を出すよ！";
            case "拍拍手，猜猜我藏了什么？":return "手をたたいて！何を隠したと思う？";
            case "哎，慢一点，爪都要卷起来啦。":return "ちょっと待って、おててが丸まっちゃうよ。";
            case "等一下，好痒！":return "待って、くすぐったい！";
            case "小声点，我在打盹。":return "しーっ、お昼寝中だよ。";
            case "再眯一下，就一下。":return "あとちょっとだけ寝かせて。";
            case "这边的爪也摸摸。":return "こっちのおててもなでて。";
            case "再一下，左边。":return "もう一回、左ね。";
            case "啪！这回我先碰到你。":return "ぱちん！今度は私が先にタッチ！";
            case "小爪子给你。":return "はい、おてて。";
            case "咕噜。你也听见啦？":return "ぐう。今の、聞こえた？";
            case "披风口袋里只剩一粒米了。":return "マントのポケット、もうお米一粒しかないよ。";
            case "这里已经圆滚滚了。":return "ここ、もうまんまるだよ。";
            case "刚吃饱，轻一点呀。":return "食べたばっかりだから、そーっとね。";
            case "你踩到我的小皮鞋啦。":return "私の靴、踏んでるよ。";
            case "左脚，右脚……":return "左、右っと……";
            case "嘘，我在潜水。尾巴还在外面？":return "しーっ、潜水中。しっぽ、まだ見えてる？";
            case "我卡住了？才没有，这是个单间。":return "挟まってないよ？ここ、私の個室だもん。";
            case "露个头收收风。哎，刘海先走了！":return "風に当たりに来たら、前髪だけ飛んでった！";
            case "我明明躲好了……是星星太亮了？":return "隠れたのに……星が明るすぎた？";
            case "停停，再拍我就要喷水了！":return "ストップ！これ以上たたくと潮吹くよ！";
            case "歇一下，刚数到三，爪不够用了。":return "休憩！三つ数えたらおててが足りなくなった。";
            case "慢点呀，我的泡泡都打嗝了。":return "ゆっくりね。泡がしゃっくりしてる。";
            case "暂停！我得把水獭拍回原形。":return "待って！ラッコの形に戻さなきゃ。";
            case "再往左一点……对，给另一只爪也排个班！":return "もう少し左……そう、反対のおててもお願い！";
            case "摸了三下，刘海分成三股啦。":return "三回なでたから、前髪が三つに分かれたよ。";
            case "好舒服。差点把你当按摩椅了。":return "気持ちいい。マッサージチェアかと思ったよ。";
            case "咕噜。是肚子先打的招呼。":return "ぐう。おなかが先に挨拶しちゃった。";
            case "披风里有个鼓手，咕噜咕噜。":return "マントの中にドラマーがいる。ぐうぐう。";
            case "咕噜……我嘴没动，真的！":return "ぐう……私、口動かしてないよ。ほんとだよ！";
            case "都圆成饭团了，别再捏啦。":return "もうおにぎりみたい。これ以上握らないで！";
            case "轻点，米饭刚铺好床。":return "そーっとね。ごはんが寝たところだから。";
            case "拍一拍，听见没？实心的！":return "たたいてみて。ほら、中身ぎっしり！";
            case "小皮鞋是干的，别揭穿我不会潜水。":return "靴が乾いてる？潜れないのは内緒だよ。";
            case "两只鞋一条尾巴，先迈哪边来着？":return "靴が二つ、しっぽが一つ。どれから出すんだっけ？";
            case "左脚右脚……尾巴你别抢拍！":return "左、右……しっぽ、先走らないで！";
            case "白米饭在吗？我找它有点私事。":return "白いごはんさん、います？ちょっと個人的な用で。";
            case "有人点了一碗米饭。嗯，我点的。":return "ごはん一膳、ご注文の方。……はーい、私です。";
            case "借一碗白米饭，明天还你一个空碗！":return "ごはん一杯貸して！明日、空のお茶碗返すから！";
            case "我就问问，米饭还缺一条鱼陪它吗？":return "ねえ、ごはんのお供にお魚はいりませんか？";
            case "转晕了……怎么有三碗饭呀？":return "目が回る……ごはんが三杯に見えるよ？";
            case "爪爪伸好啦。碰一下？":return "お手の準備できた。タッチする？";
            case "再碰爪，给你盖个章。":return "もう一回お手したら、肉球のハンコ押すよ。";
            case "再往这边一点点。":return "もうちょっとこっち。";
            case "唔，正好。":return "ん、そこそこ。";
            case "换只爪，啪！":return "反対の手で、ぱちん！";
            case "这下对称了。":return "これで左右対称。";
            case "谁戳我？……抓到你了。":return "つついたの、誰？……捕まえた。";
            case "这是我的痒痒处。":return "そこ、くすぐったいとこ。";
            case "后面那只也归我。":return "後ろの足も私のだよ。";
            case "哎呀，踩空半步。":return "あっ、半歩踏み外した。";
            case "停停，刘海乱啦。":return "待って、前髪がぐしゃぐしゃ。";
            case "等我缓一小下。":return "ちょっと休ませて。";
            case "眼皮有点重……":return "まぶた、重い……";
            case "蹭一下就睡。":return "すりすりしたら寝る。";
            case "藏好了。糟了，鼻子先出来了。":return "隠れた。しまった、鼻が出た。";
            case "你去那边找。我在这儿等。":return "あっち探してきて。ここで待ってるから。";
            case "嘘，我在埋伏。目标摸到我了。":return "しーっ、待ち伏せ中。標的になでられた。";
            case "停。刚才那只爪按了暂停。":return "ストップ。今の前足が一時停止を押した。";
            case "等会儿。四只爪都没按过你。":return "待って。こっちの四本は触ってないよ。";
            case "别戳了。装死。……痒！":return "もうつつかないで。死んだふり。……くすぐったい！";
            case "休战。爪子举白旗，另外三只同意。":return "休戦。前足が白旗を上げた。残り三本も賛成。";
            case "刘海往左。往右。好，跟刚才一样。":return "前髪を左へ、右へ。よし、元どおり。";
            case "再摸就呼噜了。……已经？":return "これ以上なでると喉が鳴るよ。……もう鳴ってる？";
            case "头借你摸。身子先趴了。":return "頭は貸す。体は先に寝る。";
            case "抓到了。咦，是我自己的爪。":return "捕まえた。あれ、自分の前足だ。";
            case "谁在背后偷袭？转一圈还在背后。":return "背後を取ったのは誰？一周してもまだ後ろ。";
            case "这里是开关。啪，趴下。":return "ここがスイッチ。ぽちっ、伏せ。";
            case "这只也归我。数过了，四只。":return "これも私の。数えたから。四本。";
            case "后爪说有事请找前爪。":return "後ろ足です。ご用の方は前足まで。";
            case "点名？一二三……第四只在睡。":return "点呼？一、二、三……四本目は寝てます。";
            case "地板，别转啦……":return "床、回るのやめて……";
            case "想喝茶吗？碰一下手就好。":return "お茶にする？手にそっと触れてね。";
            case "歇会儿？把手给我吧。":return "少し休む？手、貸してくれる？";
            case "嗯……领结都弄歪了。":return "あら……リボンが曲がっちゃった。";
            case "好啦，我知道你在。":return "ふふ、ちゃんと気づいてるよ。";
            case "再碰一下小手，告诉你个秘密。":return "もう一回タッチして。秘密を教えてあげる。";
            case "再拍一下手，咱俩说悄悄话。":return "もう一回手をたたいて。二人で内緒話しよ。";
            case "是想夸我可爱吗？":return "私のこと、かわいいって言いたいの？";
            case "嘿嘿，再夸一句也行呀。":return "えへへ、もう一回褒めてもいいよ。";
            case "别掀幕布呀，我还差半张脸没营业！":return "幕を開けないで！顔の半分、まだ準備中！";
            case "压轴出场！等下，辫子先出去了。":return "大トリで登場！あっ、三つ編みが先に出ちゃった。";
            case "只露半张脸，票价也得打折吗？":return "顔半分しか見えないとチケットも半額？";
            case "这边是后台。你怎么也有通行证？":return "ここは楽屋だよ。なんでパス持ってるの？";
            case "中场休息！棉花都挤到刘海里了。":return "休憩！綿が全部前髪に寄っちゃった。";
            case "停停，掌声请拍在自己手上！":return "ストップ！拍手はご自分の手でお願いします！";
            case "等下，这段舞没有这么多拍呀！":return "待って、この振り、そんなに拍数ないよ！";
            case "让我喘口气，安可已经唱到明年了。":return "ちょっと休憩。アンコール、来年の分まで歌ったよ。";
            case "三票全投给我？那我就勉强当第一啦！":return "三票とも私？じゃあ仕方ない、一位になってあげる！";
            case "摸头会长高吗？我量量……是头发。":return "なでると背が伸びる？測ってみよ……髪だった。";
            case "发型师，你把我的身高按没了一厘米。":return "美容師さん、私の身長が一センチ縮みました。";
            case "这儿全是棉花，腹肌还在排练。":return "ここは全部綿です。腹筋はまだレッスン中。";
            case "戳到小金库了。里面有……一团棉花。":return "へそくりを見つけたね。中身は……綿ひとつまみ。";
            case "这件外套有口袋吗？想装点掌声。":return "この上着、ポケットある？拍手を少し持ち帰りたいな。";
            case "这拍我没踩错，是地板慢了！":return "今のは私じゃなくて、床が遅れたの！";
            case "想学舞？先交学费，一句可爱就行。":return "ダンス習いたい？授業料は「かわいい」の一言ね。";
            case "左、右、左……咦，你带我顺拐了！":return "左、右、左……あれ、手と足が一緒に出ちゃった！";
            case "就一小碗……白米饭好不好？":return "白いごはん、ちっちゃいお茶碗一杯だけ……だめ？";
            default:return original;
        }
    }
}
