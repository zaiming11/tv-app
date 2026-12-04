package cn.localvideo.tv;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.text.TextUtils;
import android.view.*;
import android.util.SparseIntArray;
import android.util.SparseArray;
import android.widget.*;
import java.util.*;
import java.util.concurrent.Callable;
import static cn.localvideo.tv.Ui.*;

/** Shared poster grid with a fixed category sidebar on the site home. */
final class TvHomeView extends LinearLayout {
    private static final int SEARCH=2,CATEGORIES=3,FILMS=4;
    static final int FIRST_FILM=FILMS*1000,FIRST_CATEGORY=CATEGORIES*1000,FIRST_SEARCH=SEARCH*1000;
    interface Query {void run(String query);}
    static final class Search {
        final String hint, submitLabel; final Query query; final Runnable chooseSite; final boolean url; String text="";
        Search(String hint,Query query,Runnable chooseSite){this(hint,"搜索",query,chooseSite,false);}
        Search(String hint,String label,Query query,Runnable chooseSite,boolean url){this.hint=hint;submitLabel=label;this.query=query;this.chooseSite=chooseSite;this.url=url;}
    }
    interface Toggle {boolean run();}
    static final class Card {
        final String title,detail;final Runnable action;final TvData.Media art;final boolean active;final Toggle toggle;final Callable<TvData.Media> alternate;
        Card(String t,String d,Runnable a){this(t,d,a,null);}
        Card(String t,String d,Runnable a,TvData.Media art){this(t,d,a,art,false);}
        Card(String t,String d,Runnable a,TvData.Media art,boolean active){this(t,d,a,art,active,null);}
        Card(String t,String d,Runnable a,TvData.Media art,boolean active,Toggle toggle){this(t,d,a,art,active,toggle,null);}
        Card(String t,String d,Runnable a,TvData.Media art,boolean active,Toggle toggle,Callable<TvData.Media> alternate){title=t;detail=d;action=a;this.art=art;this.active=active;this.toggle=toggle;this.alternate=alternate;}
    }
    static final class Model {
        final ArrayList<Card> headers=new ArrayList<>(), history=new ArrayList<>(), categories=new ArrayList<>(), films=new ArrayList<>();
        String caption="",title="",description="",source="",categoriesTitle="",itemsTitle="",sidebarTitle="";boolean showStructure=true,posterTiles=true,detail=false;TvData.Media hero;Search search;
    }
    static final class Position {
        final int y,categoryY;final SparseIntArray strips;
        Position(int y,int categoryY,SparseIntArray strips){this.y=y;this.categoryY=categoryY;this.strips=strips;}
    }
    private final LinearLayout vertical,categoryList;
    private final ScrollView contentScroll,categoryScroll;
    private final int categoryWidth,categoryGap;
    private final SparseArray<HorizontalScrollView> strips=new SparseArray<>();
    private final ArrayList<ArrayList<View>> targets=new ArrayList<>();
    private final boolean compact;
    private Runnable leave;private boolean posterTiles;
    private int focus,activeCategory;
    private boolean split;
    private View lastContent;private boolean preferSearch;
    private TextView caption,categoryHeading;
    TvHomeView(Context c){
        super(c);setOrientation(HORIZONTAL);setFocusable(false);
        compact=c.getResources().getConfiguration().screenHeightDp<435;
        categoryWidth=TvSectionRail.width(c,compact);categoryGap=TvSectionRail.gap(compact);
        LinearLayout sidebar=new LinearLayout(c);sidebar.setOrientation(VERTICAL);sidebar.setBackground(railSurface(c));pad(sidebar,8,8);
        categoryHeading=text(c,"影片分类",compact?15:18,MUTED,true);pad(categoryHeading,8,6);sidebar.addView(categoryHeading,-1,-2);
        categoryScroll=scroller(c);categoryList=new LinearLayout(c);categoryList.setOrientation(VERTICAL);
        categoryScroll.addView(categoryList,new ScrollView.LayoutParams(-1,-2));sidebar.addView(categoryScroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout.LayoutParams sideSize=new LinearLayout.LayoutParams(dp(c,categoryWidth),-1);sideSize.rightMargin=dp(c,categoryGap);addView(sidebar,sideSize);
        contentScroll=scroller(c);vertical=new LinearLayout(c);vertical.setOrientation(VERTICAL);
        contentScroll.addView(vertical,new ScrollView.LayoutParams(-1,-2));addView(contentScroll,new LinearLayout.LayoutParams(0,-1,1));
    }
    private static ScrollView scroller(Context c){
        ScrollView view=new ScrollView(c);view.setFocusable(false);view.setVerticalScrollBarEnabled(false);return view;
    }
    int selected(){return focus;}
    void setCaption(String value){if(caption!=null)caption.setText(value);}
    Position position(){
        SparseIntArray saved=new SparseIntArray();for(int i=0;i<strips.size();i++)saved.put(strips.keyAt(i),strips.valueAt(i).getScrollX());
        return new Position(contentScroll.getScrollY(),categoryScroll.getScrollY(),saved);
    }
    void restore(Position saved){
        for(int i=0;i<strips.size();i++)strips.valueAt(i).scrollTo(saved==null?0:saved.strips.get(strips.keyAt(i)),0);
        contentScroll.scrollTo(0,saved==null?0:saved.y);
        if(saved!=null)categoryScroll.scrollTo(0,saved.categoryY);
    }
    void render(Model model,int selection,Runnable left){
        leave=left;focus=selection;posterTiles=model.posterTiles;preferSearch=!model.sidebarTitle.isEmpty()&&model.films.isEmpty();lastContent=null;vertical.removeAllViews();categoryList.removeAllViews();
        targets.clear();strips.clear();caption=null;activeCategory=0;
        split=(model.showStructure||!model.sidebarTitle.isEmpty())&&!model.categories.isEmpty();getChildAt(0).setVisibility(split?VISIBLE:GONE);
        categoryHeading.setText(model.sidebarTitle.isEmpty()?"影片分类":model.sidebarTitle);
        categoryScroll.scrollTo(0,0);
        if(model.detail)hero(model);
        else if(!model.title.isEmpty()){TextView title=text(getContext(),model.title,compact?22:27,INK,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);vertical.addView(title,-1,-2);}
        int width=Math.max(1,getResources().getConfiguration().screenWidthDp-60-(split?categoryWidth+categoryGap:0)),cols=Math.max(2,Math.min(7,width/(compact?105:134)));
        int cardWidth=(width-cols*(compact?5:8)-8)/cols;
        int posterHeight=compact?166:222;
        track("",model.headers,0,compact?36:43,compact?173:225,false,false);
        track(model.showStructure?"观看记录":"",model.history,1,compact?124:153,cardWidth,true,true);
        if(model.showStructure&&model.history.isEmpty()){
            TextView empty=text(getContext(),"还没有观看记录",compact?13:15,MUTED,false);vertical.addView(empty,-1,-2);
        }
        if(model.showStructure) section("站点内容");
        search(model.search);
        if(split)categoryRail(model.categories);
        else track(model.showStructure?"":model.categoriesTitle,model.categories,CATEGORIES,compact?32:37,model.detail?(compact?123:160):(compact?88:108),false,false);
        if(!model.itemsTitle.isEmpty()){TextView section=text(getContext(),model.itemsTitle,compact?17:21,INK,true);section.setPadding(0,dp(getContext(),8),0,0);vertical.addView(section,-1,-2);}
        if(!model.caption.isEmpty()){caption=text(getContext(),model.caption,compact?13:15,MUTED,false);caption.setPadding(0,dp(getContext(),5),0,dp(getContext(),3));caption.setMaxLines(2);caption.setEllipsize(TextUtils.TruncateAt.END);vertical.addView(caption,-1,-2);}
        for(int start=0;start<model.films.size();start+=cols){
            ArrayList<Card> films=new ArrayList<>(model.films.subList(start,Math.min(start+cols,model.films.size())));
            track("",films,FILMS+start/cols,posterTiles?posterHeight:(compact?44:55),cardWidth,true,posterTiles);
        }
    }
    private void categoryRail(List<Card> items){
        Context c=getContext();ArrayList<View> nodes=new ArrayList<>();targets.add(nodes);
        for(int i=0;i<items.size();i++){
            int index=i;Card item=items.get(i);if(item.active)activeCategory=index;
            TextView label=button(c,item.title);label.setTextSize(compact?16:19);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);pad(label,10,0);label.setSelected(item.active);navStyle(label,item.active);
            label.setOnFocusChangeListener((v,hasFocus)->{navStyle(label,item.active);if(hasFocus)focus=CATEGORIES*1000+index;});
            label.setOnClickListener(v->{focus=CATEGORIES*1000+index;item.action.run();});
            label.setOnKeyListener((v,key,event)->{
                if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER){if(event.getAction()==KeyEvent.ACTION_UP)v.performClick();return true;}
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                switch(key){
                    case KeyEvent.KEYCODE_DPAD_UP:if(index==0)leave.run();else nodes.get(index-1).requestFocus();return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:if(index+1<nodes.size())nodes.get(index+1).requestFocus();return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:enterContent();return true;
                    case KeyEvent.KEYCODE_DPAD_LEFT:return true;
                    default:return false;
                }
            });
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);size.topMargin=dp(c,8);label.setMinHeight(dp(c,compact?48:52));
            categoryList.addView(label,size);nodes.add(label);
        }
    }
    private void enterContent(){
        if(lastContent!=null&&lastContent.requestFocus())return;
        for(int group:preferSearch?new int[]{SEARCH,0,FILMS}:new int[]{FILMS,SEARCH,1,0})if(group<targets.size()&&!targets.get(group).isEmpty()&&targets.get(group).get(0).requestFocus())return;
    }
    private void goLeft(){
        if(split)targets.get(CATEGORIES).get(activeCategory).requestFocus();else leave.run();
    }
    private void recordContentFocus(View view,int group,int index){focus=group*1000+index;lastContent=view;}
    private void section(String title){
        Context c=getContext();TextView label=text(c,title,compact?17:21,INK,true);
        label.setPadding(0,dp(c,compact?5:10),0,dp(c,compact?3:5));vertical.addView(label,-1,-2);
    }
    private void search(Search search){
        ArrayList<View> row=new ArrayList<>();targets.add(row);if(search==null)return;
        Context c=getContext();LinearLayout strip=new LinearLayout(c);strip.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,dp(c,48));area.bottomMargin=dp(c,compact?5:8);vertical.addView(strip,area);
        final EditText field;
        if(search.query!=null){
            field=new EditText(c);field.setSingleLine();field.setInputType(InputType.TYPE_CLASS_TEXT|(search.url?InputType.TYPE_TEXT_VARIATION_URI:0));
            field.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            field.setTextSize(compact?16:18);field.setTextColor(INK);field.setHintTextColor(MUTED);field.setHint(search.hint);
            field.setText(search.text);field.setSelection(field.length());field.setSelectAllOnFocus(search.url);pad(field,13,3);field.setBackground(shape(c,PANEL,0));
            field.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){search.text=s.toString();}public void afterTextChanged(Editable s){}});
            field.setOnFocusChangeListener((v,f)->{v.setBackground(shape(c,PANEL,f?GOLD:0));if(f)recordContentFocus(v,SEARCH,0);});
            strip.addView(field,new LinearLayout.LayoutParams(0,-1,1));row.add(field);
        }else{
            field=null;TextView message=text(c,search.hint,compact?15:17,MUTED,false);message.setSingleLine();message.setEllipsize(TextUtils.TruncateAt.END);
            pad(message,13,3);message.setBackground(shape(c,PANEL,0));strip.addView(message,new LinearLayout.LayoutParams(0,-1,1));
        }
        Runnable submit=()->{
            if(field==null){search.chooseSite.run();return;}
            String query=field.getText().toString().trim();if(query.isEmpty()){field.requestFocusFromTouch();field.setError(search.url?"请输入直播源地址":"请输入片名");return;}
            InputMethodManager ime=(InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(ime!=null)ime.hideSoftInputFromWindow(field.getWindowToken(),0);
            search.query.run(query);
        };
        TextView button=button(c,field==null?"选片源":search.submitLabel);button.setTextSize(compact?16:18);button.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(c,field==null?87:78),-1);lp.leftMargin=dp(c,8);strip.addView(button,lp);row.add(button);
        int buttonIndex=row.size()-1;
        button.setOnFocusChangeListener((v,f)->{style(button,false);if(f)recordContentFocus(v,SEARCH,buttonIndex);});button.setOnClickListener(v->submit.run());
        button.setOnKeyListener((v,key,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(key==KeyEvent.KEYCODE_DPAD_UP){move(SEARCH,0,-1);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_DOWN){move(SEARCH,0,1);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_LEFT){if(field!=null)field.requestFocus();else goLeft();return true;}
            return key==KeyEvent.KEYCODE_DPAD_RIGHT;
        });
        if(field==null)return;
        field.setOnEditorActionListener((v,id,e)->{if(id!=EditorInfo.IME_ACTION_SEARCH)return false;submit.run();return true;});
        field.setOnKeyListener((v,key,e)->{
            if(key==KeyEvent.KEYCODE_DPAD_CENTER){if(e.getAction()==KeyEvent.ACTION_UP){InputMethodManager ime=(InputMethodManager)c.getSystemService(Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);}return true;}
            if(key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER){if(e.getAction()==KeyEvent.ACTION_UP)submit.run();return true;}
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(key==KeyEvent.KEYCODE_DPAD_UP){move(SEARCH,0,-1);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_DOWN){move(SEARCH,0,1);return true;}
            if(split&&key==KeyEvent.KEYCODE_DPAD_LEFT&&field.getSelectionStart()==0&&field.getSelectionEnd()==0){goLeft();return true;}
            if(key==KeyEvent.KEYCODE_DPAD_RIGHT&&field.getSelectionEnd()==field.length()&&field.getSelectionStart()==field.getSelectionEnd()){button.requestFocus();return true;}
            return false;
        });
    }
    private void hero(Model m){
        Context c=getContext();LinearLayout band=new LinearLayout(c);band.setGravity(Gravity.CENTER_VERTICAL);vertical.addView(band,-1,dp(c,compact?119:153));
        FrameLayout cover=new FrameLayout(c);cover.setBackground(shape(c,0xff233641,0));band.addView(cover,dp(c,compact?78:101),-1);
        TextView mark=text(c,"▶",compact?27:36,GOLD,true);mark.setGravity(Gravity.CENTER);cover.addView(mark,new FrameLayout.LayoutParams(-1,-1));
        ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,new FrameLayout.LayoutParams(-1,-1));if(m.hero!=null)image.post(()->TvArtwork.load(image,m.hero));
        LinearLayout copy=new LinearLayout(c);copy.setOrientation(1);copy.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams textWidth=new LinearLayout.LayoutParams(0,-1,1);textWidth.leftMargin=dp(c,compact?12:19);band.addView(copy,textWidth);
        TextView title=text(c,m.title,compact?23:29,INK,true);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);copy.addView(title,-1,-2);
        TextView source=text(c,m.source,compact?13:16,GOLD,false);source.setSingleLine();source.setEllipsize(TextUtils.TruncateAt.END);source.setPadding(0,dp(c,5),0,dp(c,5));copy.addView(source,-1,-2);
        TextView desc=text(c,m.description,compact?14:17,MUTED,false);desc.setMaxLines(compact?2:3);desc.setEllipsize(TextUtils.TruncateAt.END);copy.addView(desc,-1,-2);
    }
    boolean focusSelected(){
        int row=focus/1000,col=focus%1000;
        if(row<targets.size()&&!targets.get(row).isEmpty())return targets.get(row).get(Math.min(col,targets.get(row).size()-1)).requestFocusFromTouch();
        for(int i=targets.size()-1;i>=0;i--)if(!targets.get(i).isEmpty())return targets.get(i).get(0).requestFocusFromTouch();return false;
    }
    private void track(String title,ArrayList<Card> cards,int group,int height,int width,boolean showDetails,boolean poster){
        Context c=getContext();ArrayList<View> row=new ArrayList<>();targets.add(row);
        if(!title.isEmpty())section(title);
        if(cards.isEmpty())return;
        HorizontalScrollView strip=new HorizontalScrollView(c);strip.setHorizontalScrollBarEnabled(false);strip.setFocusable(false);strip.setClipToPadding(false);strip.setPadding(0,0,dp(c,8),0);strips.put(group,strip);
        LinearLayout lane=new LinearLayout(c);lane.setClipChildren(false);strip.addView(lane,new HorizontalScrollView.LayoutParams(-2,-1));
        LinearLayout.LayoutParams stripe=new LinearLayout.LayoutParams(-1,dp(c,height));if(group>=FILMS)stripe.topMargin=dp(c,compact?5:8);vertical.addView(strip,stripe);
        for(int i=0;i<cards.size();i++){
            Card item=cards.get(i);final int position=i;
            LinearLayout card=new LinearLayout(c);card.setOrientation(1);card.setGravity(poster?Gravity.TOP:Gravity.CENTER_VERTICAL);pad(card,poster?5:compact?8:10,poster?5:4);
            TextView check=null;
            if(poster){
                FrameLayout cover=new FrameLayout(c);cover.setBackground(shape(c,0xff1a2933,0));
                TextView mark=text(c,item.title.isEmpty()?"▶":item.title.substring(0,item.title.offsetByCodePoints(0,1)),compact?28:36,GOLD,true);mark.setGravity(Gravity.CENTER);cover.addView(mark,new FrameLayout.LayoutParams(-1,-1));
                ImageView image=new ImageView(c);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,new FrameLayout.LayoutParams(-1,-1));if(item.art!=null||item.alternate!=null)image.post(()->TvArtwork.load(image,item.art,item.alternate));
                if(item.toggle!=null){
                    check=text(c,"",compact?20:24,GOLD,true);check.setGravity(Gravity.CENTER);
                    FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(dp(c,compact?31:37),dp(c,compact?31:37),Gravity.TOP|Gravity.RIGHT);
                    badge.setMargins(dp(c,4),dp(c,4),dp(c,4),dp(c,4));cover.addView(check,badge);
                }
                LinearLayout.LayoutParams photo=new LinearLayout.LayoutParams(-1,0,1);photo.bottomMargin=dp(c,5);card.addView(cover,photo);
            }
            TextView name=text(c,item.title,compact?16:19,item.active?GOLD:INK,true);if(poster){name.setLines(3);name.setGravity(Gravity.TOP);}else name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);card.addView(name,-1,-2);
            if(showDetails&&!item.detail.isEmpty()){TextView d=text(c,item.detail,compact?12:14,MUTED,false);d.setSingleLine();d.setEllipsize(TextUtils.TruncateAt.END);d.setPadding(0,dp(c,2),0,0);card.addView(d,-1,-2);}
            final TextView badge=check;
            card.setSelected(item.active);card.setFocusable(true);card.setClickable(true);
            Runnable setState=()->{
                boolean chosen=card.isSelected(),focused=card.isFocused();
                card.setBackground(shape(c,focused?0xff384c54:chosen?0xff43525a:0xff263742,focused?GOLD:0));
                name.setTextColor(chosen?GOLD:INK);
                if(badge!=null){badge.setText(chosen?"✓":"□");badge.setTextColor(chosen?BG:INK);badge.setBackground(shape(c,chosen?GOLD:BG,0));}
                card.setContentDescription(item.title+(item.detail.isEmpty()?"":"，"+item.detail)+(item.toggle==null?"":chosen?"，已勾选":"，未勾选"));
            };
            setState.run();
            card.setOnFocusChangeListener((v,f)->{setState.run();if(f)recordContentFocus(v,group,position);});
            card.setOnClickListener(v->{focus=group*1000+position;if(item.toggle!=null){card.setSelected(item.toggle.run());setState.run();}else item.action.run();});
            card.setOnKeyListener((v,key,event)->{
                if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER){if(event.getAction()==KeyEvent.ACTION_UP)v.performClick();return true;}
                if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                switch(key){case KeyEvent.KEYCODE_DPAD_LEFT:
                        if(position>0)row.get(position-1).requestFocus();
                        else if(item.toggle!=null&&!targets.get(0).isEmpty())targets.get(0).get(0).requestFocus();
                        else goLeft();return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:if(position+1<row.size())row.get(position+1).requestFocus();return true;
                    case KeyEvent.KEYCODE_DPAD_UP:move(group,position,-1);return true;
                    case KeyEvent.KEYCODE_DPAD_DOWN:move(group,position,1);return true;default:return false;}
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(c,width),-1);lp.rightMargin=dp(c,compact?5:8);lane.addView(card,lp);row.add(card);
        }
    }
    private void move(int group,int col,int step){
        for(int g=group+step;g>=0&&g<targets.size();g+=step){if(split&&g==CATEGORIES)continue;ArrayList<View> r=targets.get(g);if(!r.isEmpty()){r.get(Math.min(col,r.size()-1)).requestFocus();return;}}if(step<0)leave.run();
    }
}
