package io.github.hughsspec.echo;

import android.os.SystemClock;
import android.view.View;
import org.json.*;
import java.util.*;

// Short conversational turns live in memory. No periodic calls to the AI.
final class Play {
    final Random dice=new Random();
    final Explore trips=new Explore();
    final Vitals.Effort effort=new Vitals.Effort();
    // Implicit play preferences stay in memory, scoped to the current character.
    final int[] likes=new int[3];
    static final String[] invitations={"game","gift","ball"};
    String nextBeat="",beforeLast="";
    long beatAt,settleUntil;
    boolean introduced;
    Motive motives;
    Motive.Episode preparing,question;
    // A completed choice can be revised, but it must not count as a pending
    // invitation, interrupt idle, or lower affinity when the user moves on.
    private Motive.Episode revisit;
    private Motive.Choice chosen;
    private long reviseBy;
    long prepareAt,firstAsk,walkAfter,privateAt;
    int invitationsMade;
    private int quietNaps;
    private boolean spontaneous;
    String finishCue="",why="";
    boolean responded;
    // What is on screen and what is still open for a reply can differ.
    // Session-only. Never retain a user's words.
    private Motive.Pastime activity;
    private long visibleUntil,answerBy;
    private boolean pairedEnd;
    // A short, exact invitation can refer to the current object. Never use a
    // fragment from a pasted message, reminder or saved memory as consent.
    static boolean joinRequest(String input){
        if(input.length()>36)return false;
        String q=Motive.Episode.words(input);
        return q.matches("(?:也|那|好呀|好啊)?(?:带我一个|算我一个|加我一个|带上我|我也来|我也要玩|我也想玩|我也想一起玩?|我也要一起玩?|我也想试试|我想加入|让我也试试|让我也来|一起玩吧|一起吧|我来帮你|我也可以吗|能带上我吗|我可以一起吗|我能一起吗|我可以加入吗|我能加入吗)(?:吧|呀|啊|啦|哦)?|(?:私も|僕も)?(?:一緒にやりたい|一緒に遊びたい|一緒にやろう|一緒に遊ぼう|混ぜて|仲間に入れて|やってみたい|参加したい|一緒にいい|一緒にいいかな|入れてもいい)|私もいい|私もやる|canijoin|countmein|letmejoin");
    }
    void leavePastime(){
        dropActivity();
        if(question!=null&&question.shared||revisit!=null&&revisit.shared){
            clearQuestion();why=context="";remember=0;
        }
    }
    private String description="";
    private void dropActivity(){activity=null;description="";visibleUntil=answerBy=0;pairedEnd=false;}
    private boolean continuing(String raw){
        return Motive.Episode.words(raw).matches("続けて|続きを見せて|そのまま続けて|(?:那|好|嗯)?(?:你)?(?:继续吧|接着吧|继续呀|接着来吧|继续忙吧|继续刚才的事吧?)");
    }
    private boolean sameActivity(Roles.Role role,long now){
        return activity!=null&&motives!=null&&motives.role==role&&now<visibleUntil&&activity.action.equals(last);
    }
    void clearQuestion(){
        spontaneous=false;
        question=revisit=null;chosen=null;reviseBy=0;invite="";expires=0;
    }
    private boolean asksActivity(String raw){
        if(Motive.Episode.words(raw).matches("(?:今|さっき)?(?:何|なに)(?:してる|してた|をしてる|している|をしていた)(?:の)?"))return true;
        return raw.replaceAll("[，,。！!？?\\s]","").matches("(?:你)?(?:刚才|刚刚)?(?:在|正|正在)?(?:干什么|干嘛|做什么|做啥|忙什么|玩什么)(?:呢|呀)?");
    }
    // Run before private-only saves, memory edits, reminders and other local
    // replies that can return before accept(). Retain no transcript or user data.
    void beforeReply(PetMind m,String raw){
        m.care.beginTurn(this);
        boolean joining=joinRequest(raw);
        if(motives!=null&&motives.japanese!=Lang.ja(m.context))leavePastime();
        if(activity!=null&&(!sameActivity(Roles.current(m.context),SystemClock.elapsedRealtime())||
                !(joining||asksActivity(raw)||answerBy>SystemClock.elapsedRealtime()&&continuing(raw))))dropActivity();
        Motive.Episode current=question!=null?question:revisit;
        if(current==null)return;
        long now=SystemClock.elapsedRealtime();
        if(motives!=null&&motives.role==Roles.current(m.context)&&motives.japanese==Lang.ja(m.context)&&
                (question!=null?awaiting(now):now<reviseBy)&&
                m.prefs.getLong(Presence.MUTE,0)<=System.currentTimeMillis()&&!Presence.systemQuiet(m)){
            if(current.decline(raw)||current.choose(raw,chosen)!=null||chosen!=null&&chosen.continues(raw)||
                    question!=null&&(joining||current.opinionAsked(raw)||asksActivity(raw)))return;
        }
        clearQuestion();why="";context="";remember=0;
    }
    void forgetStory(){
        dropActivity();preparing=null;clearQuestion();responded=false;finishCue=why="";
    }
    void reward(String id){
        for(int i=0;i<likes.length;i++)if(invitations[i].equals(id))likes[i]=Math.min(5,likes[i]+1);
    }
    void forgetPlan(){dropActivity();follow="";followAt=0;nextBeat="";beatAt=0;preparing=null;}
    void calm(long now){forgetPlan();settleUntil=now+180000;notice=Math.max(notice,settleUntil);}
    boolean priority(long now){
        return !pending.isEmpty()||awaiting(now)||preparing!=null&&now<prepareAt+12000||
            !follow.isEmpty()&&now>=followAt-8000||!nextBeat.isEmpty()&&now>=beatAt-4000;
    }
    boolean unobstructed(long now){
        // An unanswered invitation spaces out questions. It need not prevent
        // a quiet trip to an icon after the pet has put its things away.
        return now>=settleUntil&&!priority(now)&&(now>=notice||walkAfter>0&&now>=walkAfter);
    }
    String pending="",invite="",previous="",context="",last="",earlier="",follow="";
    long expires,showBy,due,notice,spoken,followAt,interest,remember;
    int pick,rounds,ignores,index,goal,alias;
    long targetBy;
    boolean requested(long now){if(now>=targetBy)goal=alias=0;return goal!=0;}
    void cancelGoal(){goal=alias=0;targetBy=0;}
    static final String[] hands={"石头","剪刀","布"};
    void reset(){
        trips.reset();forgetStory();motives=null;invitationsMade=quietNaps=0;firstAsk=walkAfter=privateAt=0;effort.reset();
        pending=invite=previous=context=last=earlier=follow="";
        expires=showBy=due=notice=spoken=followAt=interest=remember=0;
        rounds=ignores=index=0;cancelGoal();forgetPlan();settleUntil=0;beforeLast="";introduced=false;Arrays.fill(likes,0);
    }
    void pause(long now){
        quietNaps=0;introduced=true;nextBeat="";beatAt=0;preparing=null;
        privateAt=now+12500;
        due=follow.isEmpty()?now+30000:Math.max(followAt,now+5500);
    }
    boolean awaiting(long now){return !invite.isEmpty()&&now<expires;}
    void invite(String id,long now){
        clearQuestion();invite=id;expires=now+45000;walkAfter=0;
        if(id.equals("game"))pick=dice.nextInt(3);
        if(id.equals("ball"))rounds=0;
    }
    private void opening(FloatPet s,long wall){
        spontaneous=true;
        int prior=InviteGap.read(s.prefs,s.sprite.role,wall).misses;
        ignores=Math.max(ignores,prior);
        int level=Math.min(3,ignores+1);
        // If the process goes away before the 45 s response window ends,
        // keep the same gap that an unanswered invitation would have earned.
        InviteGap.record(s.prefs,s.sprite.role,invite,wall,45000+level*300000L,level);
    }
    private void answered(PetMind m,boolean declined){
        if(!spontaneous)return;
        InviteGap.record(m.prefs,Roles.current(m.context),invite,System.currentTimeMillis(),
            declined?600000:210000,declined?ignores:0);
        spontaneous=false;
    }
    // A gesture-only skin can perform the same motion without an interactive prop.
    static boolean interactive(ActionBook.Skin skin,String a){
        return skin.offers()&&Acting.offerCode(a)!=0&&skin.hasTrack(a);
    }
    String prepare(ActionBook.Skin skin,String id,long now){
        String action=skin.resolve(id);
        if(action.equals("none"))return action;
        if(question!=null||revisit!=null)clearQuestion();
        preparing=null;pending=action;showBy=now+40000;
        // Without an overlay the dialogue itself carries the invitation.
        // With an overlay, wait until show() can actually start the scene.
        if(!FloatPet.attached(this)){
            rememberShown(action,"",now);
            if(interactive(skin,action))invite(action,now);
        }else if(context.isEmpty()||remember<=now){
            // A follow-up about an interrupted start must not retrieve the
            // earlier promise from journal history as evidence of an action.
            rememberShown("waiting","刚才正准备动一动，还没开始呢。",now);
        }
        return action;
    }
    LocalActions.Answer answer(ActionBook.Skin skin,String id,String text,long now){
        String what=prepare(skin,id,now);
        if(what.equals("none"))return new LocalActions.Answer("这个动作我还不会。",0);
        return new LocalActions.Answer(text.isEmpty()?skin.line(what):text,skin.pose(what));
    }
    private Motive interests(android.content.Context context,Roles.Role role){
        if(motives==null||motives.role!=role||motives.japanese!=Lang.ja(context))motives=new Motive(context,role);
        return motives;
    }
    // A requested scene uses the existing response window and never counts
    // as an ignored spontaneous invitation or resets a user's quiet hours.
    private LocalActions.Answer enter(PetMind m,Roles.Role role,Motive.Episode e,long now){
        forgetStory();forgetPlan();previous=context="";remember=0;
        if(m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m))
            return new LocalActions.Answer(Lang.ja(m.context)?"今は静かにしておくね。":"现在先安静一会儿。",0);
        LocalActions.Answer first=answer(role.skin,e.action,e.prompt,now);
        invite(e.action,now);question=e;motives.remember(e);responded=true;
        if(!FloatPet.attached(this))why=e.why;
        notice=Math.max(notice,now+120000);
        return first;
    }
    // Claim the displayed activity once. A new question cannot interrupt an
    // existing invitation, and accepting does not manufacture an extra offer.
    private Motive.Episode available(PetMind m,long now){
        Roles.Role role=Roles.current(m.context);
        if(!sameActivity(role,now)||motives.japanese!=Lang.ja(m.context)||awaiting(now)||now<settleUntil||
           m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m))return null;
        return motives.join(m,activity);
    }
    private void share(Motive.Episode scene,long now){
        dropActivity();forgetPlan();invite(scene.action,now);
        question=scene;why=scene.why;context=scene.action;remember=now+90000;
        motives.remember(scene);privateAt=expires;spoken=now;
        notice=Math.max(notice,now+120000);due=expires;
    }
    boolean joinHand(FloatPet s,long now){
        if(!sameActivity(s.sprite.role,now)||!s.displays(activity,now)||s.hushed()||s.hidden||
           s.own||s.mind.busy||s.mind.testing||s.voice.working()||s.walk.running()||
           s.bubble.getVisibility()==View.VISIBLE||s.wall!=0||ChatPortrait.fixed(s)||awaiting(now))return false;
        Motive.Episode scene=available(s.mind,now);
        if(scene==null)return false;
        share(scene,now);s.hint(scene.prompt);s.walk.next=Math.max(s.walk.next,expires);
        return true;
    }
    // Do not restart the scene just because someone asked about it. Returning
    // a text-only answer leaves the Android renderer at its current frame.
    private LocalActions.Answer join(PetMind m,Roles.Role role,long now,boolean ja){
        if(m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis()||Presence.systemQuiet(m)||now<settleUntil){
            leavePastime();return new LocalActions.Answer(ja?"今は静かにしておくね。":"现在先安静一会儿。",0);
        }
        if(awaiting(now)){
            if(question!=null){responded=true;return new LocalActions.Answer(question.prompt,0);}
            String message=ja?JapanesePlay.line(invite):role.skin.line(invite);
            responded=true;
            return new LocalActions.Answer(message.isEmpty()?(ja?"うん、一緒に！":"好，一起来。"):message,0);
        }
        Motive.Episode scene=available(m,now);
        if(scene==null){
            dropActivity();
            return new LocalActions.Answer(ja?"今はひと休み。次に遊ぶとき、声をかけてね。":"这会儿在歇着。下次看我玩的时候，叫我一声吧。",0);
        }
        Motive.Pastime first=activity;
        boolean visible=FloatPet.displays(this,first,now);
        share(scene,now);responded=true;
        if(visible)return new LocalActions.Answer(scene.prompt,0);
        if(first.pose!=0)return new LocalActions.Answer(scene.prompt,first.pose);
        pending=scene.action;showBy=now+8000;
        return new LocalActions.Answer(scene.prompt,role.skin.pose(scene.action));
    }
    boolean keepForVoice(FloatPet s,long now){
        return continueDrawing(s,now)||sameActivity(s.sprite.role,now)&&s.displays(activity,now)&&available(s.mind,now)!=null;
    }
    boolean finishingWithName(String raw,long now){
        return revisit!=null&&revisit.shared&&chosen!=null&&now<reviseBy&&chosen.continues(raw);
    }
    boolean continueDrawing(FloatPet s,long now){
        if(!pending.isEmpty())return false;
        if(sameActivity(s.sprite.role,now)&&answerBy>now&&s.displays(activity,now))return true;
        return question!=null&&awaiting(now)&&
               ((question.action.equals(s.sprite.performance)&&s.sprite.performing(now))||
                (question.action.equals("sit")&&s.sprite.mode==10)||(question.action.equals("companion")&&s.sprite.mode==12));
    }
    LocalActions.Answer accept(PetMind m,String raw,boolean tap){
        long now=SystemClock.elapsedRealtime();
        Roles.Role role=Roles.current(m.context);
        ActionBook.Skin skin=role.skin;
        raw=role.stripCall(raw.trim());
        String q=ActionBook.simple(raw);
        boolean ja=Lang.ja(m.context);
        if(!tap){
            pending="";pause(now);cancelGoal();finishCue="";responded=false;
            LocalActions.Answer about=trips.reply(m,role,raw,now);
            if(about!=null)return about;
        }
        if(invite.equals("game")&&tap&&awaiting(now)){
            if(now-spoken<2100&&spoken>0)return new LocalActions.Answer(ja?JapanesePlay.line("game"):"石头、剪刀、布，你来选。",8);
            spoken=now;pending="game";showBy=now+4800;
            return new LocalActions.Answer(ja?JapanesePlay.line("game"):"你出什么？可以直接说石头、剪刀或布。",8);
        }
        if(q.matches("(?:先|暂时)?(?:不要|别|不许|不用|停止)(?:再)?(?:主动找我|主动互动|打扰我|主动说话|来找我|乱跑|乱动|动了|动|说话)(?:了|吧)?|安静一会儿?|quiet|stopmoving")){
            return Presence.silence(m,q);
        }
        // simple() removes 可以 from requests. Require the original permission
        // word too, so a description such as “动了” cannot unmute the pet.
        if(!tap&&(q.matches("可以动了|可以活动了|恢复互动|继续互动|可以来找我了|可以主动了|resume")||
            raw.contains("可以")&&q.matches("动了|活动了|来找我了|主动了"))){
            resume(m,now);
            return answer(skin,"hello",ja?"ただいま。また遊ぼうね。":skin.reply("resume","好，我又回来啦。"),now);
        }
        if(!tap){
            if(ja&&q.matches("静かにして|しばらく静かにして|邪魔しないで|話しかけないで|そっとしておいて")){
                boolean brief=q.startsWith("しばらく");
                return Presence.silenceUntil(m,brief?System.currentTimeMillis()+3600000L:Long.MAX_VALUE,
                    brief?"うん、これから一時間は静かにしてるね。":"うん、そっとしておくね。");
            }
            if(ja&&q.matches("また話しかけて|もう話しかけていいよ|おやすみモードを解除して")){
                resume(m,now);
                return answer(skin,"hello","ただいま。また遊ぼうね。",now);
            }
            if(joinRequest(raw)&&(awaiting(now)||sameActivity(role,now)||
                !Motive.Episode.words(raw).matches("(?:也|那|好呀|好啊)?(?:我来帮你|我也可以吗|我也想试试|我也来|一起吧)(?:吧|呀|啊|啦|哦)?|私もいい|私もやる|(?:私も|僕も)?(?:やってみたい|入れてもいい)")))
                return join(m,role,now,ja);
            Motive.Episode scene=interests(m.context,role).request(raw);
            if(scene!=null)return enter(m,role,scene,now);
        }
        if(!tap&&sameActivity(role,now)){
            if(asksActivity(raw)){
                answerBy=Math.min(visibleUntil,now+20000);
                responded=true;
                return new LocalActions.Answer(ja?JapanesePlay.doing(activity.action):description,11);
            }
            if(!pairedEnd&&now<answerBy&&continuing(raw)&&!awaiting(now)&&now>=settleUntil&&
                    m.prefs.getLong(Presence.MUTE,0)<=System.currentTimeMillis()&&!Presence.systemQuiet(m)){
                int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                Motive.Pastime finish=motives.ending(activity,hour,effort.value(m.context,now));
                if(finish!=null&&!CarePreferences.avoid(m,finish.action)){
                    String line=ja?JapanesePlay.line(finish.action):activity.ending;
                    answerBy=0;motives.consume(finish);responded=true;
                    return answer(skin,finish.action,line,now);
                }
            }
        }
        // simple() strips a final 嘛 as a particle, including the one in 干嘛.
        if(!tap&&now<remember&&!context.isEmpty()&&(asksActivity(raw)||
            (context.equals("rest")||context.equals("sleep"))&&q.matches("(?:你)?(?:刚刚|刚才)?(?:困了|睡着了|打盹了|在睡觉)(?:吗|呀|嘛)?"))){
            if(trips.recalls(role,context,now))m.facts.handled=true;
            if(ja)return new LocalActions.Answer(question!=null?question.why:JapanesePlay.doing(context),11);
            String v=context;String reply=!why.isEmpty()?why:v.equals("rice")?"刚刚在吃饭。":v.equals("bonk")?"刚刚比划了两拳，咚咚。":
                v.equals("photo")?"刚才在比划拍照，没开相机。":v.equals("touch")?"刚刚伸手打了个招呼。":skin.line(v);
            return new LocalActions.Answer(reply,11);
        }
        if(!invite.isEmpty()&&!awaiting(now)||revisit!=null&&now>=reviseBy)clearQuestion();
        if(!invite.isEmpty()||revisit!=null&&!tap){
            Motive.Episode current=question!=null?question:revisit;
            if(current!=null&&current.decline(raw)||q.matches("不玩了?|算了|不了|下次吧?|先不玩|不想玩了?|不玩这个|不想选|不要|没空|等会儿?|忙着呢|不感兴趣|停下?|stop|no|やめる|やめよう|やめて|やめとく|今はいい|また今度|もういい|いいえ")){
                String text=current!=null?current.no:ja?"うん、また今度ね。":"好，等你想玩的时候再来。";
                if(question!=null)question.interest=Math.max(-2,question.interest-2);
                answered(m,true);previous=context="";forgetStory();forgetPlan();notice=now+600000;
                settleUntil=Math.max(settleUntil,now+120000);
                return new LocalActions.Answer(text,0);
            }
            if(current!=null&&!tap){
                if(question!=null&&current.opinionAsked(raw)){
                    responded=true;
                    return new LocalActions.Answer(current.opinion,11,2);
                }
                if(chosen!=null&&chosen.continues(raw)){
                    Motive.Choice close=chosen.ending;
                    clearQuestion();forgetPlan();responded=true;
                    finishCue=close.action.equals("comfort")?"breathe":"pleased";
                    return answer(skin,close.action,close.line,now);
                }
                Motive.Choice choice=current.choose(raw,chosen);
                if(choice!=null){
                    long until=question==null?reviseBy:Math.min(expires,now+18000);
                    if(question!=null)question.interest=Math.min(3,question.interest+1);
                    answered(m,false);clearQuestion();forgetPlan();ignores=0;previous="";
                    notice=Math.max(notice,now+120000);
                    responded=true;finishCue="pleased";
                    LocalActions.Answer reply=answer(skin,choice.action,choice.line,now);
                    revisit=current;chosen=choice;reviseBy=until;
                    return reply;
                }
                if(revisit!=null)clearQuestion();
            }
            if(invite.equals("game")&&!tap){
                String h=q.replaceFirst("^(?:我选|我出|我的是|出|我|选|ichoose)","");
                int user=h.matches("石头|石頭|拳头|rock|グー|ぐー")?0:h.matches("剪刀|剪子|scissors?|チョキ|ちょき")?1:h.matches("布|步|paper|パー|ぱー")?2:-1;
                if(user>=0){
                    String result=pick==user?"draw":(pick+1)%3==user?"win":"lose";
                    answered(m,false);reward("game");previous="game";invite="";interest=now+45000;ignores=0;
                    return answer(skin,result,ja?JapanesePlay.hand(pick,user,result):"我出"+hands[pick]+"，你出"+hands[user]+"。"+skin.line(result),now);
                }
            }
            if(invite.equals("gift")&&(tap||q.matches("打开|拆开|拆开看看|拆礼物|打开看看|看看|是什么|好|open|openit|開ける|開けて|開けてみる|あけて|見せて|うん"))){
                String surprise=new String[]{"flower","stars","heart","mail"}[dice.nextInt(4)];
                answered(m,false);reward("gift");invite="";ignores=0;previous="gift";interest=now+45000;
                return answer(skin,surprise,ja?JapanesePlay.line(surprise):skin.line(surprise),now);
            }
            if(invite.equals("ball")&&(tap||q.matches("接住了?|接到了?|接球|传回来|传给你|扔回来|还给你|给你|catch|gotit|取った|取れた|受け取った|つかまえた|キャッチ|投げ返す|どうぞ"))){
                answered(m,false);reward("ball");ignores=0;rounds++;expires=now+18000;
                if(rounds>=3){
                    invite="";previous="ball";interest=now+45000;
                    return answer(skin,"highfive",ja?"三往復！　ハイタッチしよう。":skin.reply("ballDone","来回三次啦，击个掌！"),now);
                }
                pending=context="ball";showBy=now+40000;remember=now+90000;
                return new LocalActions.Answer(ja?(rounds==1?"ナイスキャッチ！　もう一回。":"これで最後。いくよ！"):rounds==1?skin.reply("ballAgain","接得好，再来一次！"):skin.reply("ballLast","最后一球，接好啦！"),skin.pose("ball"));
            }
        }
        if(tap)return null;
        if(!previous.isEmpty()&&now<interest&&q.matches("再来|再来一[次局回]|再玩一次|再来一个|再玩一局|again|onemoretime|もう一回|もう一度"))return answer(skin,previous,ja?JapanesePlay.line(previous):"",now);
        if(!invite.isEmpty()){clearQuestion();previous="";why="";}
        if(q.matches(".*(?:别|不要|不用|不许|取消|不想|不需要|dont|stop).*"))return null;
        String icon=ActionBook.requested(q);
        if(!icon.isEmpty()){
            int kind=ActionBook.labels.get(icon);String id=skin.forIcon(kind,0);
            if(id.equals("none"))return answer(skin,id,"",now);
            if(id.equals("rice")&&(Roles.fed(m.context)||m.prefs.getLong("noRice36",0)>System.currentTimeMillis()))
                return answer(skin,"look","现在先不吃啦。",now);
            if(!HomeGuide.connected()||!FloatPet.on){
                String unavailable=!HomeGuide.connected()?"桌面图标互动还没开启。":"桌宠还没开启。";
                if(id.equals("bonk"))return answer(skin,id,unavailable+"先在这里练两拳。",now);
                return answer(skin,id.equals("rice")?"curious":id,unavailable+"我先在这里比划一下。",now);
            }
            goal=kind;alias=icon.hashCode();targetBy=now+30000;
            return new LocalActions.Answer("好，我去当前桌面找找。",8);
        }
        String action=ja?JapanesePlay.command(q):"";
        if(action.isEmpty())action=ActionBook.command(raw);
        // Optional character-specific wording can only select a catalog action
        // on an exact match, never a substring in conversation or a note.
        if(action.isEmpty())action=skin.direct.optString(q,"");
        if(action.isEmpty())return null;
        if(raw.contains("提醒")||raw.contains("记住")||raw.contains("文件"))return null;
        previous="";ignores=0;forgetPlan();reward(skin.resolve(action));
        return answer(skin,action,ja?JapanesePlay.line(skin.resolve(action)):"",now);
    }
    void after(PetMind m,String q,int mood){
        long now=SystemClock.elapsedRealtime();pause(now);
        Roles.Role role=Roles.current(m.context);
        q=role.stripCall(q.trim());
        if(responded){responded=false;return;}
        if(question!=null&&(m.facts.handled||!pending.isEmpty()))clearQuestion();
        if(Conversation.changeTopic(q)||Conversation.listen(q)||q.matches("(?s).*(不用了|别再|先不要|不要了|算了|别问|不想玩|好多了|好些了|已经好|没事了|不用茶|不需要|别提|说完了|我想静静|让我静静|别打扰|别闹|先忙|赶作业|在开会).*")){
            calm(now);clearQuestion();why="";return;
        }
        if(!follow.isEmpty()&&!q.matches("(?:嗯+|哦+|唔+|好[的呀啊]?|谢谢你?|在呢|对呀|是啊|还在听吗|然后呢|你还在吗)[。，！!？?～~… ]*"))forgetPlan();
        if(m.facts.handled||requested(now)||q.startsWith("仅保存")||m.prefs.getLong(Presence.MUTE,0)>System.currentTimeMillis())return;
        String feel=ActionBook.feeling(q);
        if(feel.equals("comfort")||feel.equals("sleep"))settleUntil=now+(feel.equals("comfort")?180000:540000);
        ActionBook.Skin skin=role.skin;
        if(skin.quietOnCare&&(mood==3||feel.equals("comfort")||pending.equals("comfort"))){
            calm(now);clearQuestion();previous="";
            if(!feel.equals("comfort"))return;
        }
        String scene=skin.resolve(feel);
        if(scene.equals("none"))return;
        if(pending.isEmpty()){pending=scene;showBy=now+40000;}
        if(feel.equals("comfort")||feel.equals("stars")||feel.equals("hello")||feel.equals("sleep")){
            String tail=feel.equals("comfort")?"tea":feel.equals("stars")?"flower":feel.equals("hello")?"heart":"firefly";
            JSONObject rhythm=skin.spec.optJSONObject("rhythm");
            JSONObject custom=rhythm==null?null:rhythm.optJSONObject("follow");
            String next=skin.resolve(custom==null?tail:custom.optString(feel,tail));
            if(next.equals("none")||CarePreferences.avoid(m,next))return;
            follow=next;
            followAt=now+40000+dice.nextInt(21000);due=followAt;
        }
    }
    private void rememberShown(String action,String description,long now){
        dropActivity();
        context=action;why=description;remember=now+90000;
    }
    // Contact updates conversational memory only. It must not advance the
    // autonomous performance scheduler, drain energy twice or start an offer.
    void contact(String scene,int hit,long now){
        String detail;
        switch(scene){
            case "dance":detail="刚才跟着你拍手的节奏跳舞呢。";break;
            case "bubble":detail="刚才在吹泡泡。";break;
            case "highfive":detail="刚才伸出手，想和你击掌。";break;
            case "heart":detail="刚才给你比了个心。";break;
            default:detail=hit==11?"刚才你摸了摸我的头。":hit==3?"刚才你碰了碰我的手。":"刚才你轻轻碰了我一下。";
        }
        rememberShown(scene.isEmpty()?"contact":scene,detail,now);
    }
    void poseShown(int pose,long now){
        if(awaiting(now))return;
        switch(pose){
            case Roles.EAT:rememberShown("rice","刚刚在吃饭。",now);break;
            case 12:rememberShown("robot","刚刚在抱小机器人。",now);break;
            case 10:rememberShown("rest","刚刚坐下来歇了一会儿。",now);break;
            case Roles.STAND:rememberShown("stand","刚刚站起来了。",now);break;
            case 14:rememberShown("palm","刚才向你伸出了手。",now);break;
            case 15:rememberShown("yawn","刚才打了个哈欠。",now);break;
            case 13:rememberShown("wall","刚才在屏幕边上歇着。",now);break;
        }
    }
    void seen(String act,long now){
        effort.performed(act,now);
        privateAt=now+10200+dice.nextInt(3400);
        rememberShown(act,"",now);
        beforeLast=earlier;earlier=last;last=act;
        if(act.equals("bonk")||act.equals("touch")||act.equals("rice")){
            nextBeat=act.equals("bonk")?"tidy":act.equals("rice")?"pleased":"glance";
            beatAt=now+(act.equals("rice")?7500:4300);
        }
    }
    void resume(PetMind m,long now){
        InviteGap.clear(m.prefs,Roles.current(m.context));
        m.prefs.edit().remove(Presence.MUTE).apply();
        settleUntil=0;notice=walkAfter=0;ignores=0;due=now+17000;firstAsk=now+30000;
    }
    boolean show(FloatPet s,long now){
        if(pending.isEmpty())return false;
        if(now>=showBy||ChatPortrait.fixed(s)){pending="";return false;}
        if(s.hidden||s.touch.drag||s.sprite.striding||s.sprite.dizzy||s.walk.running()||s.sprite.mode==17)return false;
        String a=s.sprite.role.skin.resolve(pending);pending="";
        if(a.equals("none"))return false;
        if(invite.isEmpty()&&interactive(s.sprite.role.skin,a))invite(a,now);
        s.sprite.scene(a,pick);
        if(!a.equals(s.sprite.performance))return false;
        String detail=sameActivity(s.sprite.role,now)&&a.equals(activity.then)?activity.ending:"";
        seen(a,now);if(question!=null&&question.action.equals(a))why=question.why;
        else if(!detail.isEmpty())why=detail;
        s.walk.next=Math.max(s.walk.next,now+14000);
        if(!finishCue.isEmpty()){
            nextBeat=finishCue;finishCue="";beatAt=now+s.sprite.duration+1100;
        }
        return true;
    }
    String select(ActionBook.Skin skin,int hour,int energy,boolean canAsk){
        return select(skin,hour,energy,canAsk,"");
    }
    private String select(ActionBook.Skin skin,int hour,int energy,boolean canAsk,String avoid){
        String period=ActionBook.period(hour,energy);
        JSONArray a=ActionBook.periods.optJSONArray(period);
        ArrayList<String> pool=new ArrayList<>();
        String fallback="none";
        for(int i=0;a!=null&&i<a.length();i++){
            String id=skin.resolve(a.optString(i));
            if(id.equals("none")||interactive(skin,id)&&(!canAsk||id.equals(avoid)))continue;
            if(fallback.equals("none")||!id.equals(last))fallback=id;
            if(id.equals(last)||id.equals(earlier)||id.equals(beforeLast))continue;
            if(!pool.contains(id))pool.add(id);
        }
        if(skin.offers()&&canAsk&&index%3==0&&!period.equals("night")&&!period.equals("tired")){
            ArrayList<String> asks=new ArrayList<>();
            for(int i=0;i<invitations.length;i++){
                String id=skin.resolve(invitations[i]);
                if(!id.equals(last)&&!id.equals(earlier)&&!id.equals(avoid)&&interactive(skin,id))
                    for(int j=0;j<=likes[i];j++)asks.add(id);
            }
            if(!asks.isEmpty())return asks.get(dice.nextInt(asks.size()));
        }
        return pool.isEmpty()?fallback:pool.get(dice.nextInt(pool.size()));
    }
    Motive interests(FloatPet s){
        return interests(s,s.sprite.role);
    }
    boolean startQuestion(FloatPet s,Motive.Episode e,long now){
        return startQuestion(s,e,now,System.currentTimeMillis());
    }
    private boolean startQuestion(FloatPet s,Motive.Episode e,long now,long wall){
        preparing=null;
        // She may make tea for herself. Don't invite someone who dislikes
        // tea to drink it, even if they changed their mind during the intro.
        if(CarePreferences.avoid(s.mind,e.left.action)||CarePreferences.avoid(s.mind,e.right.action)){
            due=now+18000;return false;
        }
        s.sprite.scene(e.action);
        if(!e.action.equals(s.sprite.performance))return false;
        seen(e.action,now);interests(s).remember(e);invite(e.action,now);question=e;why=e.why;
        // Only a visible, actionable turn counts toward the interruption budget.
        index++;invitationsMade++;due=expires;spoken=now;notice=now+210000;
        s.walk.next=Math.max(s.walk.next,expires);s.hint(e.prompt);opening(s,wall);
        return true;
    }
    // Work on something independently of the invitation timer. A pending
    // answer remains valid while the character sits down or returns to a book.
    boolean alone(FloatPet s,long now,int hour,boolean quiet,boolean reading){
        if(now<privateAt||reading||now<settleUntil||preparing!=null||question!=null&&question.shared&&awaiting(now)||
            !follow.isEmpty()||!nextBeat.isEmpty()||s.sprite.still.active()||!s.sprite.settled())return false;
        boolean late=hour<8||hour>=22;
        if(quiet&&(!late||Presence.systemQuiet(s.mind)))return false;
        Sprite actor=s.sprite;
        Motive shelf=interests(s);
        int energy=effort.value(s,now);
        Motive.Pastime first=!pairedEnd&&sameActivity(actor.role,now)&&answerBy==0&&!awaiting(now)?activity:null;
        Motive.Pastime item=shelf.ending(first,hour,energy);
        boolean linked=item!=null&&!CarePreferences.avoid(s.mind,item.action);
        if(!linked)item=shelf.next(last,hour,energy,dice);
        if(item==null){privateAt=now+12000;return false;}
        int length=item.min+dice.nextInt(item.max-item.min+1);
        String act=item.action;
        if(!actor.performance.isEmpty())actor.stopScene();
        if(item.pose!=0){
            // Real cel poses, including the seated hold and the companion.
            // A bound skin that only maps the slot to breathing must skip it.
            if(actor.atlas==null){privateAt=now+3500;return false;}
            actor.show(item.pose,length);
        }else{
            actor.startScene(act,now,length,false,false,0);
            if(!act.equals(actor.performance)){privateAt=now+3500;return false;}
            length=actor.still.active()?actor.still.length:actor.duration;
        }
        String line=linked?first.ending:item.why;
        if(linked)shelf.consume(item);
        if(!awaiting(now)){
            seen(act,now);why=line;
        }else{
            // Do not replace the spoken subject or consume an outstanding choice.
            beforeLast=earlier;earlier=last;last=act;effort.performed(act,now);
        }
        long end=now+length;
        boolean pair=!linked&&!late&&!awaiting(now)&&shelf.ending(item,hour,energy)!=null;
        dropActivity();
        activity=item;pairedEnd=linked;description=line;visibleUntil=end+28000;
        nextBeat=item.tail;beatAt=end+1500+dice.nextInt(2100);
        privateAt=end+(pair?4600:late?11500:8300)+dice.nextInt(3700);
        s.walk.next=Math.max(s.walk.next,end+1800);
        return true;
    }
    // Use an existing invitation slot, and only while the object can still
    // be seen. Leave the gesture and its clock alone when opening the bubble.
    private boolean offerCurrent(FloatPet s,long now,long wallTime,int hour,boolean quiet){
        if(quiet||hour<8||hour>=22||!introduced||due==0||now<due||now<notice||now<firstAsk||
           now<settleUntil||!invite.isEmpty()||!follow.isEmpty()||preparing!=null||answerBy!=0||
           invitationsMade%3==2||!sameActivity(s.sprite.role,now)||activity.pose!=0||
           s.sprite.startEffect+s.sprite.duration-now<650||!s.displays(activity,now)||FloatPet.pageVisible())return false;
        int energy=effort.value(s,now);
        if(energy<38||!activity.fits(hour,energy))return false;
        InviteGap gap=InviteGap.read(s.prefs,s.sprite.role,wallTime);
        if(wallTime<gap.until||gap.action.equals(activity.action))return false;
        Motive.Episode scene=available(s.mind,now);
        if(scene==null||scene==motives.last||scene==motives.prior||scene.interest<0)return false;
        share(scene,now);invitationsMade++;notice=now+210000;
        s.walk.next=Math.max(s.walk.next,expires);
        s.hint(scene.prompt);opening(s,wallTime);return true;
    }
    boolean idle(FloatPet s,long now,long wallTime,int hour,boolean quiet){
        if(requested(now)||s.hidden||s.touch.held||s.gatePress||s.voice.working()||s.mind.busy||s.mind.testing||s.own||
            s.walk.running()||s.bubble.getVisibility()==View.VISIBLE||s.sprite.dizzy||s.sprite.striding||s.sprite.leaving||
            ChatPortrait.fixed(s)||s.prefs.getLong(Presence.MUTE,0)>wallTime||s.sprite.mode!=0&&s.sprite.mode!=13)return false;
        // An offscreen or delayed draw must not strand a departed wall pose
        // on frame zero. Use the same deadline as Sprite.onDraw.
        if(s.sprite.mode==13&&!s.sprite.performance.isEmpty()&&!s.sprite.performing(now)&&
                !s.sprite.still.active())s.sprite.stopScene();
        if(s.sprite.mode==13&&s.sprite.frame<3&&!(s.sprite.frame==2&&s.sprite.role.allowed[Roles.EAT]&&Roles.fed(s)))return false;
        if(!pending.isEmpty()||s.sprite.still.resting()||s.sprite.still.held())return false;
        if(s.sprite.performing(now))return offerCurrent(s,now,wallTime,hour,quiet);
        // System DND may have been enabled during a delayed gesture.
        // Cancel it instead of holding it for a burst after DND ends.
        if(quiet&&(now>=due||!follow.isEmpty()||!nextBeat.isEmpty()||preparing!=null)&&Presence.systemQuiet(s.mind)){
            forgetPlan();due=now+15000;return false;
        }
        // Autonomous plans yield to a gesture already in progress. User input
        // uses the immediate path and can still interrupt it.
        if(s.sprite.still.active())return false;
        if(!follow.isEmpty()&&now>followAt+300000)forgetPlan();
        if(due==0){
            introduced=true;privateAt=now+3800+dice.nextInt(3000);
            firstAsk=now+Math.max(27000,45000-s.mind.bond()*180)+dice.nextInt(13000);
            due=quiet?now+45000+dice.nextInt(20000):firstAsk;return false;
        }
        boolean reading=FloatPet.pageVisible();
        if(!invite.isEmpty()&&!awaiting(now)){
            if(question!=null)s.mind.care.closed(question,now,true);
            String finish=question==null?"breathe":question.idle;
            boolean recent=now-expires<30000;
            if(spontaneous||question==null||!question.shared&&question.calls.isEmpty()){
                ignores=Math.min(3,ignores+1);notice=now+ignores*300000L;
            }
            if(spontaneous)InviteGap.record(s.prefs,s.sprite.role,invite,wallTime,ignores*300000L,ignores);
            clearQuestion();
            walkAfter=now+45000;nextBeat="";due=now+22000+dice.nextInt(19000);privateAt=now+7300;
            if(!recent||quiet||reading)return false;
            if(!s.sprite.performance.isEmpty())s.sprite.stopScene();
            if(!s.sprite.still.recent(finish,now)&&s.sprite.cue(finish))return true;
            return !finish.equals("breathe")&&s.sprite.cue("breathe");
        }
        if(!nextBeat.isEmpty()&&now>=beatAt){
            String cue=nextBeat;nextBeat="";
            if(!reading&&now>=settleUntil&&now-beatAt<9500&&
                    (!quiet||(hour<8||hour>=22)&&!Presence.systemQuiet(s.mind))&&
                    !s.sprite.still.recent(cue,now)&&s.sprite.cue(cue))return true;
        }
        if(awaiting(now)||now<due)return alone(s,now,hour,quiet,reading);
        ActionBook.Skin skin=s.sprite.role.skin;
        int energy=effort.value(s,now);
        boolean canAsk=!quiet&&!reading&&hour>=8&&hour<22&&energy>=38&&now>=notice&&now>=settleUntil&&now>=firstAsk;
        String avoid="";
        if(canAsk){
            InviteGap gap=InviteGap.read(s.prefs,s.sprite.role,wallTime);
            canAsk=wallTime>=gap.until;
            avoid=gap.action;
        }
        JSONObject profile=skin.spec.optJSONObject("rhythm");
        if(profile==null)profile=new JSONObject();
        boolean reply=!follow.isEmpty()&&now>=followAt&&now<followAt+300000;
        if(!reply&&!follow.isEmpty()&&now<followAt){due=followAt;return false;}
        boolean trySmall=introduced;introduced=true;
        if(preparing!=null){
            Motive.Episode e=preparing;preparing=null;
            if(!reply&&canAsk&&now-prepareAt<12000&&motives!=null&&motives.role==s.sprite.role&&motives.japanese==Lang.ja(s))
                return startQuestion(s,e,now,wallTime);
        }
        if(!reply&&trySmall&&!canAsk&&energy>=32&&!quiet&&!reading&&now>=settleUntil&&!interests(s).solo.isEmpty()){
            due=now+18000+dice.nextInt(8000);
            return alone(s,now,hour,false,false);
        }
        if(!reply&&canAsk&&trySmall&&invitationsMade%3!=2){
            Motive.Episode e=interests(s).pick(dice,hour,Roles.fed(s),
                s.prefs.getLong("noRice36",0)<=wallTime,Vitals.mood(s),last,avoid);
            if(e!=null){
                String intro=e.action.matches("book|mail|flower")?"tidy":"glance";
                if(!s.sprite.still.recent(intro,now)&&s.sprite.cue(intro)){
                    preparing=e;prepareAt=due=now+3200+dice.nextInt(1250);return true;
                }
                return startQuestion(s,e,now,wallTime);
            }
        }
        if(!reply&&trySmall){
            boolean late=hour>=22||hour<8;
            if(!late)quietNaps=0;
            boolean tired=quiet||late||energy<32;
            int reserve=profile.optInt("quietPercent",55);
            boolean canRest=s.sprite.still.sheet()!=null||s.sprite.bones.quad!=null||s.sprite.bones.canDoze();
            if(tired&&!canRest&&!reading&&now>=settleUntil){
                due=now+57000+dice.nextInt(20000);
                return alone(s,now,hour,quiet,false);
            }
            if(tired||reading||now<settleUntil||dice.nextInt(100)<reserve){
                boolean deep=late&&quietNaps>=2;
                String cue=now<settleUntil?"breathe":deep?"sleep":tired?(dice.nextBoolean()?"sleep":"rest"):reading?"glance":
                    energy<53?"rest":dice.nextBoolean()?"wonder":"tidy";
                if(s.sprite.still.recent(cue,now)){due=now+12800;return false;}
                if((!ActionBook.actions.has(cue)||skin.resolve(cue).equals(cue))&&s.sprite.cue(cue)){
                    if(cue.equals("sleep")||cue.equals("rest")){
                        if(late)quietNaps=Math.min(2,quietNaps+1);
                        if(deep)s.sprite.still.linger(45000+dice.nextInt(60001));
                        s.sprite.still.recovery=effort;
                        dropActivity();
                        rememberShown(cue,skin.reply("nap","刚刚在打盹呢。"),now);
                        remember+=s.sprite.still.length;
                        privateAt=now+s.sprite.still.length+6500+dice.nextInt(3700);
                    }
                    due=now+(tired?62000:17000)+dice.nextInt(tired?59000:26000);
                    if(deep&&s.sprite.still.nap())due=now+s.sprite.still.length+25000+dice.nextInt(32000);
                    s.walk.next=Math.max(s.walk.next,now+12000);
                    if(!tired&&now>=settleUntil&&cue.equals("wonder")){nextBeat="pleased";beatAt=now+3500+dice.nextInt(2300);}
                    return true;
                }
            }
        }
        // A suppressed or unavailable resting cue is not permission to fall
        // back to a bright performance while listening to a difficult story.
        if(!reply&&(now<settleUntil||reading)){due=now+20000;return false;}
        String act=reply?skin.resolve(follow):select(skin,hour,energy,canAsk,avoid);
        follow="";index++;
        due=now+(quiet?72000:profile.optInt("gapMs",35000))+dice.nextInt(29000);
        if(act.equals("none")||interactive(skin,act)&&!canAsk||CarePreferences.avoid(s.mind,act))return false;
        seen(act,now);
        s.sprite.scene(act);s.walk.next=Math.max(s.walk.next,now+14000);s.quiet=now+32000;
        JSONObject tails=profile.optJSONObject("after");
        nextBeat=tails==null?"":tails.optString(act,"");beatAt=now+s.sprite.duration+1400+dice.nextInt(3000);
        if(interactive(skin,act)&&canAsk){
            invitationsMade++;invite(act,now);s.walk.next=Math.max(s.walk.next,expires);notice=now+210000;
            JSONObject offers=profile.optJSONObject("offers");
            JSONArray lines=offers==null?null:offers.optJSONArray(act);
            String line=lines==null||lines.length()==0?skin.line(act):lines.optString(dice.nextInt(lines.length()));
            s.hint(Lang.ja(s)?JapanesePlay.line(act):line);spoken=now;opening(s,wallTime);
        }else if(!quiet&&!reading&&reply&&now-spoken>42000){
            spoken=now;s.hint(Lang.ja(s)?JapanesePlay.line(act):act.equals("tea")?profile.optString("tea","给你留了一杯热的。歇一会儿吧。"):skin.line(act));
        }
        return true;
    }
}
