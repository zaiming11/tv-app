package cn.localvideo.tv;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import static cn.localvideo.tv.Ui.*;

/** Fixed left pane: highlight the active branch separately from the remote's focus. */
final class TvSectionRail extends LinearLayout {
    static final class Node {
        final String title;final int depth;final Runnable open;
        Node(String title,Runnable open){this(title,0,open);}
        Node(String title,int depth,Runnable open){this.title=title;this.depth=depth;this.open=open;}
    }
    private final ScrollView scroll;
    private final LinearLayout rows;
    private final ArrayList<TextView> buttons=new ArrayList<>();
    private final boolean compact;
    private int active;

    static int width(Context c,boolean compact){return Math.max(108,Math.min(compact?148:184,c.getResources().getConfiguration().screenWidthDp/5));}
    static int gap(boolean compact){return compact?12:20;}
    static LayoutParams sideSize(Context c){boolean compact=c.getResources().getConfiguration().screenHeightDp<435;
        LayoutParams size=new LayoutParams(dp(c,width(c,compact)),-1);size.rightMargin=dp(c,gap(compact));return size;}
    TvSectionRail(Context c,String title){
        super(c);compact=c.getResources().getConfiguration().screenHeightDp<435;
        setOrientation(VERTICAL);setBackground(railSurface(c));pad(this,8,8);
        TextView heading=text(c,title,compact?15:18,MUTED,true);pad(heading,8,6);addView(heading,-1,-2);
        scroll=new ScrollView(c);scroll.setFocusable(false);scroll.setVerticalScrollBarEnabled(false);
        rows=new LinearLayout(c);rows.setOrientation(VERTICAL);scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        addView(scroll,new LayoutParams(-1,0,1));
    }
    void render(List<Node> nodes,int selected,Runnable up,Runnable right){
        Context c=getContext();active=selected;rows.removeAllViews();buttons.clear();
        for(int i=0;i<nodes.size();i++){
            final int index=i;Node node=nodes.get(i);TextView label=button(c,node.title);
            label.setTextSize(compact?16:19);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);label.setPadding(dp(c,10+Math.min(node.depth,3)*8),0,dp(c,6),0);
            label.setSelected(i==active);navStyle(label,i==active);
            label.setOnFocusChangeListener((v,f)->navStyle(label,label.isSelected()));
            label.setOnClickListener(v->node.open.run());
            label.setOnKeyListener((v,key,event)->{
                if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER){if(event.getAction()==KeyEvent.ACTION_UP)v.performClick();return true;}
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                switch(key){
                    case KeyEvent.KEYCODE_DPAD_UP:if(index==0)up.run();else buttons.get(index-1).requestFocus();return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:if(index+1<buttons.size())buttons.get(index+1).requestFocus();return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:right.run();return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:return true;
                    default:return false;
                }
            });
            LayoutParams size=new LayoutParams(-1,-2);size.topMargin=dp(c,8);label.setMinHeight(dp(c,compact?48:52));
            rows.addView(label,size);buttons.add(label);
        }
    }
    void focusActive(){if(active>=0&&active<buttons.size())buttons.get(active).requestFocusFromTouch();}
}
