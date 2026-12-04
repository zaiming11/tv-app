package cn.localvideo.tv;

import java.util.Arrays;
import static cn.localvideo.tv.TvData.*;

public final class VodRoutesTest {
    private static void check(boolean condition,String why){if(!condition)throw new AssertionError(why);}
    private static Line line(String name,String... labels){
        Line line=new Line(name,name);
        for(String label:labels)line.items.add(new Episode(label,"fixture"));
        return line;
    }
    public static void main(String[] args){
        Line first=line("第一条","第１集","第 02 集","第3集");
        Line reordered=line("乱序线路","3","2","1");
        Line noMatch=line("不同节目","第1季第2集","第8集");
        Line ambiguous=line("名字重复","第2集","02");
        VodRoutes routes=new VodRoutes(Arrays.asList(first,noMatch,reordered,ambiguous),first,first.items.get(1),"fixture",(l,e)->null);
        check(routes.routes.size()==2&&routes.routes.get(1).episode==reordered.items.get(1),"switch by episode identity only");
        check(VodRoutes.match(reordered,first.items.get(0))==reordered.items.get(2),"different order does not change the episode");
        check(VodRoutes.match(ambiguous,first.items.get(1))==null,"ambiguous matches must not switch");
        VodRoutes.Playlist list=new VodRoutes.Playlist(Arrays.asList("第1集","第2集","第3集"),null);
        check(!list.has(-1)&&list.has(0)&&list.has(2)&&!list.has(3),"previous/next do not wrap around");
        VodRoutes.Attempts attempts=new VodRoutes.Attempts();
        check(attempts.next(2,3)==0&&attempts.next(0,3)==1&&attempts.next(1,3)==-1,"failure cycle tries each alternative once");
        attempts.reset();check(attempts.next(1,3)==2,"manual selection gets a fresh failure cycle");
        check(EpisodeCache.readSource("https://test.invalid/playlist.m3u8?token=test").isEmpty(),"no playlist downloads");
        check(EpisodeCache.readSource("http://127.0.0.1/play.mp4").isEmpty(),"no plugin loopback downloads");
        check(EpisodeCache.container(new byte[]{0,0,0,16,'f','t','y','p','i','s','o','m'}),"direct MP4 container");
        check(!EpisodeCache.container("#EXTM3U\nplaylist".getBytes(java.nio.charset.StandardCharsets.UTF_8)),"reject disguised manifest");
        System.out.println("PASS: episode identity, navigation boundaries, failover cycle, and cache format filters.");
    }
}
