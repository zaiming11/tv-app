package cn.localvideo.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.StateListDrawable;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import java.io.File;
import android.net.Uri;
import android.os.Bundle;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import static cn.localvideo.tv.Ui.*;

/** TV remote shortcuts and touch controls share the same playback state. */
public final class PlayerActivity extends Activity {
    private PlaybackOptions.NativeVideo video; private LinearLayout panel;
    private PlaybackOptions.TapArea tapArea;
    private PlaybackOptions.Status fullscreenStatus;
    private TextView speedAction,fillAction;
    private float playbackRate=1f;
    private boolean fillScreen; private TextView title,status,clock,center;
    private ProgressBar bar; private SeekBar touchProgress; private LinearLayout touchControls;
    private TextView keys,touchToggle,touchBackwards,touchForwards;
    private TextView swipeHint;
    private VodSwipe vodSwipe;
    private VodSwipe.Kind swipeKind=VodSwipe.Kind.PENDING;
    private boolean swipeSeeking;
    private int swipeStart,swipeTarget,volumeMin,volumeMax;
    private float swipeLevel;
    private final Runnable hideSwipeHint=()->{if(swipeHint!=null)swipeHint.setVisibility(View.GONE);};
    private boolean touchMode,dragging; private final Handler handler=new Handler(); private History history;
    private String uri,name,key,source; private boolean live; private Map<String,String> headers; private int offset,duration; private boolean ready,active,wantPlay=true,terminal,seekPending;
    private TvLive.Queue liveQueue;private int liveIndex,liveLine,tuneGeneration;
    private VodRoutes.Playlist playlist;
    private VodRoutes vodRoutes;private int vodLine,episodeIndex;
    private final ArrayList<View> tools=new ArrayList<>();
    private TextView previousEpisode,episodePicker,nextEpisode;
    private final VodRoutes.Attempts attempts=new VodRoutes.Attempts();
    private boolean cacheRoute,toolbarFocused,buffering;
    private String failure="", pendingMessage="";
    private LinearLayout actions;
    private FrameLayout frame;
    private TextView lineAction,actionHint;
    private PlaybackIcon cacheAction;
    private static final int MAX_WAIT_SECONDS=120;
    private int lastFramePosition;
    private long lastPositionChange;
    private boolean stationSaved,started;
    private ExecutorService tuner;private Future<?> tuning;
    private LiveOverlay liveOverlay;private TextView numberBadge;
    private SharedPreferences livePrefs;
    private boolean reverseChannel,crossGroup;private int liveTimeout;
    private static final int[] TIMEOUTS={5,10,12,15,20,30,60,MAX_WAIT_SECONDS};
    private final ArrayList<String> groupNames=new ArrayList<>();
    private final ArrayList<ArrayList<Integer>> groupIndices=new ArrayList<>();
    private final ArrayList<ArrayList<String>> groupLabels=new ArrayList<>();
    private final ArrayList<Integer> channelGroups=new ArrayList<>(),channelRows=new ArrayList<>();
    private String digits="";private long exitLiveAt;
    private final Runnable tuneNumber=()->commitChannelNumber();
    private int drawnSecond=-1,drawnProgress=-1;
    private long hideAt,lastWrite,seekAt; private AlertDialog dialog;
    private final Runnable timeout=()->{if(active&&!terminal)problem("加载超时");};
    private final Runnable tick=new Runnable(){public void run(){if(!active)return;
        updateCacheAction();
        if(ready&&!terminal){
            int now=position();long elapsed=SystemClock.uptimeMillis();
            if(!dragging&&!swipeSeeking)renderPosition(now);
            if(now!=lastFramePosition){lastFramePosition=now;lastPositionChange=elapsed;
                if(!buffering)playbackStarted();
            }
            if(wantPlay&&!seekPending&&(!started||!live||lastFramePosition>0)&&elapsed-lastPositionChange>waitMillis()){problem("缓冲超时");return;}
            if(!dragging&&!swipeSeeking&&!toolbarFocused&&(dialog==null||!dialog.isShowing())&&!buffering&&wantPlay&&video.isPlaying()&&elapsed>hideAt)panel.setVisibility(View.GONE);
            if(video.isPlaying()&&elapsed-lastWrite>5000)save();
        }
        handler.postDelayed(this,400);
    }};
    private long waitMillis(){return (liveQueue==null?MAX_WAIT_SECONDS:liveTimeout)*1000L;}
    private void armTimeout(){handler.removeCallbacks(timeout);handler.postDelayed(timeout,waitMillis());}
    private void playbackStarted(){
        started=true;handler.removeCallbacks(timeout);
        if(liveQueue!=null&&!stationSaved){stationSaved=true;livePrefs.edit().putString(TvBoxActivity.LAST_LIVE,liveQueue.channels.get(liveIndex).key).apply();}
    }
    @Override public void onCreate(Bundle state){super.onCreate(state);fullscreen(this);setVolumeControlStream(AudioManager.STREAM_MUSIC);
        uri=getIntent().getStringExtra("uri");name=getIntent().getStringExtra("name");source=getIntent().getStringExtra("source");
        playlist=VodRoutes.get(getIntent().getLongExtra("vodQueue",0));
        key=getIntent().getStringExtra("key");live=getIntent().getBooleanExtra("live",false);
        if(playlist!=null){
            episodeIndex=state==null?getIntent().getIntExtra("episodeIndex",0):state.getInt("episodeIndex");
            if(!playlist.has(episodeIndex))episodeIndex=0;
            applyEpisode(episodeIndex);
            vodLine=state==null?0:Math.max(0,Math.min(state.getInt("vodLine"),vodRoutes.routes.size()-1));
        }else if(uri==null){Toast.makeText(this,"请返回重新选集",Toast.LENGTH_SHORT).show();finish();return;}
        boolean online=key!=null;if(!online)key=uri;
        try{String raw=getIntent().getStringExtra("headers");if(raw!=null)headers=TvData.headers(new JSONObject(raw));}catch(Exception ignored){}
        if(live){
            liveQueue=TvLive.queue(getIntent().getLongExtra("liveQueue",0));
            if(liveQueue!=null){
                liveIndex=state!=null?state.getInt("liveIndex"):getIntent().getIntExtra("liveIndex",0);
                liveLine=state!=null?state.getInt("liveLine"):0;
                livePrefs=getSharedPreferences(TvBoxActivity.TV_PREFS,0);
                reverseChannel=livePrefs.getBoolean("liveReverseChannel",false);crossGroup=livePrefs.getBoolean("liveCrossGroup",true);
                liveTimeout=livePrefs.getInt("liveConnectSeconds",MAX_WAIT_SECONDS);
                if(liveTimeout<5||liveTimeout>MAX_WAIT_SECONDS)liveTimeout=MAX_WAIT_SECONDS;
                collectGroups();applyChannel();
            }
        }
        if(vodRoutes!=null||liveQueue!=null)tuner=Executors.newFixedThreadPool(2);
        if(!live&&online)cacheRoute=EpisodeCache.ready(this,key)!=null&&(state==null||state.getBoolean("cacheRoute",true));
        history=new History(this,online);History.Entry e=live?null:history.get(key);offset=state!=null?state.getInt("offset"):e==null?0:e.position;wantPlay=state==null||state.getBoolean("play");
        UiModeManager modes=(UiModeManager)getSystemService(UI_MODE_SERVICE);PackageManager pm=getPackageManager();
        touchMode=pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)&&!pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            &&(modes==null||modes.getCurrentModeType()!=Configuration.UI_MODE_TYPE_TELEVISION);
        if(state!=null){playbackRate=state.getFloat("rate",1f);fillScreen=state.getBoolean("fill");}
        frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);frame.setFocusableInTouchMode(true);
        video=new PlaybackOptions.NativeVideo(this);video.fill(fillScreen);video.setFocusable(false);frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        tapArea=new PlaybackOptions.TapArea(this);tapArea.setContentDescription(liveQueue!=null?"轻点选择频道，上下滑动换台":"显示或隐藏播放控制");
        tapArea.setOnClickListener(v->{
            if(tapArea.takeTopTap()){fullscreenStatus.show();return;}
            if(liveQueue!=null)toggleChannels();else tapVideo();
        });
        if(liveQueue!=null)bindLiveSwipe(tapArea);
        tapArea.setFocusable(false);frame.addView(tapArea,new FrameLayout.LayoutParams(-1,-1));
        // Keep the surface centered in the display; only the controls avoid the camera cutout.
        FrameLayout controls=new FrameLayout(this);frame.addView(controls,new FrameLayout.LayoutParams(-1,-1));
        if(touchMode&&android.os.Build.VERSION.SDK_INT>=28)allowPhoneCutout(controls);
        fullscreenStatus=new PlaybackOptions.Status(this,controls,handler,12);
        setContentView(frame);frame.requestFocus();
        boolean compact=getResources().getConfiguration().screenHeightDp<435;
        center=text(this,"正在打开影片…",24,INK,true);center.setGravity(Gravity.CENTER);center.setBackground(shape(this,0xe0202e35,0));pad(center,20,12);controls.addView(center,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        panel=new LinearLayout(this);panel.setOrientation(1);pad(panel,compact?19:36,compact?9:14);if(touchMode)panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x08000000,0x90000000,0xe9000000}));
        else panel.setBackgroundColor(0xf3101a22);panel.setClickable(true);panel.setFocusable(false);
        controls.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        title=text(this,name,compact?20:24,INK,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);panel.addView(title);
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);panel.addView(line,-1,dp(this,compact?27:36));
        status=text(this,"正在读取",compact?14:17,GOLD,true);status.setSingleLine();status.setEllipsize(TextUtils.TruncateAt.END);line.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        clock=text(this,"",compact?15:18,INK,true);line.addView(clock);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);panel.addView(bar,-1,dp(this,8));
        touchProgress=new SeekBar(this);touchProgress.setFocusable(false);touchProgress.setContentDescription("播放进度");
        panel.addView(touchProgress,-1,dp(this,44));
        if(android.os.Build.VERSION.SDK_INT>=21){ColorStateList gold=ColorStateList.valueOf(GOLD);bar.setProgressTintList(gold);touchProgress.setProgressTintList(gold);touchProgress.setThumbTintList(gold);}
        touchProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){dragging=true;reveal();}
            public void onProgressChanged(SeekBar s,int p,boolean user){if(user&&dragging)showClock(p);}
            public void onStopTrackingTouch(SeekBar s){dragging=false;if(canSeek())seek(s.getProgress());reveal();}
        });
        keys=text(this,live?"确定  暂停 / 播放     ·     返回  频道列表":"确定  暂停 / 播放     ·     左右  快退 / 快进 10 秒     ·     返回  选片",16,MUTED,false);
        keys.setPadding(0,dp(this,7),0,0);panel.addView(keys);
        touchControls=new LinearLayout(this);touchControls.setGravity(Gravity.CENTER_VERTICAL);panel.addView(touchControls,-1,dp(this,48));
        touchToggle=touchButton(liveQueue==null?"暂停":"频道",()->{if(liveQueue!=null)toggleChannels();else if(ready&&!terminal)playback(!wantPlay);},true);
        if(!live){
            touchBackwards=touchButton("退 10 秒",()->skip(-10000),false);touchBackwards.setContentDescription("快退 10 秒");
            touchForwards=touchButton("进 10 秒",()->skip(10000),false);touchForwards.setContentDescription("快进 10 秒");
        }else if(liveQueue!=null){touchButton("上一台",()->changeChannel(-1),false);touchButton("下一台",()->changeChannel(1),false);touchButton("设置",this::toggleLiveOptions,false);}
        touchButton("返回",this::finish,false);
        if(touchMode&&!live){
            tapArea.setContentDescription("轻点显示或隐藏播放控制；左侧上下滑调亮度，右侧上下滑调音量，左右滑调进度");
            keys.setText("左侧上下滑：亮度   ·   右侧上下滑：音量   ·   左右滑：进度");
            keys.setTextSize(13);
            swipeHint=text(this,"",20,INK,true);swipeHint.setGravity(Gravity.CENTER);
            pad(swipeHint,16,9);swipeHint.setBackground(shape(this,0xf017242d,8));swipeHint.setVisibility(View.GONE);
            swipeHint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams hintFrame=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            hintFrame.topMargin=dp(this,24);controls.addView(swipeHint,hintFrame);
            bindVodSwipe(tapArea);
        }
        if(liveQueue!=null){
            keys.setText("↑↓ 换台   ·   ←→ 切线路   ·   确定 频道   ·   菜单 设置");
            numberBadge=text(this,"",30,GOLD,true);pad(numberBadge,19,10);numberBadge.setBackground(shape(this,0xed101a22,0));
            numberBadge.setVisibility(View.GONE);FrameLayout.LayoutParams digitFrame=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
            digitFrame.setMargins(0,dp(this,24),dp(this,30),0);controls.addView(numberBadge,digitFrame);
            liveOverlay=new LiveOverlay(this);controls.addView(liveOverlay,new FrameLayout.LayoutParams(-1,-1));
        }
        createActions(compact,online);
        syncControls();
        video.setOnPreparedListener(mp->{
            if(!active||terminal)return;
            ready=true;duration=video.getDuration();
            bar.setMax(Math.max(1,duration));touchProgress.setMax(Math.max(1,duration));
            if(offset>0&&duration>0)seek(Math.min(offset,duration-1));
            lastFramePosition=position();lastPositionChange=SystemClock.uptimeMillis();
            if(wantPlay)startAtRate();else handler.removeCallbacks(timeout);
            update();reveal();
        });
        if(android.os.Build.VERSION.SDK_INT>=21)video.setOnInfoListener((mp,what,extra)->{
            if(!active||terminal)return true;
            if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)playbackStarted();
            if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START&&wantPlay){
                buffering=true;armTimeout();center.setText("正在缓冲…");center.setVisibility(View.VISIBLE);
            }else if(what==MediaPlayer.MEDIA_INFO_BUFFERING_END){
                buffering=false;lastPositionChange=SystemClock.uptimeMillis();if(ready)update();
            }
            return true;
        });
        video.setOnCompletionListener(mp->{if(!active||!ready||terminal)return;if(liveQueue!=null){problem("直播线路中断");return;}clearVodSwipe();terminal=true;ready=false;syncControls();if(!live)history.save(key,name,0,duration,true);offset=0;handler.removeCallbacks(tick);screen(false);center.setVisibility(View.GONE);
            boolean next=playlist!=null&&playlist.has(episodeIndex+1);
            AlertDialog.Builder end=new AlertDialog.Builder(this).setTitle(live?"频道已停止播放":"影片已播完").setMessage(name).setOnCancelListener(d->finish());
            if(next)end.setPositiveButton("下一集",(d,w)->selectEpisode(episodeIndex+1)).setNegativeButton("返回选集",(d,w)->finish());
            else end.setPositiveButton("返回选片",(d,w)->finish()).setNegativeButton(live?"重新打开":"再看一次",(d,w)->{attempts.reset();failure="";load(true);});
            dialog=end.show();});
        video.setOnErrorListener((mp,w,x)->{if(active&&!terminal)problem("当前线路不可用");return true;});
    }
    @android.annotation.TargetApi(28)
    private void allowPhoneCutout(FrameLayout controls){
        WindowManager.LayoutParams attrs=getWindow().getAttributes();
        attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setAttributes(attrs);
        controls.setOnApplyWindowInsetsListener((view,insets)->{
            android.view.DisplayCutout cutout=insets.getDisplayCutout();
            if(cutout==null)view.setPadding(0,0,0,0);
            else view.setPadding(cutout.getSafeInsetLeft(),cutout.getSafeInsetTop(),cutout.getSafeInsetRight(),cutout.getSafeInsetBottom());
            return insets;
        });
    }
    private void screen(boolean on){if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    private void load(boolean replay){
        clearChannelNumber();clearVodSwipe();handler.removeCallbacksAndMessages(null);
        if(tuning!=null)tuning.cancel(true);
        int token=++tuneGeneration;ready=false;terminal=false;buffering=false;started=false;stationSaved=false;
        video.stopPlayback();seekPending=false;dragging=false;duration=0;drawnSecond=drawnProgress=-1;
        if(replay){offset=0;wantPlay=true;}
        String opening=pendingMessage.isEmpty()?(live?"正在打开频道…":"正在打开影片…"):pendingMessage;
        pendingMessage="";center.setText(opening);center.setVisibility(View.VISIBLE);status.setText(opening);
        clock.setText("");bar.setProgress(0);touchProgress.setProgress(0);
        if(vodRoutes!=null)source=vodRoutes.site+" / "+vodRoutes.routes.get(vodLine).line.name;
        syncControls();reveal();armTimeout();handler.post(tick);
        if(cacheRoute){
            File cached=EpisodeCache.ready(this,key);
            if(cached==null){problem("本机缓存已不存在");return;}
            uri=Uri.fromFile(cached).toString();headers=null;source="本机缓存";
        }else if(liveQueue!=null||vodRoutes!=null){
            final VodRoutes viewing=vodRoutes;
            final VodRoutes.Route route=viewing==null?null:viewing.routes.get(vodLine);
            final TvData.Link channel=liveQueue==null?null:liveQueue.channels.get(liveIndex).lines.get(liveLine);
            tuning=tuner.submit(()->{
                TvData.Media media=null;String reason="当前线路不可用";
                try{media=route!=null?viewing.resolver.resolve(route.line,route.episode):
                    new TvEngine(this).prepare(new TvData.Media(channel.url,TvData.headerObject(channel.raw)),"");}
                catch(TvCloudLogin.AuthRequired auth){reason=auth.getMessage();}
                catch(Exception|LinkageError e){android.util.Log.w("PlayerActivity","Playback resolution failed: "+e.getClass().getSimpleName());}
                final TvData.Media result=media;final String message=reason;
                handler.post(()->{
                    if(!active||terminal||token!=tuneGeneration)return;
                    if(result==null){problem(message);return;}
                    uri=result.url;headers=TvData.headers(result.headers);openSource();
                });
            });return;
        }
        openSource();
    }
    private void openSource(){
        try{setSource();}catch(RuntimeException error){problem("当前线路不可用");}
    }
    private void setSource(){
        Uri address=Uri.parse(uri);
        if(android.os.Build.VERSION.SDK_INT>=21){video.setVideoURI(address,headers);return;}
        if(headers!=null&&!headers.isEmpty())try{
            VideoView.class.getMethod("setVideoURI",Uri.class,Map.class).invoke(video,address,headers);return;
        }catch(Exception ignored){} // Some KitKat firmwares expose the two-argument API only internally.
        video.setVideoURI(address);
    }
    private void problem(String reason){
        if(!active||terminal)return;
        if(ready&&!live)save();
        if(reason!=null&&(reason.contains("会话")||reason.contains("登录")))failure=reason;
        int next=-1;
        if(cacheRoute&&vodRoutes!=null){cacheRoute=false;next=vodLine;}
        else if(liveQueue!=null){next=attempts.next(liveLine,liveQueue.channels.get(liveIndex).lines.size());if(next>=0){liveLine=next;applyChannel();}}
        else if(vodRoutes!=null){next=attempts.next(vodLine,vodRoutes.routes.size());if(next>=0)vodLine=next;}
        if(next>=0){pendingMessage="正在尝试下一条线路…";load(false);return;}
        terminal=true;ready=false;video.stopPlayback();handler.removeCallbacks(timeout);
        if(tuning!=null)tuning.cancel(true);
        syncControls();screen(false);center.setVisibility(View.GONE);
        String detail=failure.isEmpty()?reason:failure;
        AlertDialog.Builder error=new AlertDialog.Builder(this)
            .setTitle(live?"当前频道暂时无法播放":"这部影片暂时无法播放")
            .setMessage((detail==null?"暂无可用线路":detail)+"。请检查网络或换一个片源。")
            .setNegativeButton("返回",(d,w)->finish()).setPositiveButton("重试",(d,w)->{attempts.reset();failure="";load(false);});
        if(liveQueue!=null)error.setNeutralButton("选择频道",(d,w)->showChannels());
        else if(vodRoutes!=null&&vodRoutes.routes.size()>1)error.setNeutralButton("选择线路",(d,w)->showVodLines());
        dialog=error.show();
    }
    private int position(){int p=Math.max(0,video.getCurrentPosition());if(seekPending){if(Math.abs(p-offset)<1500||SystemClock.uptimeMillis()-seekAt>2500)seekPending=false;else return offset;}return p;}
    private void seek(int target){target=Math.max(0,Math.min(target,duration-1));offset=target;seekPending=true;seekAt=SystemClock.uptimeMillis();lastPositionChange=seekAt;video.seekTo(target);renderPosition(target);}
    private void showClock(int p){if(drawnSecond!=p/1000){drawnSecond=p/1000;clock.setText(live?"直播":MediaRules.time(p)+"   /   "+MediaRules.time(duration));}}
    private void renderPosition(int p){
        showClock(p);
        if(drawnProgress!=p){drawnProgress=p;bar.setProgress(p);touchProgress.setProgress(p);}
    }
    private boolean canSeek(){return ready&&!terminal&&!live&&duration>0;}
    private void skip(int delta){
        if(canSeek()){long target=(long)position()+delta;seek((int)Math.max(0L,Math.min(duration-1L,target)));reveal();}
    }
    private TextView touchButton(String label,Runnable click,boolean primary){
        TextView v=text(this,label,16,primary?DARK:INK,true);v.setSingleLine();v.setGravity(Gravity.CENTER);v.setFocusable(false);
        StateListDrawable colors=new StateListDrawable();colors.addState(new int[]{android.R.attr.state_pressed},shape(this,primary?0xffffe3b3:0xff435863,0));
        colors.addState(new int[]{},shape(this,primary?GOLD:0xff2a3d47,0));v.setBackground(colors);v.setOnClickListener(w->click.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(touchControls.getChildCount()>0)lp.leftMargin=dp(this,6);touchControls.addView(v,lp);return v;
    }
    private void createActions(boolean compact,boolean online){
        actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,dp(this,48));row.topMargin=dp(this,6);
        HorizontalScrollView actionScroll=new HorizontalScrollView(this);
        actionScroll.setFillViewport(true);actionScroll.setFocusable(false);actionScroll.setHorizontalScrollBarEnabled(false);
        actionScroll.addView(actions,new FrameLayout.LayoutParams(-2,-1));
        panel.addView(actionScroll,panel.indexOfChild(keys),row);
        if(playlist!=null&&playlist.labels.size()>1){
            previousEpisode=tool("上一集",compact,()->selectEpisode(episodeIndex-1));
            episodePicker=tool("选集",compact,this::showEpisodes);
            nextEpisode=tool("下一集",compact,()->selectEpisode(episodeIndex+1));
        }
        if(vodRoutes!=null||liveQueue!=null){
            lineAction=tool("线路",compact,()->{if(liveQueue!=null)toggleLiveOptions();else showVodLines();});
            lineAction.setContentDescription("切换播放线路");
        }
        if(!live&&online){
            cacheAction=new PlaybackIcon(this);addAction(cacheAction,52);
            cacheAction.setOnClickListener(v->openCache());
        }
        if(!live&&android.os.Build.VERSION.SDK_INT>=23)speedAction=tool("倍速 1×",compact,this::chooseSpeed);
        fillAction=tool("铺满",compact,()->setFill(!fillScreen));syncViewingTools();
        actionHint=text(this,"",compact?14:16,MUTED,false);actionHint.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        actionHint.setSingleLine();actionHint.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hintSize=new LinearLayout.LayoutParams(-1,-2);hintSize.topMargin=dp(this,5);
        panel.addView(actionHint,panel.indexOfChild(keys),hintSize);actionHint.setVisibility(View.GONE);
        if(!live&&!touchMode)keys.setText("确定 播放 / 暂停   ·   左右 快退 / 快进   ·   下键 播放工具");
        updateCacheAction();
    }
    private TextView tool(String label,boolean compact,Runnable click){
        TextView button=Ui.button(this,label);button.setTextSize(compact?14:16);button.setGravity(Gravity.CENTER);
        pad(button,compact?8:12,0);button.setSingleLine();
        addAction(button,compact?68:88);button.setOnClickListener(v->click.run());return button;
    }
    private void addAction(View button,int width){
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(this,width),-1);size.leftMargin=dp(this,8);
        button.setFocusableInTouchMode(true);actions.addView(button,size);tools.add(button);
        button.setOnFocusChangeListener((v,focused)->{
            if(v instanceof TextView)Ui.style((TextView)v,false);
            if(focused){toolbarFocused=!live;reveal();}
            updateCacheAction();
        });
    }
    private void applyEpisode(int index){
        VodRoutes.Selection selected=playlist.open.episode(index);
        episodeIndex=index;name=selected.title;key=selected.key;vodRoutes=selected.routes;
        selected.remember.run();
    }
    private void selectEpisode(int index){
        if(playlist==null||!playlist.has(index)||index==episodeIndex)return;
        if(ready)save();
        VodRoutes.Route old=vodRoutes.routes.get(vodLine);
        applyEpisode(index);vodLine=0;
        for(int i=0;i<vodRoutes.routes.size();i++)if(vodRoutes.routes.get(i).line==old.line){vodLine=i;break;}
        History.Entry saved=history.get(key);offset=saved==null?0:saved.position;
        cacheRoute=EpisodeCache.ready(this,key)!=null;
        if(title!=null)title.setText(name);
        attempts.reset();failure="";wantPlay=true;load(false);
    }
    private void showEpisodes(){
        if(playlist==null||playlist.labels.size()<2)return;
        AlertDialog d=new AlertDialog.Builder(this).setTitle("选集")
            .setSingleChoiceItems(playlist.labels.toArray(new String[0]),episodeIndex,(window,index)->{
                window.dismiss();selectEpisode(index);
            }).setNegativeButton("返回",null).create();
        dialog=d;d.setOnDismissListener(v->reveal());d.show();d.getListView().setSelection(episodeIndex);
    }
    private boolean hasLines(){return liveQueue!=null?liveQueue.channels.get(liveIndex).lines.size()>1:
        vodRoutes!=null&&(vodRoutes.routes.size()>1||EpisodeCache.ready(this,key)!=null);}
    private void updateCacheAction(){
        if(actionHint==null)return;
        if(episodePicker!=null){
            String description="选集，当前 "+playlist.labels.get(episodeIndex);
            if(!description.equals(episodePicker.getContentDescription()))episodePicker.setContentDescription(description);
            enable(previousEpisode,playlist.has(episodeIndex-1));enable(nextEpisode,playlist.has(episodeIndex+1));
            if(toolbarFocused&&getCurrentFocus()!=null&&!getCurrentFocus().isEnabled())episodePicker.requestFocus();
        }
        if(lineAction!=null){
            boolean show=hasLines();if(!show&&lineAction.hasFocus()){toolbarFocused=false;frame.requestFocus();}
            lineAction.setVisibility(show?View.VISIBLE:View.GONE);
        }
        if(cacheAction==null)return;
        EpisodeCache.Task task=EpisodeCache.running(key);boolean cached=EpisodeCache.ready(this,key)!=null;
        boolean supported=ready&&!cacheRoute&&!EpisodeCache.readSource(uri).isEmpty();
        boolean show=cached||task!=null||vodRoutes!=null;
        cacheAction.setVisibility(show?View.VISIBLE:View.GONE);
        int percent=task==null||task.total<=0?0:(int)(100L*task.received/task.total);
        String hint=task!=null?(task.cancel?"正在取消缓存…":task.total<=0?"正在连接片源…  ·  按确定取消":"缓存 "+Math.min(99,percent)+"%  ·  按确定取消"):
            cached?"本集已缓存":supported?"缓存本集 · 仅 Wi-Fi":ready?"当前线路不支持缓存":"播放就绪后可检查缓存";
        cacheAction.mode(task!=null?PlaybackIcon.CANCEL:cached?PlaybackIcon.READY:PlaybackIcon.DOWNLOAD);
        String label=task!=null?"取消缓存":cached?"管理本集缓存":"缓存本集";
        if(!label.contentEquals(cacheAction.getContentDescription()==null?"":cacheAction.getContentDescription()))cacheAction.setContentDescription(label);
        String error=EpisodeCache.error(key);
        boolean focused=cacheAction.hasFocus();
        String text=task!=null||cached||focused?(task==null&&!cached&&!error.isEmpty()?error:hint):"";
        if(!text.contentEquals(actionHint.getText()))actionHint.setText(text);
        actionHint.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
    }
    private void openCache(){
        if(EpisodeCache.running(key)!=null){EpisodeCache.cancel(key);reveal();updateCacheAction();return;}
        if(EpisodeCache.ready(this,key)!=null){
            showDialog(new AlertDialog.Builder(this).setTitle("本集已缓存").setMessage("可以离线观看。删除缓存不会删除观看记录。")
                .setNegativeButton("返回",null).setPositiveButton("删除缓存",(d,w)->{
                    if(cacheRoute){if(ready)save();video.stopPlayback();ready=false;}
                    if(!EpisodeCache.remove(this,key))Toast.makeText(this,"无法删除缓存",Toast.LENGTH_SHORT).show();
                    if(cacheRoute){finish();return;}updateCacheAction();
                }));return;
        }
        if(!ready){Toast.makeText(this,"请等视频打开后再缓存",Toast.LENGTH_SHORT).show();return;}
        try{EpisodeCache.start(this,key,name,uri,headers);}
        catch(java.io.IOException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_SHORT).show();}
        reveal();updateCacheAction();
    }
    private void showDialog(AlertDialog.Builder builder){
        dialog=builder.create();dialog.setOnDismissListener(d->reveal());dialog.show();
    }
    private void showVodLines(){
        if(!hasLines())return;
        boolean cached=EpisodeCache.ready(this,key)!=null;
        int shift=cached?1:0;String[] names=new String[vodRoutes.routes.size()+shift];
        if(cached)names[0]="本机缓存";
        for(int i=0;i<vodRoutes.routes.size();i++)names[i+shift]=vodRoutes.routes.get(i).line.name;
        showDialog(new AlertDialog.Builder(this).setTitle("播放线路").setNegativeButton("返回",null)
            .setSingleChoiceItems(names,cacheRoute?0:vodLine+shift,(d,i)->{
                d.dismiss();boolean local=cached&&i==0;
                if(local==cacheRoute&&(local||i-shift==vodLine)&&!terminal)return;
                if(ready)save();cacheRoute=local;if(!local)vodLine=i-shift;
                attempts.reset();failure="";load(false);
            }));
    }
    private boolean showToolbar(){
        reveal();
        View target=eligible(episodePicker)?episodePicker:null;
        if(target==null)for(View candidate:tools)if(eligible(candidate)){target=candidate;break;}
        if(target==null)return false;
        final View requested=target;
        if(!requested.requestFocus())requested.post(()->{if(active&&eligible(requested))requested.requestFocus();});
        return true;
    }
    private boolean eligible(View view){return view!=null&&view.isShown()&&view.isEnabled();}
    private void moveTool(int step){
        int index=tools.indexOf(getCurrentFocus());
        for(int i=index+step;i>=0&&i<tools.size();i+=step){View target=tools.get(i);if(eligible(target)){target.requestFocus();return;}}
    }
    private void closeToolbar(){
        toolbarFocused=false;frame.requestFocus();reveal();
    }
    private void syncControls(){
        bar.setVisibility(!live&&!touchMode?View.VISIBLE:View.GONE);keys.setVisibility(!touchMode||swipeHint!=null?View.VISIBLE:View.GONE);
        touchControls.setVisibility(touchMode?View.VISIBLE:View.GONE);touchProgress.setVisibility(touchMode&&!live?View.VISIBLE:View.GONE);
        touchProgress.setEnabled(canSeek());enable(touchToggle,liveQueue!=null||ready&&!terminal);enable(touchBackwards,canSeek());enable(touchForwards,canSeek());
        touchToggle.setText(liveQueue!=null?"频道":wantPlay?"暂停":"播放");syncViewingTools();updateCacheAction();
    }
    private static void enable(View v,boolean enabled){if(v!=null){v.setEnabled(enabled);v.setAlpha(enabled?1f:.52f);}}
    private void syncViewingTools(){
        if(fillAction!=null){fillAction.setText(fillScreen?"原比例":"铺满");
            fillAction.setContentDescription(fillScreen?"铺满已开启，恢复原比例":"拉伸画面，铺满全屏");}
        if(speedAction!=null){speedAction.setText("倍速 "+PlaybackOptions.rateLabel(playbackRate));enable(speedAction,ready&&!terminal);}
    }
    private void setFill(boolean enabled){fillScreen=enabled;video.fill(enabled);syncViewingTools();reveal();}
    private void chooseSpeed(){
        if(!ready||live||terminal)return;
        clearVodSwipe();reveal();
        dialog=PlaybackOptions.chooseRate(this,playbackRate,rate->{
            if(wantPlay&&!video.rate(rate)){Toast.makeText(this,"当前线路不支持此倍速",Toast.LENGTH_SHORT).show();return;}
            playbackRate=rate;syncViewingTools();reveal();
        });
        dialog.setOnDismissListener(d->reveal());
    }
    private void startAtRate(){
        video.start();
        if(!live&&!video.rate(playbackRate)){
            playbackRate=1f;video.rate(1f);syncViewingTools();Toast.makeText(this,"当前线路不支持此倍速，已恢复原速",Toast.LENGTH_SHORT).show();
        }
    }
    private void tapVideo(){
        if(terminal)return;
        if(!touchMode){touchMode=true;syncControls();reveal();return;}
        if(panel.getVisibility()==View.VISIBLE&&ready&&wantPlay&&video.isPlaying())panel.setVisibility(View.GONE);else reveal();
    }
    private void save(){if(ready&&!terminal){offset=position();if(!live)history.save(key,name,offset,duration,false);lastWrite=SystemClock.uptimeMillis();}}
    private void update(){screen(wantPlay);center.setText("已暂停");center.setVisibility(wantPlay||swipeHint!=null?View.GONE:View.VISIBLE);status.setText((wantPlay?"播放中":"已暂停")+(source==null||source.isEmpty()?"":"   ·   "+source));syncControls();}
    private void reveal(){panel.setVisibility(View.VISIBLE);hideAt=SystemClock.uptimeMillis()+4500;}
    private void playback(boolean play){
        wantPlay=play;lastPositionChange=SystemClock.uptimeMillis();
        if(play){startAtRate();armTimeout();}else{buffering=false;handler.removeCallbacks(timeout);video.pause();save();}
        update();reveal();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){int key=e.getKeyCode();boolean toggle=key==23||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_SPACE;
        boolean left=key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_MEDIA_REWIND,right=key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        if(liveQueue!=null){
            if(key==KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(e);
            exitLiveAt=0;
            if(key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_SETTINGS){
                if(e.getAction()==KeyEvent.ACTION_UP)toggleLiveOptions();return true;
            }
            if(liveOverlay.kind()!=LiveOverlay.CLOSED){
                if(liveOverlay.routeKey(e))return true;
                return super.dispatchKeyEvent(e);
            }
            int digit=key>=KeyEvent.KEYCODE_0&&key<=KeyEvent.KEYCODE_9?key-KeyEvent.KEYCODE_0:
                key>=KeyEvent.KEYCODE_NUMPAD_0&&key<=KeyEvent.KEYCODE_NUMPAD_9?key-KeyEvent.KEYCODE_NUMPAD_0:-1;
            if(digit>=0){if(e.getAction()==KeyEvent.ACTION_UP)appendChannelNumber(digit);return true;}
            boolean ok=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER;
            boolean up=key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_CHANNEL_UP;
            boolean down=key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_CHANNEL_DOWN;
            if(ok||left||right||up||down){
                if(e.getAction()==KeyEvent.ACTION_UP){
                    if(ok){if(!digits.isEmpty())commitChannelNumber();else toggleChannels();}
                    else{clearChannelNumber();if(left||right)changeLine(left?-1:1);else stepLive(up?-1:1);}
                }return true;
            }
        }
        if(!live&&playlist!=null&&(key==KeyEvent.KEYCODE_MEDIA_PREVIOUS||key==KeyEvent.KEYCODE_MEDIA_NEXT)){
            if(e.getAction()==KeyEvent.ACTION_UP)selectEpisode(episodeIndex+(key==KeyEvent.KEYCODE_MEDIA_NEXT?1:-1));return true;
        }
        if(!live&&actions!=null){
            boolean down=key==KeyEvent.KEYCODE_DPAD_DOWN,up=key==KeyEvent.KEYCODE_DPAD_UP,menu=key==KeyEvent.KEYCODE_MENU;
            if(toolbarFocused){
                if(up||menu){if(e.getAction()==KeyEvent.ACTION_DOWN)closeToolbar();return true;}
                if(left||right){
                    if(e.getAction()==KeyEvent.ACTION_DOWN){
                        moveTool(left?-1:1);
                    }return true;
                }
                if(toggle){if(e.getAction()==KeyEvent.ACTION_UP){View focused=getCurrentFocus();if(tools.contains(focused)&&eligible(focused))focused.performClick();}return true;}
                if(down)return true;
            }
            if(down||menu){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)showToolbar();return true;}
        }
        if(!terminal&&(toggle||left||right||key==KeyEvent.KEYCODE_MEDIA_PLAY||key==KeyEvent.KEYCODE_MEDIA_PAUSE||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&ready){if((left||right)&&!live&&duration>0){if(e.getRepeatCount()%4==0)skip(left?-10000:10000);}else if(e.getRepeatCount()==0){if(toggle)playback(!wantPlay);else if(key==KeyEvent.KEYCODE_MEDIA_PLAY)playback(true);else if(key==KeyEvent.KEYCODE_MEDIA_PAUSE)playback(false);}reveal();}return true;
        }return super.dispatchKeyEvent(e);
    }
    private void applyChannel(){
        TvLive.Channel channel=liveQueue.channels.get(liveIndex);TvData.Link line=channel.lines.get(liveLine);
        name=channel.name;source=channel.group+" · 线路 "+(liveLine+1)+"/"+channel.lines.size();uri=line.url;
        headers=TvData.headers(TvData.headerObject(line.raw));if(title!=null)title.setText(name);
    }
    private void tune(int channel,int line){liveIndex=channel;liveLine=line;attempts.reset();failure="";wantPlay=true;applyChannel();load(false);}
    private void collectGroups(){
        LinkedHashMap<String,Integer> groups=new LinkedHashMap<>();
        for(int i=0;i<liveQueue.channels.size();i++){
            TvLive.Channel ch=liveQueue.channels.get(i);Integer n=groups.get(ch.group);
            if(n==null){n=groupNames.size();groups.put(ch.group,n);groupNames.add(ch.group);groupIndices.add(new ArrayList<>());groupLabels.add(new ArrayList<>());}
            channelGroups.add(n);channelRows.add(groupIndices.get(n).size());groupIndices.get(n).add(i);groupLabels.get(n).add((i+1)+"    "+ch.name);
        }
    }
    private void stepLive(int step){changeChannel(reverseChannel?-step:step);}
    private void changeChannel(int step){
        int target;
        if(crossGroup){int n=liveQueue.channels.size();target=(liveIndex+step+n)%n;}
        else{ArrayList<Integer> inGroup=groupIndices.get(channelGroups.get(liveIndex));target=inGroup.get((channelRows.get(liveIndex)+step+inGroup.size())%inGroup.size());}
        if(target!=liveIndex)tune(target,0);else reveal();
    }
    private void changeLine(int step){int n=liveQueue.channels.get(liveIndex).lines.size();if(n>1)tune(liveIndex,(liveLine+step+n)%n);else reveal();}
    private void appendChannelNumber(int digit){
        if(digits.length()>=4)digits="";
        digits+=digit;numberBadge.setText("频道 "+digits);numberBadge.setVisibility(View.VISIBLE);
        handler.removeCallbacks(tuneNumber);handler.postDelayed(tuneNumber,1000);
    }
    private void clearChannelNumber(){digits="";handler.removeCallbacks(tuneNumber);if(numberBadge!=null)numberBadge.setVisibility(View.GONE);}
    private void commitChannelNumber(){
        if(digits.isEmpty())return;
        int target=Integer.parseInt(digits)-1;clearChannelNumber();
        if(target>=0&&target<liveQueue.channels.size()){if(target!=liveIndex)tune(target,0);else reveal();}
        else Toast.makeText(this,"没有这个频道编号",Toast.LENGTH_SHORT).show();
    }
    private void bindVodSwipe(View surface){
        AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        int slop=ViewConfiguration.get(this).getScaledTouchSlop();
        surface.setOnTouchListener((view,event)->{
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    clearVodSwipe();
                    vodSwipe=new VodSwipe(event.getX(),event.getY(),view.getWidth(),view.getHeight(),slop);
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:
                    if(swipeSeeking&&ready)renderPosition(position());
                    clearVodSwipe();return true;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_MOVE:
                    if(vodSwipe==null)return true;
                    boolean finished=event.getActionMasked()==MotionEvent.ACTION_UP;
                    if(ready&&!terminal)updateVodSwipe(event,audio);
                    else vodSwipe.move(event.getX(),event.getY());
                    if(finished){
                        boolean tap=vodSwipe.isTap();
                        vodSwipe=null;
                        if(swipeSeeking&&canSeek()&&swipeTarget!=swipeStart)seek(swipeTarget);
                        swipeSeeking=false;
                        if(swipeHint.getVisibility()==View.VISIBLE)handler.postDelayed(hideSwipeHint,900);
                        if(tap)view.performClick();
                    }
                    return true;
                default:return true;
            }
        });
    }
    private void updateVodSwipe(MotionEvent event,AudioManager audio){
        float x=event.getX(),y=event.getY();
        VodSwipe.Kind kind=vodSwipe.move(x,y);
        boolean started=kind!=swipeKind;
        swipeKind=kind;
        switch(kind){
            case SEEK:
                if(!canSeek())return;
                if(!swipeSeeking){swipeSeeking=true;swipeStart=position();}
                swipeTarget=vodSwipe.seekTarget(swipeStart,duration,x);
                if((swipeTarget<swipeStart&&!video.canSeekBackward())||(swipeTarget>swipeStart&&!video.canSeekForward()))swipeTarget=swipeStart;
                renderPosition(swipeTarget);
                showSwipeHint("进度  "+MediaRules.time(swipeTarget)+" / "+MediaRules.time(duration));
                break;
            case BRIGHTNESS:
                WindowManager.LayoutParams attrs=getWindow().getAttributes();
                if(started){
                    int system=Settings.System.getInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,-1);
                    swipeLevel=attrs.screenBrightness>=0?attrs.screenBrightness:system>=0&&system<=255?system/255f:.5f;
                }
                float brightness=vodSwipe.level(swipeLevel,.05f,y);
                if(Math.abs(attrs.screenBrightness-brightness)>.001f){attrs.screenBrightness=brightness;getWindow().setAttributes(attrs);}
                showSwipeHint("亮度  "+Math.round(brightness*100)+"%");
                break;
            case VOLUME:
                if(started){
                    volumeMax=audio==null?0:audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    volumeMin=audio!=null&&android.os.Build.VERSION.SDK_INT>=28?audio.getStreamMinVolume(AudioManager.STREAM_MUSIC):0;
                    if(audio!=null&&android.os.Build.VERSION.SDK_INT>=21&&audio.isVolumeFixed())volumeMax=volumeMin;
                    if(volumeMax>volumeMin)swipeLevel=(audio.getStreamVolume(AudioManager.STREAM_MUSIC)-volumeMin)/(float)(volumeMax-volumeMin);
                }
                if(volumeMax<=volumeMin){showSwipeHint("此设备不支持调节媒体音量");return;}
                int volume=volumeMin+Math.round(vodSwipe.level(swipeLevel,0,y)*(volumeMax-volumeMin));
                int current=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                if(volume!=current){
                    try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,volume,0);}
                    catch(SecurityException e){showSwipeHint("系统限制了媒体音量调节");return;}
                    current=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                }
                showSwipeHint("音量  "+Math.round(100f*(current-volumeMin)/(volumeMax-volumeMin))+"%");
                break;
            default:break;
        }
    }
    private void showSwipeHint(String label){
        if(!label.contentEquals(swipeHint.getText()))swipeHint.setText(label);
        swipeHint.setVisibility(View.VISIBLE);
    }
    private void clearVodSwipe(){
        vodSwipe=null;swipeKind=VodSwipe.Kind.PENDING;swipeSeeking=false;
        handler.removeCallbacks(hideSwipeHint);hideSwipeHint.run();
    }
    private void bindLiveSwipe(View surface){
        final int threshold=dp(this,42),tapSlop=ViewConfiguration.get(this).getScaledTouchSlop();
        surface.setOnTouchListener(new View.OnTouchListener(){
            private float x,y;private boolean valid,moved;private long pressedAt;
            @Override public boolean onTouch(View v,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=event.getX();y=event.getY();pressedAt=event.getEventTime();valid=true;moved=false;return true;
                    case MotionEvent.ACTION_MOVE:moved|=Math.abs(event.getX()-x)>tapSlop||Math.abs(event.getY()-y)>tapSlop;return true;
                    case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL:valid=false;return true;
                    case MotionEvent.ACTION_UP:
                        if(!valid)return true;
                        valid=false;float dx=event.getX()-x,dy=event.getY()-y;
                        if(Math.abs(dy)>=threshold&&Math.abs(dy)>Math.abs(dx)*1.25f)stepLive(dy<0?1:-1);
                        else if(Math.abs(dx)>=threshold&&Math.abs(dx)>Math.abs(dy)*1.25f)changeLine(dx<0?-1:1);
                        else if(!moved&&Math.abs(dx)<=tapSlop&&Math.abs(dy)<=tapSlop){
                            if(event.getEventTime()-pressedAt>=ViewConfiguration.getLongPressTimeout())toggleLiveOptions();else v.performClick();
                        }
                        return true;
                    default:return true;
                }
            }
        });
    }
    private void toggleChannels(){if(liveOverlay.kind()==LiveOverlay.CHANNELS)liveOverlay.close();else showChannels();}
    private void showChannels(){
        clearChannelNumber();exitLiveAt=0;
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
        liveOverlay.open(LiveOverlay.CHANNELS,"电视频道","分组","频道","← → 换列    ·    确定播放    ·    返回收起",groupNames,channelGroups.get(liveIndex),group->{
            ArrayList<Integer> indices=groupIndices.get(group);
            int selected=group==channelGroups.get(liveIndex)?channelRows.get(liveIndex):-1;
            return new LiveOverlay.Page(groupLabels.get(group),selected,row->{
                liveOverlay.close();int target=indices.get(row);
                if(target!=liveIndex||terminal)tune(target,0);else reveal();
            });
        });
    }
    private void toggleLiveOptions(){
        clearChannelNumber();exitLiveAt=0;
        if(liveOverlay.kind()==LiveOverlay.OPTIONS){liveOverlay.close();return;}
        liveOverlay.open(LiveOverlay.OPTIONS,"直播设置","设置","选项","← → 换列    ·    确定应用    ·    返回收起",Arrays.asList("线路选择","连接超时","换台设置","画面比例"),0,section->{
            if(section==0){
                ArrayList<String> lines=new ArrayList<>();int count=liveQueue.channels.get(liveIndex).lines.size();
                for(int i=0;i<count;i++)lines.add("线路 "+(i+1));
                return new LiveOverlay.Page(lines,liveLine,i->{liveOverlay.close();if(i!=liveLine||terminal)tune(liveIndex,i);else reveal();});
            }
            if(section==1){
                ArrayList<String> values=new ArrayList<>();int chosen=-1;
                for(int i=0;i<TIMEOUTS.length;i++){values.add(TIMEOUTS[i]+" 秒");if(TIMEOUTS[i]==liveTimeout)chosen=i;}
                return new LiveOverlay.Page(values,chosen,i->{liveTimeout=TIMEOUTS[i];livePrefs.edit().putInt("liveConnectSeconds",liveTimeout).apply();liveOverlay.refreshItems();});
            }
            if(section==3)return new LiveOverlay.Page(Arrays.asList("原比例","铺满全屏（拉伸）"),fillScreen?1:0,i->{setFill(i==1);liveOverlay.refreshItems();});
            return new LiveOverlay.Page(Arrays.asList("换台方向："+(reverseChannel?"反转":"默认"),"跨分组换台："+(crossGroup?"开":"关")),-1,i->{
                if(i==0){reverseChannel=!reverseChannel;livePrefs.edit().putBoolean("liveReverseChannel",reverseChannel).apply();}
                else{crossGroup=!crossGroup;livePrefs.edit().putBoolean("liveCrossGroup",crossGroup).apply();}
                liveOverlay.refreshItems();
            });
        });
    }
    @Override public void onBackPressed(){
        if(toolbarFocused){closeToolbar();return;}
        if(liveOverlay!=null){
            if(liveOverlay.kind()!=LiveOverlay.CLOSED){liveOverlay.close();exitLiveAt=0;return;}
            if(!digits.isEmpty()){clearChannelNumber();return;}
            long now=SystemClock.uptimeMillis();
            if(exitLiveAt==0||now-exitLiveAt>2000){exitLiveAt=now;Toast.makeText(this,"再按一次返回退出直播",Toast.LENGTH_SHORT).show();return;}
        }
        super.onBackPressed();
    }
    @Override protected void onResume(){super.onResume();if(uri==null&&vodRoutes==null)return;active=true;if(!terminal)load(false);}
    @Override protected void onPause(){active=false;if(fullscreenStatus!=null)fullscreenStatus.clear();clearChannelNumber();clearVodSwipe();exitLiveAt=0;tuneGeneration++;if(tuning!=null)tuning.cancel(true);handler.removeCallbacksAndMessages(null);if(ready){video.pause();save();}ready=false;video.stopPlayback();screen(false);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("offset",ready?position():offset);b.putBoolean("play",wantPlay);b.putInt("liveIndex",liveIndex);b.putInt("liveLine",liveLine);b.putInt("vodLine",vodLine);b.putInt("episodeIndex",episodeIndex);b.putBoolean("cacheRoute",cacheRoute);b.putFloat("rate",playbackRate);b.putBoolean("fill",fillScreen);}
    @Override protected void onDestroy(){if(tuner!=null)tuner.shutdownNow();if(liveQueue!=null&&isFinishing())TvLive.close(liveQueue.id);if(playlist!=null&&isFinishing())VodRoutes.close(playlist.id);handler.removeCallbacksAndMessages(null);if(dialog!=null)dialog.dismiss();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)fullscreen(this);}
}
