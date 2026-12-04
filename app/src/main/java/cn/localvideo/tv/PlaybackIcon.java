package cn.localvideo.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import static cn.localvideo.tv.Ui.*;

/** High-contrast native vector action; the label is provided to TalkBack and the focus hint. */
final class PlaybackIcon extends View {
    static final int DOWNLOAD=0, CANCEL=1, READY=2;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mode;
    PlaybackIcon(Context context){super(context);setFocusable(true);setClickable(true);}
    void mode(int mode){if(this.mode!=mode){this.mode=mode;invalidate();}}
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);info.setClassName("android.widget.Button");
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
    @Override protected void onDraw(Canvas canvas){
        boolean focus=hasFocus();float w=getWidth(),h=getHeight(),scale=dp(getContext(),24)/24f;
        paint.setStyle(Paint.Style.FILL);paint.setColor(focus?GOLD:isPressed()?0xff385361:PANEL);
        canvas.drawRoundRect(new android.graphics.RectF(0,0,w,h),dp(getContext(),6),dp(getContext(),6),paint);
        canvas.save();canvas.translate((w-24*scale)/2,(h-24*scale)/2);canvas.scale(scale,scale);
        paint.setColor(focus?DARK:INK);paint.setStrokeWidth(2);paint.setStrokeCap(Paint.Cap.ROUND);
        if(mode==CANCEL)canvas.drawRect(7,7,17,17,paint);
        else if(mode==READY){canvas.drawLine(5,12,10,17,paint);canvas.drawLine(10,17,19,7,paint);}
        else{
            canvas.drawLine(12,3,12,14,paint);canvas.drawLine(8,10,12,14,paint);canvas.drawLine(12,14,16,10,paint);
            canvas.drawLine(4,16,4,20,paint);canvas.drawLine(4,20,20,20,paint);canvas.drawLine(20,20,20,16,paint);
        }
        canvas.restore();
    }
}
