package cn.localvideo.tv;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import dalvik.system.DexClassLoader;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.math.BigInteger;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static cn.localvideo.tv.TvData.*;

/** Transport and Android Spider adapter. Plain HTTP/XML sites also work without the DEX host. */
final class TvEngine {
    private static final String BRIDGE_SHA="8f970c15973b2c5f455e5e8e1775fbf6b6a25a5132df176054e087869e5994f9";
    private static final String JS_SHA="5cce2f4fa593f1acaa50b613a1e35cba9ded90253258fcf6cb9aafd51047f395";
    private static final String PY_SHA="fb5f575f4db03fda8208f25708abb4ce0aca650afdf42033a31338d35383ca57";
    private static final AtomicInteger IDS=new AtomicInteger();
    private static Object bridge;
    private final Context app;
    TvEngine(Context c){app=c.getApplicationContext();}
    static final class Response {final String text,url; Response(String t,String u){text=t;url=u;}}
    private static Object call(Object host,String method,Class<?>[] types,Object...args)throws Exception{
        try{return host.getClass().getMethod(method,types).invoke(host,args);}catch(InvocationTargetException e){Throwable cause=e.getCause();throw new IOException(cause==null?e.getMessage():cause.getMessage(),cause);}
    }
    private Object host()throws Exception {
        if(Build.VERSION.SDK_INT<23)throw new IOException("这个功能需要 Android 6.0 或更新版本");
        synchronized(TvEngine.class){if(bridge!=null)return bridge;
            File dir=app.getDir("spider",0),lib=new File(dir,"bridge-"+BRIDGE_SHA.substring(0,16)+".jar");
            if(!lib.isFile()||!hash(lib).equals(BRIDGE_SHA)){
                File temp=File.createTempFile("bridge-",".jar",dir);
                try{
                    try(InputStream in=app.getAssets().open("tvbox-native/bridge.jar");FileOutputStream out=new FileOutputStream(temp)){
                        if(!temp.setReadOnly())throw new IOException("无法设置插件宿主文件为只读");byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
                    }
                    if(!hash(temp).equals(BRIDGE_SHA))throw new IOException("内置 TVBox 组件完整性校验失败");
                    if(lib.exists()&&!lib.delete()||!temp.renameTo(lib))throw new IOException("无法保存 TVBox 组件");
                }finally{if(temp.exists())temp.delete();}
            }
            Object obj=new DexClassLoader(lib.getAbsolutePath(),dir.getAbsolutePath(),null,app.getClassLoader()).loadClass("io.localvideo.tvbox.Bridge").newInstance();
            call(obj,"configure",new Class<?>[]{Context.class,String.class},app,dir.getAbsolutePath());
            call(obj,"configureJavascript",new Class<?>[]{String.class,String.class},"/android_asset/tvbox-js",JS_SHA);
            call(obj,"configurePython",new Class<?>[]{String.class,String.class},"/android_asset/tvbox-python",PY_SHA);bridge=obj;return obj;
        }
    }
    private static String hash(File file)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return String.format(Locale.ROOT,"%064x",new BigInteger(1,md.digest()));}
    static String hash(String s)throws Exception{return String.format(Locale.ROOT,"%064x",new BigInteger(1,MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"))));}
    private Object invoke(JSONObject payload,boolean request,long time)throws Exception{
        Object h=host();String id="tv-"+IDS.incrementAndGet();call(h,request?"enqueueRequest":"enqueue",new Class<?>[]{String.class,String.class},id,payload.toString());
        long until=SystemClock.elapsedRealtime()+time;while(SystemClock.elapsedRealtime()<until){
            String answer=(String)call(h,"poll",new Class<?>[]{String.class},id);
            if(!answer.isEmpty()){JSONObject result=new JSONObject(answer);if(result.optBoolean("ok"))return result.opt("body");throw new IOException(result.optString("error","TVBox 插件执行失败"));}
            Thread.sleep(120);
        }throw new IOException("站点等待超时，请重试或切换片源。");
    }
    JSONObject folder(String value,boolean restore)throws Exception {
        return obj(invoke(new JSONObject().put("action",restore?"localRestore":"localImport").put("args",new JSONObject().put(restore?"id":"uri",value)),true,45000));
    }
    static Response request(String address,JSONObject extra)throws Exception{
        String url=http(address,"");if(url.isEmpty())throw new IOException("只支持 HTTP 或 HTTPS 地址");
        JSONObject combined=merge(new JSONObject().put("User-Agent","okhttp/3.12.13"),extra);
        for(int jumps=0;jumps<6;jumps++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();h.setConnectTimeout(12000);h.setReadTimeout(14000);h.setInstanceFollowRedirects(false);
            for(Map.Entry<String,String> e:headers(combined).entrySet())h.setRequestProperty(e.getKey(),e.getValue());
            try{int code=h.getResponseCode();if(code>=300&&code<400){String n=http(h.getHeaderField("Location"),url);if(n.isEmpty())throw new IOException("接口重定向地址无效");URL a=new URL(url),b=new URL(n);if(!a.getAuthority().equalsIgnoreCase(b.getAuthority())||!a.getProtocol().equalsIgnoreCase(b.getProtocol())){ArrayList<String> remove=new ArrayList<>();Iterator<String> it=combined.keys();while(it.hasNext()){String key=it.next();if(key.equalsIgnoreCase("Authorization")||key.equalsIgnoreCase("Cookie"))remove.add(key);}for(String k:remove)combined.remove(k);}url=n;continue;}
                if(code<200||code>=300)throw new IOException("接口返回 HTTP "+code);
                String type=h.getContentType(),charset="UTF-8";if(type!=null){int i=type.toLowerCase(Locale.ROOT).indexOf("charset=");if(i>=0)charset=type.substring(i+8).split(";",2)[0].replace("\"","").trim();}
                try(InputStream in=h.getInputStream()){return new Response(read(in,charset),url);}
            }finally{h.disconnect();}
        }throw new IOException("接口重定向次数过多");
    }
    static String read(InputStream in,String charset)throws Exception{
        if(in==null)throw new IOException("文件无法读取");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>8*1024*1024)throw new IOException("配置或接口数据超过 8 MB");out.write(b,0,n);}
        try{return out.toString(charset);}catch(UnsupportedEncodingException e){return out.toString("UTF-8");}
    }
    JSONObject site(Site s,String action,JSONObject args,boolean trusted)throws Exception{
        String reason=s.unsupported();if(!reason.isEmpty())throw new IOException(reason);
        if(s.type!=3)return data(request(apiUrl(s,action,args),s.headers).text);
        if(!trusted)throw new IOException("请先确认信任当前配置，才会运行第三方插件。");
        Object body=invoke(new JSONObject().put("site",s.value).put("action",action).put("args",args),false,s.url.matches("(?i).*\\.py(?:[?#].*)?")?240000:60000);
        JSONObject d=data(body);if("pending".equals(d.optString("hostAdmission")))throw new IOException("插件未能初始化，请尝试其他站点。");return d;
    }
    Media playback(Config c,Site s,Line line,Episode e,boolean trusted)throws Exception {
        JSONObject arguments=new JSONObject().put("url",e.value).put("flag",line.flag).put("flags",c.flags);
        JSONObject out=new JSONObject().put("url",e.value);
        if(s.type==3||s.type==4)out=site(s,"play",arguments,trusted);
        else if(!e.value.matches("(?i).*\\.(m3u8|mp4|webm|m4v|mpd)(?:[?#].*)?"))for(int i=0;i<c.flags.length();i++)if(line.flag.equals(c.flags.optString(i)))out.put("parse",1);
        if(out.optInt("parse")==1){
            if(c.parser.isEmpty())throw new IOException("这条线路需要网页嗅探或专用解析，请换一条线路。");
            out=data(request(c.parser+encoded(first(out.optString("url"),e.value)),new JSONObject()).text);
            if(out.optInt("parse")==1)throw new IOException("解析仍返回网页，请换一条线路。");
        }
        Media u=media(out.optString("url"),first(http(s.url,""),c.base));if(u.url.isEmpty())throw new IOException("没有返回可播放的 HTTP 视频地址");
        return prepare(new Media(u.url,merge(s.headers,u.headers,headerObject(out))),out.optString("type"));
    }
    Media prepare(Media m,String type)throws Exception {
        boolean plugin=m.url.startsWith("http://127.0.0.1:9978/proxy"),hls=m.url.matches("(?i).*\\.m3u8(?:[?#].*)?")||type.matches("(?i).*hls.*|.*m3u8.*");
        if(plugin||Build.VERSION.SDK_INT>=23&&hls&&m.headers.length()>0){
            Object h=host();String proxied=(String)call(h,"playbackUrl",new Class<?>[]{String.class,String.class},m.url,m.headers.toString());return new Media(proxied,new JSONObject());
        }return m;
    }
    ArrayList<Link> channels(Link link)throws Exception{
        ArrayList<Link> results=new ArrayList<>();JSONArray entries=arr(link.raw.opt("channels"));
        for(int i=0;i<entries.length();i++){JSONObject o=obj(entries.opt(i));JSONArray urls=o.optJSONArray("urls");String n=first(o.optString("name"),"频道 "+(i+1));
            for(int j=0;j<(urls==null?1:urls.length());j++){Media m=media(urls==null?o.optString("url"):urls.optString(j),link.url);if(!m.url.isEmpty())results.add(new Link(n+(j==0?"":" · 线路 "+(j+1)),m.url,new JSONObject().put("group",first(o.optString("group"),"直播")).put("header",merge(headerObject(link.raw),headerObject(o),m.headers))));}}
        String inline=link.raw.optString("playlist");
        if(!inline.isEmpty()||!link.url.isEmpty()){
            Response r=!inline.isEmpty()?new Response(inline,link.url):request(link.url,headerObject(link.raw));
            for(Link channel:playlist(r.text,r.url))results.add(new Link(channel.name,channel.url,channel.raw.put("header",merge(headerObject(link.raw),headerObject(channel.raw)))));
        }return results;
    }
}
