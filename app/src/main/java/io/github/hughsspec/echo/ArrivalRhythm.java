package io.github.hughsspec.echo;

import org.json.JSONArray;
import org.json.JSONObject;

/** Rotate authored gestures for a visit. The only evidence of feedback is a
 * private, locally authored answer to that exact visit. Never read the user's
 * old words, search arbitrary conversations or save a separate mood profile. */
final class ArrivalRhythm {
    private static final long WEEK=7L*86400000;
    static final String[] VISIT={"","Again","Soft","Quiet","Gentle","Together","Rest","Bright"};
    static final String[] ANSWER={"","Again","Soft","Warm","Calm"};
    private static final String[] MOODS={"tired","low","joy"};
    private static final String[] REPLIES={"recovered","still","share","celebrate","space"};

    private static boolean local(JSONObject row,int role){
        return row!=null&&row.optInt("skin",-1)==role&&row.optBoolean("local")&&row.optBoolean("private")
            &&!row.optString("promptedBy").isEmpty()&&!row.has("file")&&!row.has("documentRefs")
            &&!row.optBoolean("external")&&!row.optBoolean("deleted")&&!row.optBoolean("tombstone");
    }
    private static int match(JSONObject config,String line,String[] options,boolean caller){
        if(config==null||line.isEmpty())return -1;
        for(int i=0;i<options.length;i++){
            String zh=config.optString("zh"+options[i]),ja=config.optString("ja"+options[i]);
            if(!zh.isEmpty()&&(caller?line.endsWith(zh):line.equals(zh))
                ||!ja.isEmpty()&&(caller?line.endsWith(ja):line.equals(ja)))return i;
        }
        return -1;
    }
    private static String track(JSONObject config,String suffix){
        return config.optString("scene"+suffix,config.optString("scene"));
    }
    private static boolean asks(String text){return text.indexOf('？')>=0||text.indexOf('?')>=0;}
    private static String response(JSONObject lines,JSONObject visit,JSONObject next,int role){
        if(!local(next,role)||next.optBoolean("arrival70")||
           !visit.optString("promptedBy").equals(next.optString("promptedBy")))return "";
        for(String key:REPLIES)
            if(match(lines.optJSONObject(key),next.optString("a"),ANSWER,false)>=0)return key;
        return "";
    }
    // A new disclosure is always required. Past visits can shape tone and
    // cadence but are never treated as fresh evidence of today's mood.
    static String visit(PetMind m,Roles.Role role,JSONArray rows,String key,String language,long now){
        JSONObject lines=role.dialogue.optJSONObject("homecoming");
        JSONObject pair=lines.optJSONObject(key);
        String lastScene="",olderScene="",lastReply="",priorKind="";
        boolean leaveSpace=false,asked=false;
        int count=0,day=Reunion.day(now,0);
        int[] age=new int[VISIT.length];
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject r=rows.optJSONObject(i);
            if(r==null||!r.optBoolean("arrival70")||r.optInt("skin",-1)!=role.id)continue;
            long at=r.optLong("at");
            if(at>now||Reunion.day(at,0)==day)return null;
            if(at<=0||now-at>WEEK||!local(r,role.id))continue;
            String a=r.optString("a");
            String reply=response(lines,r,rows.optJSONObject(i+1),role.id);
            if(count==0){lastReply=reply;asked=asks(a);}
            if(reply.equals("space")||count==0&&reply.isEmpty())leaveSpace=true;
            for(String kind:MOODS){
                JSONObject config=lines.optJSONObject(kind);
                int slot=match(config,a,VISIT,true);
                if(slot<0)continue;
                if(count==0){priorKind=kind;lastScene=track(config,VISIT[slot]);}
                if(count==1)olderScene=track(config,VISIT[slot]);
                if(kind.equals(key)&&age[slot]==0)age[slot]=count+1;
                break;
            }
            count++;
        }
        if(count==0&&!CarePreferences.avoid(m,track(pair,"")))return "";
        boolean same=key.equals(priorKind);
        boolean tender=lastReply.equals("still")&&!key.equals("joy");
        boolean lighter=same&&(lastReply.equals("recovered")||lastReply.equals("celebrate"));
        int best=Integer.MIN_VALUE;
        String selected=null;
        int offset=(int)((day+role.id*3L+now/3600000L)&7);
        for(int j=0;j<VISIT.length;j++){
            int i=(j+offset)%VISIT.length;
            String suffix=VISIT[i],line=pair.optString(language+suffix);
            String scene=track(pair,suffix);
            if(line.isEmpty()||!role.skin.hasTrack(scene)||!scene.equals(role.skin.resolve(scene))
                    ||CarePreferences.avoid(m,scene))continue;
            if(asks(line)&&(leaveSpace||asked||tender||count==2))continue;
            if(leaveSpace&&scene.matches("comfort|touch|highfive"))continue;
            int score=age[i]==0?0:-160+age[i]*9;
            if(scene.equals(lastScene))score-=85;
            if(scene.equals(olderScene))score-=6;
            if(leaveSpace||tender){
                if(suffix.equals("Rest"))score+=54;
                if(suffix.equals("Together"))score+=40;
                if(suffix.equals("Gentle"))score+=32;
                if(scene.matches("look|firefly"))score+=9;
            }else if(lighter&&suffix.equals("Bright"))score+=55;
            else if(lighter&&suffix.equals("Gentle"))score+=35;
            else if(same&&lastReply.equals("share")&&suffix.equals("Together"))score+=44;
            if(score>best){best=score;selected=suffix;}
        }
        return selected;
    }
    static String answer(Roles.Role role,JSONArray rows,String key,long now){
        if("space".equals(key))return "";
        JSONObject pair=role.dialogue.optJSONObject("homecoming").optJSONObject(key);
        if(pair==null)return "";
        int[] age=new int[ANSWER.length];
        int visits=0;
        String last="",current="";
        for(int i=rows.length()-1;i>0;i--){
            JSONObject row=rows.optJSONObject(i);
            if(i==rows.length()-1&&local(row,role.id)&&row.optBoolean("arrival70")){
                JSONObject lines=role.dialogue.optJSONObject("homecoming");
                for(String kind:MOODS){
                    JSONObject cfg=lines.optJSONObject(kind);
                    int slot=match(cfg,row.optString("a"),VISIT,true);
                    if(slot>=0){current=track(cfg,VISIT[slot]);break;}
                }
            }
            if(!local(row,role.id)||row.optBoolean("arrival70")||row.optLong("at")>now||now-row.optLong("at")>WEEK)continue;
            JSONObject previous=rows.optJSONObject(i-1);
            if(!local(previous,role.id)||!previous.optBoolean("arrival70")||
                    !row.optString("promptedBy").equals(previous.optString("promptedBy")))continue;
            int slot=match(pair,row.optString("a"),ANSWER,false);
            if(slot<0)continue;
            if(visits++==0)last=track(pair,ANSWER[slot]);
            if(age[slot]==0)age[slot]=visits;
        }
        if(visits==0&&!current.equals(track(pair,"")))return "";
        String use="";
        int best=Integer.MIN_VALUE;
        for(int offset=0;offset<ANSWER.length;offset++){
            int i=(offset+role.id+visits)%ANSWER.length;
            String suffix=ANSWER[i];
            String gesture=track(pair,suffix);
            if(pair.optString("zh"+suffix).isEmpty()||pair.optString("ja"+suffix).isEmpty()
                ||!role.skin.hasTrack(gesture)||!gesture.equals(role.skin.resolve(gesture)))continue;
            int score=age[i]==0?0:-110+age[i]*11;
            if(last.equals(gesture))score-=34;
            if(current.equals(gesture))score-=24;
            if("still".equals(key)&&suffix.equals("Calm"))score+=12;
            if(score>best){use=suffix;best=score;}
        }
        return use;
    }
}
