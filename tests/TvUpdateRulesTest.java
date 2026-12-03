package cn.localvideo.tv;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.json.JSONObject;

/** JVM test for the shared release contract; no Android install, network or signing needed. */
public final class TvUpdateRulesTest {
    private static void check(boolean pass,String text){if(!pass)throw new AssertionError(text);}
    private static String manifest(JSONObject tv)throws Exception{
        return new JSONObject().put("schemaVersion",1).put("platforms",new JSONObject().put("android",new JSONObject().put("version","99.0.0")).put("androidTv",tv)).toString();
    }
    public static void main(String[] args)throws Exception{
        String pkg="cn.localvideo.tv";
        check(TvUpdates.decode("{\"schemaVersion\":1,\"platforms\":{\"android\":{\"version\":\"99.0.0\"}}}",pkg,"1.0.0",1)==null,"mobile release must not be used");
        if(args.length>0)check(TvUpdates.decode(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8),pkg,"1.0.0",1)==null,"current LocalVideo manifest has no TV package");
        JSONObject tv=new JSONObject().put("packageName",pkg).put("version","1.1.0").put("versionCode",2).put("file","LivingRoomCinema-TV.apk").put("size",1024).put("sha256",String.format("%064d",0));
        check(TvUpdates.decode(manifest(tv),pkg,"1.0.0",1)!=null,"TV release must be recognized");
        check(TvUpdates.decode(manifest(tv),pkg,"1.1.0",2)==null,"same version must be ignored");
        check(TvUpdates.compare("1.0.0-alpha.10","1.0.0-alpha.2")>0,"numeric prerelease segments");
        tv.put("downloadUrl","https://elsewhere.invalid/LivingRoomCinema-TV.apk");
        try{TvUpdates.decode(manifest(tv),pkg,"1.0.0",1);throw new AssertionError("unexpected origin accepted");}catch(java.io.IOException expected){}
        tv.remove("downloadUrl");tv.put("packageName","app.mobile");
        try{TvUpdates.decode(manifest(tv),pkg,"1.0.0",1);throw new AssertionError("wrong package accepted");}catch(java.io.IOException expected){}
        System.out.println("PASS: TV release recognized; mobile, wrong package, wrong host, and non-increasing versions rejected.");
    }
}
