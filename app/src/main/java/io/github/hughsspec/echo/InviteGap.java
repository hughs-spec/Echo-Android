package io.github.hughsspec.echo;

import android.content.SharedPreferences;

// One short-lived record per role. It contains a catalog action and timing
// only. A reboot loses elapsedRealtime, so persist a bounded wall-clock gap.
final class InviteGap {
    private static final long DAY=86400000L;
    private static final InviteGap EMPTY=new InviteGap("",0,0);
    final String action;
    final long until;
    final int misses;
    private InviteGap(String a,long edge,int n){action=a;until=edge;misses=n;}
    private static String key(Roles.Role role){return "invite61."+role.id;}
    static void clear(SharedPreferences prefs,Roles.Role role){prefs.edit().remove(key(role)).apply();}
    static InviteGap read(SharedPreferences prefs,Roles.Role role,long wall){
        String row=prefs.getString(key(role),"");
        if(row==null||row.isEmpty())return EMPTY;
        String[] parts=row.split("\\|",-1);
        if(parts.length==4)try{
            long at=Long.parseLong(parts[1]),hold=Long.parseLong(parts[2]);
            int n=Integer.parseInt(parts[3]);
            if(at>=0&&at<=wall&&wall-at<DAY&&hold>=0&&hold<=945000&&n>=0&&n<=3)
                return new InviteGap(parts[0],at+hold,n);
        }catch(NumberFormatException ignored){}
        // Expiry and a backwards clock both invalidate the hint.
        clear(prefs,role);return EMPTY;
    }
    static void record(SharedPreferences prefs,Roles.Role role,String action,long wall,long hold,int misses){
        if(!action.matches("[a-zA-Z0-9_-]{1,48}"))return;
        prefs.edit().putString(key(role),action+"|"+wall+"|"+hold+"|"+misses).apply();
    }
}
