package cn.localvideo.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkInfo;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Explicit, single-file offline copies. No playlist mirroring or credential persistence. */
final class EpisodeCache {
    private static final long RESERVE=64L*1024*1024;
    private static final long MAX_FILE=8L*1024*1024*1024;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static volatile Task active;
    private static Task last;

    private static final class Unavailable extends IOException {
        Unavailable(String reason){super(reason);}
    }
    static final class Saved {
        final String key,name;
        Saved(String key,String name){this.key=key;this.name=name;}
    }
    private static SharedPreferences titles(Context app){return app.getSharedPreferences("episode_cache",0);}
    static List<Saved> saved(Context app){
        List<Saved> result=new ArrayList<>();
        for(Map.Entry<String,?> e:titles(app).getAll().entrySet())
            if(e.getValue() instanceof String&&ready(app,e.getKey())!=null)result.add(new Saved(e.getKey(),(String)e.getValue()));
        Collections.sort(result,(a,b)->a.name.compareToIgnoreCase(b.name));return result;
    }
    static final class Task {
        final String key;
        volatile long total,received;
        volatile boolean cancel;
        volatile String error="";
        Task(String key){this.key=key;}
    }
    static String readSource(String value){
        String normalized=TvData.http(value,"");
        if(normalized.isEmpty())return "";
        try{
            URL url=new URL(normalized);String path=url.getPath();
            if(path.matches("(?i).+\\.(m3u8?|mpd|ts|flv|ism[l]?)(?:/.*)?")||
                url.getHost().matches("(?i)localhost|127(?:\\.\\d+){3}|\\[::1\\]"))return "";
            return normalized;
        }catch(MalformedURLException e){return "";}
    }
    static File file(Context context,String key){
        if(key==null||!key.matches("[0-9a-f]{64}"))return null;
        return new File(new File(context.getFilesDir(),"episode-cache"),key+".video");
    }
    static File ready(Context context,String key){File f=file(context,key);return f!=null&&f.isFile()&&f.length()>0?f:null;}
    static Task running(String key){Task task=active;return task!=null&&task.key.equals(key)?task:null;}
    static synchronized String error(String key){return last!=null&&last.key.equals(key)?last.error:"";}
    static synchronized void cancel(String key){Task task=running(key);if(task!=null)task.cancel=true;}
    static synchronized boolean remove(Context context,String key){
        File file=ready(context,key);if(file!=null&&!file.delete())return false;
        titles(context).edit().remove(key).apply();return true;
    }

