package cn.localvideo.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.UiModeManager;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.StateListDrawable;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import org.json.JSONObject;
import java.util.Map;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import static cn.localvideo.tv.Ui.*;

/** TV remote shortcuts and touch controls share the same playback state. */
public final class PlayerActivity extends Activity {
    private VideoView video; private LinearLayout panel; private TextView title,status,clock,center;
    private ProgressBar bar; private SeekBar touchProgress; private LinearLayout touchControls;
    private TextView keys,touchToggle,touchBackwards,touchForwards;
    private boolean touchMode,dragging; private final Handler handler=new Handler(); private History history;
    private String uri,name,key,source; private boolean live; private Map<String,String> headers; private int offset,duration; private boolean ready,active,wantPlay=true,terminal,seekPending;
    static final int NEXT_EPISODE=101;
    private int drawnSecond=-1,drawnProgress=-1;
    private long hideAt,lastWrite,seekAt; private AlertDialog dialog;
    private final Runnable timeout=()->{if(active&&!ready&&!terminal)problem();};
    private final Runnable tick=new Runnable(){public void run(){if(!active||terminal)return;
        if(ready){if(!dragging)renderPosition(position());if(!dragging&&wantPlay&&video.isPlaying()&&SystemClock.uptimeMillis()>hideAt)panel.setVisibility(View.GONE);
            if(video.isPlaying()&&SystemClock.uptimeMillis()-lastWrite>5000)save();}
        handler.postDelayed(this,500);
    }};
    @Override public void onCreate(Bundle state){super.onCreate(state);fullscreen(this);setVolumeControlStream(AudioManager.STREAM_MUSIC);
        uri=getIntent().getStringExtra("uri");name=getIntent().getStringExtra("name");source=getIntent().getStringExtra("source");if(uri==null){finish();return;}
        key=getIntent().getStringExtra("key");boolean online=key!=null;if(!online)key=uri;live=getIntent().getBooleanExtra("live",false);
        try{String raw=getIntent().getStringExtra("headers");if(raw!=null)headers=TvData.headers(new JSONObject(raw));}catch(Exception ignored){}
        history=new History(this,online);History.Entry e=live?null:history.get(key);offset=state!=null?state.getInt("offset"):e==null?0:e.position;wantPlay=state==null||state.getBoolean("play");
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);setContentView(frame);
        video=new VideoView(this);video.setFocusable(false);frame.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        View tapArea=new View(this);tapArea.setContentDescription("显示或隐藏播放控制");tapArea.setOnClickListener(v->tapVideo());
        tapArea.setFocusable(false);frame.addView(tapArea,new FrameLayout.LayoutParams(-1,-1));
        boolean compact=getResources().getConfiguration().screenHeightDp<435;
        center=text(this,"正在打开影片…",24,INK,true);center.setGravity(Gravity.CENTER);center.setBackground(shape(this,0xe0202e35,0));pad(center,20,12);frame.addView(center,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        panel=new LinearLayout(this);panel.setOrientation(1);pad(panel,compact?19:36,compact?9:14);panel.setBackgroundColor(0xf017242d);panel.setClickable(true);panel.setFocusable(false);
        frame.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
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
        touchButton(live?"返回频道":"返回选片",this::finish,false);
        if(!live)touchBackwards=touchButton("快退 10 秒",()->skip(-10000),false);
        touchToggle=touchButton("暂停",()->{if(ready&&!terminal)playback(!wantPlay);},true);
        if(!live)touchForwards=touchButton("快进 10 秒",()->skip(10000),false);
        UiModeManager modes=(UiModeManager)getSystemService(UI_MODE_SERVICE);PackageManager pm=getPackageManager();
        touchMode=pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)&&!pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            &&(modes==null||modes.getCurrentModeType()!=Configuration.UI_MODE_TYPE_TELEVISION);
        syncControls();
        video.setOnPreparedListener(mp->{if(!active||terminal)return;handler.removeCallbacks(timeout);ready=true;duration=video.getDuration();bar.setMax(Math.max(1,duration));touchProgress.setMax(Math.max(1,duration));if(offset>0&&duration>0)seek(Math.min(offset,duration-1));if(wantPlay)video.start();update();reveal();});
        video.setOnCompletionListener(mp->{if(!active||!ready||terminal)return;terminal=true;ready=false;syncControls();if(!live)history.save(key,name,0,duration,true);offset=0;handler.removeCallbacks(tick);screen(false);center.setVisibility(View.GONE);
            boolean next=getIntent().getBooleanExtra("next",false);
            AlertDialog.Builder end=new AlertDialog.Builder(this).setTitle(live?"频道已停止播放":"影片已播完").setMessage(name).setOnCancelListener(d->finish());
            if(next)end.setPositiveButton("下一集",(d,w)->{setResult(NEXT_EPISODE);finish();}).setNegativeButton("返回选集",(d,w)->finish());
            else end.setPositiveButton("返回选片",(d,w)->finish()).setNegativeButton(live?"重新打开":"再看一次",(d,w)->load(true));dialog=end.show();});
        video.setOnErrorListener((mp,w,x)->{if(active&&!terminal)problem();return true;});
    }
    private void screen(boolean on){if(on)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    private void load(boolean replay){handler.removeCallbacksAndMessages(null);ready=false;terminal=false;seekPending=false;dragging=false;drawnSecond=drawnProgress=-1;if(replay){offset=0;wantPlay=true;}center.setText("正在打开影片…");center.setVisibility(View.VISIBLE);panel.setVisibility(View.VISIBLE);status.setText("正在读取");clock.setText("");bar.setProgress(0);touchProgress.setProgress(0);syncControls();
        try{setSource();handler.postDelayed(timeout,25000);handler.post(tick);}catch(RuntimeException e){problem();}}
    private void setSource(){
        Uri address=Uri.parse(uri);
        if(android.os.Build.VERSION.SDK_INT>=21){video.setVideoURI(address,headers);return;}
        if(headers!=null&&!headers.isEmpty())try{
            VideoView.class.getMethod("setVideoURI",Uri.class,Map.class).invoke(video,address,headers);return;
        }catch(Exception ignored){} // Some KitKat firmwares expose the two-argument API only internally.
        video.setVideoURI(address);
    }
    private void problem(){terminal=true;ready=false;syncControls();video.stopPlayback();handler.removeCallbacksAndMessages(null);screen(false);center.setVisibility(View.GONE);
        dialog=new AlertDialog.Builder(this).setTitle("这部影片暂时无法播放").setMessage("请检查网络或 U 盘是否连接，也可以换个线路重试。若只有此影片失败，可能是机顶盒不支持它的编码。").setPositiveButton("返回选片",(d,w)->finish()).setNegativeButton("重试",(d,w)->load(false)).setOnCancelListener(d->finish()).show();}
    private int position(){int p=Math.max(0,video.getCurrentPosition());if(seekPending){if(Math.abs(p-offset)<1500||SystemClock.uptimeMillis()-seekAt>2500)seekPending=false;else return offset;}return p;}
    private void seek(int target){target=Math.max(0,Math.min(target,duration-1));offset=target;seekPending=true;seekAt=SystemClock.uptimeMillis();video.seekTo(target);renderPosition(target);}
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
    private void syncControls(){
        bar.setVisibility(!live&&!touchMode?View.VISIBLE:View.GONE);keys.setVisibility(touchMode?View.GONE:View.VISIBLE);
        touchControls.setVisibility(touchMode?View.VISIBLE:View.GONE);touchProgress.setVisibility(touchMode&&!live?View.VISIBLE:View.GONE);
        touchProgress.setEnabled(canSeek());enable(touchToggle,ready&&!terminal);enable(touchBackwards,canSeek());enable(touchForwards,canSeek());
        touchToggle.setText(wantPlay?"暂停":"播放");
    }
    private static void enable(View v,boolean enabled){if(v!=null){v.setEnabled(enabled);v.setAlpha(enabled?1f:.52f);}}
    private void tapVideo(){
        if(terminal)return;
        if(!touchMode){touchMode=true;syncControls();reveal();return;}
        if(panel.getVisibility()==View.VISIBLE&&ready&&wantPlay&&video.isPlaying())panel.setVisibility(View.GONE);else reveal();
    }
    private void save(){if(ready&&!terminal){offset=position();if(!live)history.save(key,name,offset,duration,false);lastWrite=SystemClock.uptimeMillis();}}
    private void update(){screen(wantPlay);center.setText("已暂停");center.setVisibility(wantPlay?View.GONE:View.VISIBLE);status.setText((wantPlay?"播放中":"已暂停")+(source==null||source.isEmpty()?"":"   ·   "+source));syncControls();}
    private void reveal(){panel.setVisibility(View.VISIBLE);hideAt=SystemClock.uptimeMillis()+4500;}
    private void playback(boolean play){wantPlay=play;if(play)video.start();else{video.pause();save();}update();reveal();}
    @Override public boolean dispatchKeyEvent(KeyEvent e){int key=e.getKeyCode();boolean toggle=key==23||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||key==KeyEvent.KEYCODE_SPACE;
        boolean left=key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_MEDIA_REWIND,right=key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        if(!terminal&&(toggle||left||right||key==KeyEvent.KEYCODE_MEDIA_PLAY||key==KeyEvent.KEYCODE_MEDIA_PAUSE||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN)){
            if(e.getAction()==KeyEvent.ACTION_DOWN&&ready){if((left||right)&&!live&&duration>0){if(e.getRepeatCount()%4==0)skip(left?-10000:10000);}else if(e.getRepeatCount()==0){if(toggle)playback(!wantPlay);else if(key==KeyEvent.KEYCODE_MEDIA_PLAY)playback(true);else if(key==KeyEvent.KEYCODE_MEDIA_PAUSE)playback(false);}reveal();}return true;
        }return super.dispatchKeyEvent(e);
    }
    @Override protected void onResume(){super.onResume();if(uri==null)return;active=true;if(!terminal)load(false);}
    @Override protected void onPause(){active=false;handler.removeCallbacksAndMessages(null);if(ready){video.pause();save();}ready=false;video.stopPlayback();screen(false);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("offset",ready?position():offset);b.putBoolean("play",wantPlay);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);if(dialog!=null)dialog.dismiss();super.onDestroy();}
    @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)fullscreen(this);}
}
