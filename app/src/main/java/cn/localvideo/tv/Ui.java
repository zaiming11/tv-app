package cn.localvideo.tv;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

final class Ui {
    static final int BG=0xff101a22, PANEL=0xff1c2a34, INK=0xfff7f4ed, MUTED=0xffb2c3c9, GOLD=0xffffd48a, DARK=0xff15212b;
    static final int RAIL=0xff17252e, SELECTED=0xff273943;
    static Drawable railSurface(Context c){return shape(c,RAIL,0xff263740);}
    static void navStyle(TextView v,boolean current){
        boolean focus=v.hasFocus();v.setBackground(shape(v.getContext(),focus?GOLD:current?SELECTED:0x00000000,current&&!focus?0xff53636b:0));
        v.setTextColor(focus?DARK:current?INK:MUTED);
    }
    static int dp(Context c,int d){return Math.round(d*c.getResources().getDisplayMetrics().density);}
    static void pad(View v,int x,int y){int h=dp(v.getContext(),x),w=dp(v.getContext(),y);v.setPadding(h,w,h,w);}
    static GradientDrawable shape(Context c,int color,int stroke){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(c,6));if(stroke!=0)g.setStroke(dp(c,2),stroke);return g;}
    static TextView text(Context c,String s,int size,int color,boolean bold){TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);if(bold)t.setTypeface(Typeface.DEFAULT,1);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    static TextView button(Context c,String s){TextView v=text(c,s,20,INK,true);v.setGravity(Gravity.CENTER_VERTICAL);pad(v,14,7);v.setFocusable(true);v.setClickable(true); style(v,false);v.setOnFocusChangeListener((a,f)->style(v,v.isSelected()));return v;}
    static void style(TextView v,boolean current){boolean focus=v.hasFocus();v.setBackground(shape(v.getContext(),focus?GOLD:current?0xff30444d:PANEL,0));v.setTextColor(focus?DARK:current?GOLD:INK);}
    static Drawable selector(Context c){StateListDrawable d=new StateListDrawable();d.addState(new int[]{android.R.attr.state_focused},shape(c,0xff31424a,GOLD));d.addState(new int[]{android.R.attr.state_pressed},shape(c,0xff31424a,GOLD));d.addState(new int[]{},shape(c,0x00000000,0));return d;}
    static void fullscreen(Activity a){a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
}

