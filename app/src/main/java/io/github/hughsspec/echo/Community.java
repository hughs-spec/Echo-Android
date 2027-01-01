package io.github.hughsspec.echo;

/** Optional self-hosted chat relay. Configure both HTTPS routes in your own
 * build. End users supply their own activation code, never a provider secret. */
final class Community {
    static final String CHAT = "";
    static final String SEARCH = "";

    static boolean enabled(){
        if(CHAT.isEmpty()||SEARCH.isEmpty()||CHAT.equals(SEARCH))return false;
        try{
            java.net.URI a=new java.net.URI(CHAT), b=new java.net.URI(SEARCH);
            return valid(a)&&valid(b)&&a.getHost().equalsIgnoreCase(b.getHost())&&a.getPort()==b.getPort();
        }catch(java.net.URISyntaxException invalid){return false;}
    }
    private static boolean valid(java.net.URI u){
        return "https".equals(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&
            u.getRawQuery()==null&&u.getRawFragment()==null;
    }
    private Community(){}
}