    static synchronized void start(Context context,String key,String name,String value,Map<String,String> headers)throws IOException{
        Context app=context.getApplicationContext();File target=file(app,key);String source=readSource(value);
        if(target==null||source.isEmpty())throw new Unavailable("此线路没有可缓存的完整视频");
        if(active!=null)throw new Unavailable("另有一集正在缓存，请先等待或取消");
        if(ready(app,key)!=null)return;
        Wifi wifi=new Wifi(app);wifi.require();
        if(!target.getParentFile().isDirectory()&&!target.getParentFile().mkdirs())throw new Unavailable("无法打开应用缓存目录");
        Map<String,String> snapshot=headers==null?Collections.emptyMap():new LinkedHashMap<>(headers);
        Task task=new Task(key);active=last=task;
        WORKER.execute(()->{File[] partials=target.getParentFile().listFiles((dir,n)->n.matches("[0-9a-f]{64}\\.video\\.part"));
            if(partials!=null)for(File part:partials)part.delete();
            download(app,wifi,target,name,source,snapshot,task);
        });
    }
    private static final class Wifi {
        final ConnectivityManager cm;
        final Object network;
        Wifi(Context app){
            cm=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
            network=Build.VERSION.SDK_INT>=23&&cm!=null?Wifi23.active(cm):null;
        }
        void require()throws IOException{
            NetworkInfo info=cm==null?null:cm.getActiveNetworkInfo();
            if(info==null||!info.isConnected()||info.getType()!=ConnectivityManager.TYPE_WIFI||
                (Build.VERSION.SDK_INT>=23&&(network==null||!network.equals(Wifi23.active(cm)))))
                throw new Unavailable("仅在 Wi-Fi 下缓存，请连接 Wi-Fi 后重试");
        }
        HttpURLConnection open(URL url)throws IOException{
            require();return Build.VERSION.SDK_INT>=23?Wifi23.open(network,url):(HttpURLConnection)url.openConnection();
        }
    }
    private static final class Wifi23 {
        static Object active(ConnectivityManager cm){return cm.getActiveNetwork();}
        static HttpURLConnection open(Object network,URL url)throws IOException{return (HttpURLConnection)((Network)network).openConnection(url);}
    }
    private static void check(Wifi wifi,Task task)throws IOException{
        if(task.cancel)throw new InterruptedIOException("已取消缓存");
        wifi.require();
    }
    private static boolean sameOrigin(URL a,URL b){
        int ap=a.getPort()<0?a.getDefaultPort():a.getPort(),bp=b.getPort()<0?b.getDefaultPort():b.getPort();
        return a.getHost().equalsIgnoreCase(b.getHost())&&a.getProtocol().equals(b.getProtocol())&&ap==bp;
    }
    private static void download(Context app,Wifi wifi,File target,String name,String source,Map<String,String> headers,Task task){
        File part=new File(target.getPath()+".part");HttpURLConnection connection=null;boolean promoted=false;
        try{
            URL original=new URL(source),url=original;
            for(int hop=0;hop<=5;hop++){
                check(wifi,task);connection=wifi.open(url);
                connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(8000);connection.setReadTimeout(8000);
                if(sameOrigin(original,url))for(Map.Entry<String,String> h:headers.entrySet())
                    if(!h.getKey().matches("(?i)Host|Range|Accept-Encoding|Content-Length|Connection"))connection.setRequestProperty(h.getKey(),h.getValue());
                connection.setRequestProperty("Accept-Encoding","identity");
                int code=connection.getResponseCode();
                if(code==200)break;
                if(code<300||code>=400||hop==5)throw new Unavailable("片源未提供可下载的完整视频");
                String next=TvData.http(connection.getHeaderField("Location"),url.toString());connection.disconnect();connection=null;
                if(readSource(next).isEmpty()||(url.getProtocol().equals("https")&&next.startsWith("http:")))throw new Unavailable("此线路不能缓存");
                url=new URL(next);
            }
            long total;try{total=Long.parseLong(connection.getHeaderField("Content-Length"));}catch(NumberFormatException e){total=-1;}
            if(total<12||total>MAX_FILE||connection.getHeaderField("Content-Encoding")!=null&&!"identity".equalsIgnoreCase(connection.getHeaderField("Content-Encoding")))
                throw new Unavailable("此线路没有提供大小明确的完整视频");
            if(target.getParentFile().getUsableSpace()-RESERVE<total)throw new Unavailable("设备剩余空间不足，请先清理缓存");
            task.total=total;
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(connection.getInputStream()));FileOutputStream out=new FileOutputStream(part)){
                byte[] signature=new byte[12];check(wifi,task);in.readFully(signature);
                if(!container(signature))throw new Unavailable("仅支持可下载的 MP4、MOV、MKV、WebM 或 AVI 文件");
                out.write(signature);task.received=signature.length;byte[] bytes=new byte[64*1024];
                while(task.received<total){
                    check(wifi,task);int count=in.read(bytes,0,(int)Math.min(bytes.length,total-task.received));
                    if(count<0)throw new EOFException();
                    check(wifi,task);out.write(bytes,0,count);task.received+=count;
                }
            }
            synchronized(EpisodeCache.class){check(wifi,task);if(!part.renameTo(target))throw new Unavailable("无法保存本集缓存");promoted=true;titles(app).edit().putString(task.key,name).apply();}
        }catch(Exception e){
            task.error=task.cancel?"已取消缓存":e instanceof Unavailable?e.getMessage():"缓存未完成，请确认 Wi-Fi 和片源后重试";
        }finally{
            if(connection!=null)connection.disconnect();if(!promoted)part.delete();
            synchronized(EpisodeCache.class){active=null;}
        }
    }
    static boolean container(byte[] b){
        return b.length>=12&&((b[4]=='f'&&b[5]=='t'&&b[6]=='y'&&b[7]=='p')||
            ((b[0]&255)==0x1a&&(b[1]&255)==0x45&&(b[2]&255)==0xdf&&(b[3]&255)==0xa3)||
            (b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='A'&&b[9]=='V'&&b[10]=='I'&&b[11]==' '));
    }
}
