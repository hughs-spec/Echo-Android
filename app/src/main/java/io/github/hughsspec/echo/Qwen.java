package io.github.hughsspec.echo;

import org.json.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class Qwen {
    static final String API=Community.CHAT;
    static final String MODEL="qwen3.7-flash";
    static final String[] MOODS={"平静","开心","好奇","安慰","困倦","害羞","陌生"};
    static final int[] ACTIONS={0,4,9,3,6,5,6};
    static final int KEEP=6;
    static JSONObject message(String role,String s)throws JSONException{
        return new JSONObject().put("role",role).put("content",s);
    }
    static String clip(String s,int n){
        if(s.length()<=n)return s;
        return s.substring(0,Character.isHighSurrogate(s.charAt(n-1))?n-1:n);
    }
    static JSONObject payload(String state,JSONArray turns,String input)throws JSONException{
        return payload(state,turns,input,null);
    }
    static final String SEARCH=Community.SEARCH;
    static JSONObject payload(String state,JSONArray turns,String input,Roles.Role role)throws JSONException{
        return payload(state,turns,input,role,false);
    }
    static JSONObject payload(String state,JSONArray turns,String input,Roles.Role role,boolean open)throws JSONException{
        int skin=role==null?0:role.id;
        String instructions=KnowledgeMode.personality(role,open);
        String behavior=Presence.PROMPT;
        if(role!=null&&!role.allowed[12])behavior=behavior.replace("[抱机器人]",role.allowed[4]?"[欢呼]":"").replace("只有明确提到小机器人时才抱它。","");
        if(role!=null&&role.allowed[Roles.EAT])behavior+="你只会在用户确实喂过饭后表示吃饱，不能自己编造进食。";
        if(role!=null&&!role.allowed[15])behavior=behavior.replace("[哈欠]","").replace("困的时候掩嘴打哈欠","困了就眯眼");
        int start=Conversation.start(turns,skin,input,System.currentTimeMillis());
        String tone=Conversation.tone(turns,start,skin,input);
        JSONArray messages=new JSONArray().put(message("system",instructions+behavior+Conversation.VOICE
                +Grounding.POLICY+"当前状态："+state+"。"+tone));
        for(int i=start;i<turns.length();i++){
            JSONObject t=turns.getJSONObject(i);
            if(!Conversation.eligible(t,skin))continue;
            messages.put(message("user",clip(Grounding.clean(t.getString("q")),500)));
            messages.put(message("assistant",clip(Grounding.clean(t.getString("a")),450)));
        }
        messages.put(message("user",clip(input,600)));
        return new JSONObject().put("messages",messages);
    }
    static final class Reply {
        final int mood;
        final String answer;
        int gesture=-1;
        String scene="";
        String when="",later="";
        Reply(String s)throws IOException{
            s=s.trim();int match=0;
            for(int i=0;i<MOODS.length;i++){
                String token="["+MOODS[i]+"]";
                if(s.startsWith(token)){match=i;s=s.substring(token.length()).trim();break;}
            }
            String[] moves={"静听","挥手","沉思","坐下","倾听","抱机器人","伸手","哈欠","低头","靠墙","起身","欢呼"};
            int[] codes={0,3,7,10,11,12,14,15,5,13,16,4};
            for(int i=0;i<moves.length;i++){
                String tag="["+moves[i]+"]";
                if(s.startsWith(tag)){gesture=codes[i];s=s.substring(tag.length()).trim();break;}
            }
            if(gesture<0&&s.startsWith("[")&&s.indexOf(']')==3){
                scene=Conversation.move(s.substring(1,3));
                if(!scene.isEmpty())s=s.substring(4).trim();
            }
            int tag=s.indexOf("【稍后");
            if(tag>=0){
                String suffix=s.substring(tag).trim();s=s.substring(0,tag).trim();
                java.util.regex.Matcher plan=java.util.regex.Pattern.compile("【稍后[|｜](半小时|今晚|明午|明晚|取消)[|｜]([^\\n【】]{1,32})】").matcher(suffix);
                if(plan.matches()&&!plan.group(2).matches(".*(\\d{4}|密码|诊断|地址|验证码|身份证|http|转账|支付|通话|你必须|收款|账户|自杀|伤害).*")){
                    when=plan.group(1);later=plan.group(2);
                }
            }
            s=s.replaceFirst("^(?:\\[[^\\]\\n]{1,12}\\]\\s*){1,3}","").trim();
            if(s.isEmpty())throw new IOException("empty reply");
            mood=match;answer=clip(s,1400);
        }
    }
    static Reply searchReply(JSONObject data,String content)throws Exception{
        JSONArray sources=data.optJSONArray("sources");
        java.util.LinkedHashSet<String> hosts=new java.util.LinkedHashSet<>();
        if(sources!=null)for(int i=0;i<sources.length()&&hosts.size()<3;i++){
            JSONObject source=sources.optJSONObject(i);
            if(source==null)continue;
            try{
                URL url=new URL(source.getString("url"));
                if("https".equals(url.getProtocol())&&url.getUserInfo()==null&&
                    url.getHost().matches("(?i)[a-z0-9.-]{1,110}\\.[a-z]{2,24}"))
                    hosts.add(url.getHost().replaceFirst("^www\\.",""));
            }catch(Exception invalid){/* Ignore malformed provider metadata. */}
        }
        if(hosts.isEmpty())return new Reply("[陌生][沉思]这次没查到能核实的来源，我先不乱猜。");
        Reply clean=new Reply(content);
        String answer=clean.answer.replaceAll("\\[(?:ref_)?[0-9]{1,3}\\]","").trim();
        return new Reply("["+MOODS[clean.mood]+"][沉思]"+clip(answer,930)+"\n来源："+String.join("、",hosts));
    }
    static final class ResponseError extends IOException {
        final int status;
        ResponseError(int code){status=code;}
    }
    static String explain(Exception e){
        if(e instanceof ResponseError){
            int c=((ResponseError)e).status;
            if(c==401||c==403)return "验证失败，请核对私人激活码或服务授权。";
            if(c==402)return "请在百炼控制台核对余额和服务状态。";
            if(c==404||c==400)return "请求未被接受，请核对服务配置。";
            if(c==429)return "请求过多或额度不足，请稍后再试并核对用量。";
            if(c>=500)return "千问服务暂时不可用，稍后再试。";
            return "请求未通过（"+c+"），请检查百炼配置。";
        }
        if(e instanceof SocketTimeoutException)return "等待超时，未自动重发。";
        if(e instanceof SSLException)return "安全连接失败，请核对网络和手机时间。";
        if(e instanceof UnknownHostException||e instanceof ConnectException)return "未连上百炼，请检查手机网络。";
        if(e instanceof JSONException)return "没有读到有效回复，请稍后重试。";
        return "连接或读取失败，未自动重发。";
    }
    interface Transport { Reply complete(String endpoint,String key,JSONObject request)throws Exception; }
    static class Http implements Transport {
        HttpsURLConnection open(URL url)throws Exception{return (HttpsURLConnection)url.openConnection();}
        public Reply complete(String endpoint,String key,JSONObject request)throws Exception{
            if(!Community.enabled()||(!API.equals(endpoint)&&!SEARCH.equals(endpoint)))throw new IOException("No relay configured");
            HttpsURLConnection c=open(new URL(endpoint));
            try{
                c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                c.setConnectTimeout(9000);c.setReadTimeout(35000);c.setRequestMethod("POST");c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                if(!API.equals(endpoint)&&!SEARCH.equals(endpoint))throw new IOException("invalid endpoint");
                if(SEARCH.equals(endpoint))c.setReadTimeout(46000);
                c.setRequestProperty("X-Echo-Key",key);
                byte[] raw=request.toString().getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(raw.length);
                try(OutputStream out=c.getOutputStream()){out.write(raw);}
                int status=c.getResponseCode();
                if(status!=200)throw new ResponseError(status);
                try(InputStream in=c.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                    int n;byte[] block=new byte[4096];
                    while((n=in.read(block))!=-1){
                        if(n+buf.size()>196608)throw new IOException("large response");
                        buf.write(block,0,n);
                    }
                    JSONObject data=new JSONObject(buf.toString("UTF-8"));
                    JSONObject m=data.getJSONArray("choices")
                        .getJSONObject(0).getJSONObject("message");
                    if(!(m.opt("content") instanceof String))throw new JSONException("empty");
                    if(!SEARCH.equals(endpoint))return new Reply(m.getString("content"));
                    return searchReply(data,m.getString("content"));
                }
            }finally{c.disconnect();}
        }
    }
}
