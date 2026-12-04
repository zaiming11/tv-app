package cn.localvideo.tv;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import static cn.localvideo.tv.TvData.*;

/** The player resolves one route at a time. Never match episodes by list position. */
final class VodRoutes {
    interface Resolver {Media resolve(Line line,Episode episode)throws Exception;}
    static final class Route {
        final Line line;final Episode episode;
        Route(Line line,Episode episode){this.line=line;this.episode=episode;}
    }
    final List<Route> routes;
    final Resolver resolver;
    final String site;
    static final class Selection {
        final String title,key;
        final VodRoutes routes;
        final Runnable remember;
        Selection(String title,String key,VodRoutes routes,Runnable remember){
            this.title=title;this.key=key;this.routes=routes;this.remember=remember;
        }
    }
    interface Select {Selection episode(int index);}
    static final class Playlist {
        final long id=System.nanoTime();
        final List<String> labels;
        final Select open;
        Playlist(List<String> labels,Select open){this.labels=Collections.unmodifiableList(new ArrayList<>(labels));this.open=open;}
        boolean has(int index){return index>=0&&index<labels.size();}
    }
    private static volatile Playlist current;
    private static final Pattern EP=Pattern.compile("(?:第)?0*([0-9]{1,5})(?:集|话|期)?");

    VodRoutes(List<Line> lines,Line selected,Episode episode,String site,Resolver resolver){
        this.site=site;this.resolver=resolver;
        ArrayList<Route> matches=new ArrayList<>();matches.add(new Route(selected,episode));
        for(Line line:lines){
            if(line==selected)continue;
            Episode match=match(line,episode);
            if(match!=null)matches.add(new Route(line,match));
        }
        routes=Collections.unmodifiableList(matches);
    }
    static Episode match(Line line,Episode episode){
        String key=episodeKey(episode.name);
        if(key.isEmpty())return null;
        Episode match=null;
        for(Episode candidate:line.items)if(key.equals(episodeKey(candidate.name))){
            if(match!=null)return null;
            match=candidate;
        }
        return match;
    }
    static String episodeKey(String name){
        String key=Normalizer.normalize(name.trim(),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+","");
        Matcher m=EP.matcher(key);
        return m.matches()?"episode:"+Integer.parseInt(m.group(1)):key;
    }
    static void publish(Playlist list){current=list;}
    static Playlist get(long id){Playlist list=current;return list!=null&&list.id==id?list:null;}
    static void close(long id){if(get(id)!=null)current=null;}

    /** A failure round has a finite number of attempts even on repeated callback errors. */
    static final class Attempts {
        private final BitSet failed=new BitSet();
        void reset(){failed.clear();}
        int next(int from,int size){
            failed.set(from);
            for(int step=1;step<size;step++){
                int candidate=(from+step)%size;
                if(!failed.get(candidate))return candidate;
            }
            return -1;
        }
    }
}
