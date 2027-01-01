package io.github.hughsspec.echo;

import org.json.JSONArray;
import org.json.JSONObject;

// The session stores only touch rhythms. Each skin defines its pose vocabulary,
// lines and timing under contactStyle; an unconfigured skin stays quiet.
final class TouchFeel {
    static final class Reaction {
        final int pose,mood;
        final String scene,line,context;
        Reaction(int pose,String scene,int mood,String line,String context){
            this.pose=pose;this.scene=scene;this.mood=mood;this.line=line;this.context=context;
        }
    }
    private static final int HEAD=11,HAND=3,BODY=12,FEET=10;
    private static final JSONObject EMPTY=new JSONObject();
    private Roles.Role owner;
    private int part,streak,rapid,replyIndex;
    private long lastAt,shyUntil,speakAt;
    private String lastLine="";
    private final java.util.IdentityHashMap<JSONArray,Integer> nextLine=new java.util.IdentityHashMap<>();
    // Called only after FloatPet's existing hunger, quiet and ten-minute checks.
    String begLine(Roles.Role role){
        if(role!=owner){reset();owner=role;}
        JSONArray lines=child(role.dialogue,"meal").optJSONArray("beg");
        if(lines==null||lines.length()==0)return "就一小碗……白米饭好不好？";
        return rotate(lines,"");
    }
    // A short, user-led exchange. No timers, activity history or autonomous
    // Play invitations: only another matching gesture advances the branch.
    private JSONObject waiting;
    private long until,inviteAgain;
    String scene="";
    void interrupt(){waiting=null;until=0;scene="";}
    boolean waiting(long now){
        if(now>=until)interrupt();
        return waiting!=null;
    }
    void brushed(Roles.Role role,long now){
        if(role!=owner||now<lastAt){reset();owner=role;}
        interrupt();
        if(now<shyUntil)return;
        JSONObject style=role.skin.spec.optJSONObject("contactStyle");
        if(style==null)return;
        waiting=style.optJSONObject("afterBrush");
        if(waiting!=null)until=now+child(style,"timing").optInt("linkMs",4500);
    }
    void reset(){
        owner=null;part=streak=rapid=replyIndex=0;
        interrupt();lastAt=shyUntil=speakAt=inviteAgain=0;lastLine="";
        nextLine.clear();
    }
    private static JSONObject child(JSONObject parent,String key){
        JSONObject o=parent.optJSONObject(key);
        return o!=null?o:EMPTY;
    }
    private String rotate(JSONArray lines,String avoid){
        int start=nextLine.getOrDefault(lines,0);
        for(int i=0;i<lines.length();i++){
            int index=(start+i)%lines.length();
            String line=lines.optString(index,"");
            if(line.isEmpty()||line.equals(avoid))continue;
            nextLine.put(lines,(index+1)%lines.length());
            return line;
        }
        return "";
    }
    private String say(JSONObject event,boolean fed,long now,int cooldown){
        if(now<speakAt)return "";
        JSONArray lines=fed?event.optJSONArray("fedLines"):null;
        if(lines==null)lines=event.optJSONArray("lines");
        if(lines==null||lines.length()==0)return "";
        for(int i=0;i<lines.length();i++){
            String line=lines.optString((replyIndex+i)%lines.length(),"");
            if(line.isEmpty()||line.equals(lastLine))continue;
            lastLine=line;speakAt=now+cooldown;
            replyIndex=(replyIndex+i+1)%lines.length();
            return line;
        }
        return "";
    }
    Reaction tap(Roles.Role role,int hit,long now,boolean seated,boolean wall,boolean fed,int energy,boolean canSpeak){
        return tap(role,hit,now,seated,wall,fed,energy,canSpeak,true);
    }
    Reaction tap(Roles.Role role,int hit,long now,boolean seated,boolean wall,boolean fed,int energy,boolean canSpeak,boolean participate){
        if(role!=owner||now<lastAt){reset();owner=role;}
        JSONObject style=role.skin.spec.optJSONObject("contactStyle");
        if(style==null)style=EMPTY;
        JSONObject timing=child(style,"timing"),events=child(style,"events");
        hit=child(style,"regions").optInt(String.valueOf(hit),hit==4?FEET:hit);
        String region;
        switch(hit){
            case HEAD:region="head";break;
            case HAND:region="hand";break;
            case BODY:region="body";break;
            case FEET:region="feet";break;
            default:interrupt();return new Reaction(0,"",0,"","");
        }
        int from=part;
        long gap=now-lastAt;
        boolean same=from==hit&&gap<timing.optInt("togetherMs",5500);
        boolean tired=energy<timing.optInt("lowEnergy",30);
        boolean afterPause=shyUntil!=0&&now>=shyUntil&&gap<timing.optInt("forgetMs",24000);
        if(now>=shyUntil)shyUntil=0;
        streak=same?streak+1:1;
        rapid=from!=0&&gap<timing.optInt("quickMs",1000)?rapid+1:1;
        part=hit;lastAt=now;
        int mood=hit==HEAD?5:hit==HAND?1:2;
        String cue=region;
        // Exploring different regions is distinct from rapidly poking one spot.
        boolean flinch=now<shyUntil||rapid>=timing.optInt("rapidLimit",6)
            ||(same&&streak>=timing.optInt("sameLimit",4)&&rapid>=3);
        if(flinch){
            cue=shyUntil==0?"shy":"shyAgain";
            shyUntil=now+timing.optInt("recoverMs",4500);mood=5;
        }else if(afterPause){
            streak=rapid=1;cue="relaxed";mood=0;
        }else if(tired&&hit!=HAND){
            cue=hit==FEET?"tiredFeet":streak==1?"tired":"tiredAgain";
            canSpeak&=streak==2;mood=4;
        }else if(hit==HAND&&from==HEAD&&gap<timing.optInt("linkMs",4500)&&!tired){
            cue="handAfterHead";mood=1;
        }else if(hit==HEAD){
            if(streak==2)cue="headAgain";
            else if(streak==3){cue="headThird";canSpeak&=rapid<3;}
            else if(streak>3)cue=streak%2==0?"headEven":"headOdd";
        }else if(hit==HAND&&streak%2==0){
            cue="handAgain";canSpeak&=streak==2&&rapid<2;
        }else if(hit==BODY&&streak>1){
            cue=streak==2?"bodyAgain":"bodyMore";
        }else if(hit==FEET&&streak%2==0){
            cue="feetAgain";canSpeak&=streak==2;
        }
        JSONObject base=child(events,region),event=events.optJSONObject(cue);
        if(event==null)event=base;
        if(participate&&!wall&&!seated&&!flinch&&!afterPause&&!tired){
            boolean linked=waiting(now);
            JSONObject beat=linked?waiting.optJSONObject(region):
                // A quick sweep across several regions should keep the
                // normal hand reaction. Begin a new exchange on a clear tap.
                cue.equals("hand")&&rapid==1&&now>=inviteAgain?style.optJSONObject("palmStory"):null;
            interrupt();
            if(beat!=null){
                String clip=role.skin.resolve(beat.optString("scene",""));
                // A palm must not silently commandeer an offered game or a
                // gift hit box. Unsupported tracks fall through to normal taps.
                if(role.skin.hasTrack(clip)&&Acting.offerCode(clip)==0){
                    if(!linked)inviteAgain=now+Math.max(6000,beat.optInt("cooldownMs",18000));
                    if(beat.has("hand")||beat.has("head")){
                        waiting=beat;until=now+timing.optInt("linkMs",4500);scene=clip;
                    }
                    String line=canSpeak?say(beat,fed,now,Math.max(4000,timing.optInt("speakMs",24000))):"";
                    return new Reaction(role.resolve(role.skin.pose(clip)),clip,beat.optInt("mood",1),line,beat.optString("context",""));
                }
            }
        }else interrupt();
        String what=event.optString("context",base.optString("context",""));
        String scene=event.optString("scene","");
        int pose=role.skin.contact(hit);
        if(event.has("pose"))pose=ActionBook.slot(event.optString("pose"));
        if(wall){pose=ActionBook.slot("wall");scene="";}
        else if(seated&&hit==FEET){pose=Roles.STAND;scene="";}
        else if(seated&&hit==HEAD){pose=0;scene="";}
        pose=role.resolve(pose);
        if(!scene.isEmpty()){
            scene=role.skin.resolve(scene);
            if(!role.skin.hasTrack(scene))scene="";
            else pose=role.resolve(role.skin.pose(scene));
        }
        String line="";
        if(canSpeak&&now>=speakAt){
            int cooldown=Math.max(4000,timing.optInt("speakMs",24000));
            JSONObject lines=role.dialogue.optJSONObject("touchLines");
            if(lines!=null&&style!=EMPTY&&!tired){
                // Wait for a second, unhurried tap against the edge. Rapid
                // head taps keep the silent lead-in and the fourth-tap break.
                String key=wall&&streak==2&&rapid==1&&!flinch?"wall":
                    fed&&cue.equals("bodyAgain")?"fedBody":cue;
                JSONArray choices=lines.optJSONArray(key);
                if(choices!=null)line=rotate(choices,lastLine);
            }
            if(line.isEmpty())line=say(event,fed,now,cooldown);
            else{lastLine=line;speakAt=now+cooldown;}
        }
        return new Reaction(pose,scene,mood,line,what);
    }
}
