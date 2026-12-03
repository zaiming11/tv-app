package cn.localvideo.tv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** The original LocalVideo catalog schema, bundled fallback, refresh origin and public/locked access. */
final class TvCatalog {
    private static final String URL="https://localcinema-zaiming11.netlify.app/tvbox/resources.json";
    private final Context ctx;private final SharedPreferences prefs;
    static final class Item {
        final String name,url,status;final boolean visible;
        Item(String n,String u,String s,boolean v){name=n;url=u;status=s;visible=v;}
    }
    TvCatalog(Context c){ctx=c.getApplicationContext();prefs=ctx.getSharedPreferences("tvbox_catalog",0);}
    boolean unlocked(){return prefs.getBoolean("unlocked",false);}
    boolean unlock(String value){try(InputStream in=ctx.getAssets().open("catalog-access.sha256")){
        if(!MessageDigest.isEqual(TvEngine.hash(value).getBytes("UTF-8"),TvEngine.read(in,"UTF-8").trim().getBytes("UTF-8")))return false;
        prefs.edit().putBoolean("unlocked",true).apply();return true;
    }catch(Exception e){return false;}}
    void lock(){prefs.edit().remove("unlocked").apply();}
    private static ArrayList<Item> parse(String raw)throws Exception{
        if(raw.length()>256*1024)throw new IOException("资源清单文件过大");JSONObject d=new JSONObject(raw.replaceFirst("^\ufeff",""));
        JSONArray a=d.optJSONArray("resources");if(d.optInt("schemaVersion")!=1||a==null||a.length()==0||a.length()>300)throw new IOException("资源清单格式不正确");
        ArrayList<Item> result=new ArrayList<>();HashSet<String> seen=new HashSet<>();
        for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);String name=r.optString("name").trim(), url=r.optString("url").trim(), normalized=TvData.http(url,"");
            if(name.isEmpty()||name.length()>120||url.length()>4096||normalized.isEmpty()||url.matches(".*[\\x00-\\x20].*")||!seen.add(normalized))throw new IOException("资源清单包含无效或重复的地址");
            result.add(new Item(name,normalized,TvData.first(TvData.obj(r.opt("validation")).optString("label"),"未验证"),r.optBoolean("public",false)));
        }return result;
    }
    ArrayList<Item> items(){
        ArrayList<Item> result=new ArrayList<>();String cache=prefs.getString("catalog","");
        if(!cache.isEmpty())try{result=parse(cache);}catch(Exception ignored){}
        if(result.isEmpty())try(InputStream in=ctx.getAssets().open("resource-catalog.json")){result=parse(TvEngine.read(in,"UTF-8"));}catch(Exception ignored){}
        if(!unlocked()){Iterator<Item> i=result.iterator();while(i.hasNext())if(!i.next().visible)i.remove();}return result;
    }
    void refresh()throws Exception{
        String text=TvEngine.request(URL+"?t="+System.currentTimeMillis(),new JSONObject()).text;parse(text);prefs.edit().putString("catalog",text).apply();
    }
}
