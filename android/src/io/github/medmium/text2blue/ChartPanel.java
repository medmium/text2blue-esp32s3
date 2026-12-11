package io.github.medmium.text2blue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An inline browser between the original toolbar and chat messages. */
final class ChartPanel {
    // Public resource IDs of the pinned base APK.
    static final int APP_BAR=0x7f080051, CHAT_INPUT=0x7f0800ac;
    private static final int INK=0xff172d35, MUTED=0xff52666c, ACCENT=0xff11635f, PALE=0xffe6f3ee;
    final Activity host;
    final EditText chat;
    final LinearLayout shell,content,head,nav,crumbs;
    final TextView indicator,contextAction,empty,up;
    final HorizontalScrollView crumbScroll;
    final ListView list;
    ChartStore store;
    long current=ChartStore.HOME;
    boolean expanded;
    long revealed=-1;
    ItemRow editing;
    List<ChartStore.Node> items=Collections.emptyList();

    ChartPanel(Activity host) {
        this.host=host;chat=(EditText)host.findViewById(CHAT_INPUT);
        LinearLayout bar=(LinearLayout)host.findViewById(APP_BAR);
        shell=column();shell.setBackgroundColor(Color.WHITE);bar.addView(shell,-1,-2);
        head=row();head.setPadding(dp(14),0,dp(12),0);head.setBackgroundColor(0xfff2f7f5);
        head.setFocusable(true);shell.addView(head,-1,dp(46));
        TextView title=text("病历模板",16,INK);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        indicator=text("",14,ACCENT);head.addView(indicator);
        head.setOnClickListener(new View.OnClickListener(){public void onClick(View v){show(!expanded);}});
        content=column();shell.addView(content,-1,-2);
        nav=row();nav.setPadding(dp(8),0,dp(6),0);content.addView(nav,-1,dp(44));
        up=text("‹",24,ACCENT);up.setGravity(Gravity.CENTER);up.setFocusable(true);up.setContentDescription("返回上一级目录");
        nav.addView(up,dp(40),-1);
        up.setOnClickListener(new View.OnClickListener(){public void onClick(View v){back();}});
        crumbScroll=new HorizontalScrollView(host);crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbs=row();crumbScroll.addView(crumbs);nav.addView(crumbScroll,new LinearLayout.LayoutParams(0,-1,1));
        contextAction=text("",14,ACCENT);contextAction.setPadding(dp(8),0,dp(8),0);contextAction.setGravity(Gravity.CENTER);
        contextAction.setFocusable(true);nav.addView(contextAction,-2,-1);
        contextAction.setOnClickListener(new View.OnClickListener(){public void onClick(View v){addHere();}});
        list=new ListView(host);list.setItemsCanFocus(true);list.setDividerHeight(0);content.addView(list,-1,dp(48));
        empty=text("",14,MUTED);empty.setPadding(dp(16),0,dp(16),0);empty.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(empty,-1,dp(50));
        View line=new View(host);line.setBackgroundColor(0xffd9e4df);shell.addView(line,-1,dp(1));
        show(false);
    }
    int dp(float n){return Math.round(host.getResources().getDisplayMetrics().density*n);}
    LinearLayout row(){LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    LinearLayout column(){LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView text(String s,int sp,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(sp);t.setTextColor(color);return t;}
    void toast(String msg){Toast.makeText(host,msg,Toast.LENGTH_SHORT).show();}
    boolean back(){
        if(!expanded)return false;
        if(editing!=null){editing.cancel();return true;}
        if(revealed!=-1){reveal(-1);return true;}
        if(current!=ChartStore.HOME)navigate(store.get(current).parent);else show(false);
        return true;
    }
    void close(){if(editing!=null)editing.cancel();if(store!=null)store.close();}
    void show(boolean open){
        if(open){
            try {if(store==null)store=new ChartStore(host);render();}
            catch(RuntimeException e){toast("模板库暂时无法读取");return;}
            InputMethodManager im=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(im!=null)im.hideSoftInputFromWindow(chat.getWindowToken(),0);
        }
        if(!open){if(editing!=null)editing.cancel();reveal(-1);}
        expanded=open;content.setVisibility(open?View.VISIBLE:View.GONE);
        indicator.setText(open?"收起  ▴":"展开  ▾");head.setContentDescription(open?"收起病历模板":"展开病历模板");
    }
    void navigate(long to){current=to;render();}
    void render(){
        if(editing!=null)editing.cancel();
        revealed=-1;
        ChartStore.Node dir=store.get(current);
        up.setVisibility(current==ChartStore.HOME?View.GONE:View.VISIBLE);
        ArrayList<ChartStore.Node> path=new ArrayList<ChartStore.Node>();path.add(dir);
        while(path.get(path.size()-1).id!=ChartStore.HOME)path.add(store.get(path.get(path.size()-1).parent));
        Collections.reverse(path);crumbs.removeAllViews();
        for(final ChartStore.Node node:path){
            if(crumbs.getChildCount()>0)crumbs.addView(text(" › ",15,MUTED));
            TextView t=text(node.title,14,node.id==current?INK:ACCENT);
            t.setSingleLine();t.setMaxWidth(dp(160));t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);t.setPadding(dp(4),0,dp(4),0);
            if(node.id==current)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            else {t.setFocusable(true);t.setOnClickListener(new View.OnClickListener(){public void onClick(View v){navigate(node.id);}});}
            crumbs.addView(t,-2,dp(44));
        }
        crumbScroll.post(new Runnable(){public void run(){crumbScroll.fullScroll(View.FOCUS_RIGHT);}});
        contextAction.setText(dir.kind==ChartStore.ROOT?"＋ 科室":dir.kind==ChartStore.DEPT?"＋ 病种":"＋ 新建");
        contextAction.setContentDescription(dir.kind==ChartStore.ROOT?"新建科室":dir.kind==ChartStore.DEPT?"新建病种":"新建目录或模板");
        items=store.children(current);
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public ChartStore.Node getItem(int i){return items.get(i);}
            public long getItemId(int i){return getItem(i).id;}
            public boolean hasStableIds(){return true;}
            public View getView(int i,View convert,ViewGroup parent){
                ChartStore.Node n=getItem(i);
                if(editing!=null && editing.node.id==n.id)return editing.swipe;
                if(convert!=null && convert.getTag() instanceof ItemRow){
                    ItemRow old=(ItemRow)convert.getTag();if(old.node==n)return convert;
                }
                return new ItemRow(n).swipe;
            }
        });
        list.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        list.getLayoutParams().height=dp(48)*Math.min(items.size(),host.getResources().getConfiguration().screenHeightDp<560?2:4);
        list.requestLayout();list.setSelection(0);
        empty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
        empty.setText(dir.kind==ChartStore.ROOT?"还没有科室，点上方「＋ 科室」开始。":dir.kind==ChartStore.DEPT?"点「＋ 病种」创建病种及两份常用文书。":"这里还没有条目，点「＋ 新建」添加。");
    }
    final class ItemRow implements ChartNameField.Actions {
        ChartStore.Node node;
        final LinearLayout face;
        final ChartNameField name;
        final TextView arrow,save,cancel,delete;
        final ChartSwipeRow swipe;
        ItemRow(ChartStore.Node item){
            node=item;boolean doc=node.kind==ChartStore.DOC;
            face=row();face.setFocusable(true);
            face.setPadding(dp(14),0,dp(6),0);face.setBackgroundColor(Color.WHITE);
            TextView badge=text(ChartStore.type(node.kind),12,doc?0xff385284:ACCENT);
            GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(5));bg.setColor(doc?0xffe9eef9:PALE);badge.setBackground(bg);
            badge.setPadding(dp(6),dp(3),dp(6),dp(3));face.addView(badge);
            name=new ChartNameField(host,node.title,ChartStore.type(node.kind)+"名称",this);
            face.addView(name,new LinearLayout.LayoutParams(0,dp(40),1));
            arrow=text("›",20,MUTED);arrow.setPadding(0,0,dp(8),0);face.addView(arrow);
            save=button("完成","保存名称");cancel=button("取消","取消改名");
            save.setOnClickListener(new View.OnClickListener(){public void onClick(View v){save();}});
            cancel.setOnClickListener(new View.OnClickListener(){public void onClick(View v){cancel();}});
            face.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
                if(editing==ItemRow.this)return;
                if(editing!=null)editing.cancel();
                boolean closing=revealed==node.id;reveal(-1);if(closing)return;
                if(node.kind==ChartStore.DOC)preview(node);else navigate(node.id);
            }});
            face.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){begin();return true;}});
            delete=text("删除",15,Color.WHITE);delete.setGravity(Gravity.CENTER);
            delete.setBackgroundColor(0xffa92e32);delete.setFocusable(true);
            delete.setOnClickListener(new View.OnClickListener(){public void onClick(View v){reveal(-1);confirmDelete(node);}});
            swipe=new ChartSwipeRow(host,node.id,face,delete,dp(76),revealed==node.id,
                new ChartSwipeRow.Listener(){public void reveal(long id){ChartPanel.this.reveal(id);}});
            swipe.setLayoutParams(new AbsListView.LayoutParams(-1,dp(48)));swipe.setTag(this);display(false);
        }
        TextView button(String title,String desc){
            TextView b=text(title,14,ACCENT);b.setGravity(Gravity.CENTER);b.setContentDescription(desc);
            b.setFocusable(true);face.addView(b,dp(48),-1);return b;
        }
        void display(boolean active){
            face.setContentDescription(active?null:ChartStore.type(node.kind)+"："+node.title);
            delete.setContentDescription("删除："+node.title);
            arrow.setVisibility(!active && node.kind!=ChartStore.DOC?View.VISIBLE:View.GONE);
            save.setVisibility(active?View.VISIBLE:View.GONE);cancel.setVisibility(active?View.VISIBLE:View.GONE);
            swipe.editing=active;
        }
        void begin(){
            if(editing==this)return;
            if(editing!=null)editing.cancel();
            reveal(-1);editing=this;swipe.setHasTransientState(true);
            display(true);name.setMode(true);name.requestFocus();name.selectAll();
            name.post(new Runnable(){public void run(){
                if(editing!=ItemRow.this)return;
                InputMethodManager im=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
                if(im!=null)im.showSoftInput(name,InputMethodManager.SHOW_IMPLICIT);
            }});
        }
        public void save(){
            if(editing!=this)return;
            try{
                store.rename(node.id,name.getText().toString());node=store.get(node.id);
                for(int i=0;i<items.size();i++)if(items.get(i).id==node.id){items.set(i,node);break;}
                finish();
            }catch(IllegalArgumentException error){name.setError(error.getMessage());name.requestFocus();}
            catch(RuntimeException error){toast("名称未保存，请重试");}
        }
        public void cancel(){if(editing==this)finish();}
        void finish(){
            editing=null;
            InputMethodManager im=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(im!=null && name.getWindowToken()!=null)im.hideSoftInputFromWindow(name.getWindowToken(),0);
            name.setMode(false);name.setText(node.title);display(false);swipe.setHasTransientState(false);
        }
    }
    void reveal(long id){
        if(id!=-1 && editing!=null)editing.cancel();
        revealed=id;
        for(int i=0;i<list.getChildCount();i++){
            View child=list.getChildAt(i);
            if(child instanceof ChartSwipeRow){ChartSwipeRow r=(ChartSwipeRow)child;r.setOpen(r.id==id);}
        }
    }
    void addHere(){
        if(editing!=null)editing.cancel();
        int k=store.get(current).kind;
        if(k==ChartStore.ROOT || k==ChartStore.DEPT){form(null,k==ChartStore.ROOT?ChartStore.DEPT:ChartStore.DISEASE);return;}
        new AlertDialog.Builder(host).setTitle("新建条目").setItems(new String[]{"新建目录","新建模板"},
            new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
                form(null,which==0?ChartStore.FOLDER:ChartStore.DOC);
            }}).setNegativeButton("取消",null).show();
    }
    void confirmDelete(final ChartStore.Node node){
        String details=node.kind==ChartStore.DOC?"此模板将从本机删除。":"其中的全部子目录和模板也会删除。";
        new AlertDialog.Builder(host).setTitle("删除“"+node.title+"”？").setMessage(details)
            .setNegativeButton("取消",null).setPositiveButton("删除",new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface dialog,int which){
                    try{store.remove(node.id);render();}catch(RuntimeException e){toast("未能删除，请重试");}
                }}).show();
    }
    void form(final ChartStore.Node original,final int kind){
        final boolean doc=kind==ChartStore.DOC;
        LinearLayout fields=column();fields.setPadding(dp(20),dp(8),dp(20),dp(4));fields.setFocusableInTouchMode(true);
        final EditText name=new EditText(host);name.setSingleLine();name.setHint(ChartStore.type(kind)+"名称");
        name.setContentDescription(ChartStore.type(kind)+"名称");if(original==null)fields.addView(name,-1,-2);
        final EditText body=new EditText(host);
        if(doc){
            body.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            body.setMinLines(5);body.setGravity(Gravity.TOP|Gravity.START);body.setHint("填写可重复使用的空白文书或提示语");
            body.setContentDescription("模板正文");fields.addView(body,-1,-2);
        }else if(kind==ChartStore.DISEASE && original==null){
            TextView hint=new TextView(host);hint.setText("创建后会自动添加「入院记录」和「首次病程记录」。");fields.addView(hint);
        }
        if(original!=null)body.setText(store.body(original.id));
        ScrollView sc=new ScrollView(host);sc.addView(fields);
        final AlertDialog d=new AlertDialog.Builder(host)
            .setTitle((original==null?"新建":"编辑")+ChartStore.type(kind)).setView(sc)
            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        d.show();
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            try{
                long id;
                if(original==null)id=store.add(current,kind,name.getText().toString(),body.getText().toString());
                else {id=original.id;store.updateBody(id,body.getText().toString());}
                d.dismiss();
                if(original==null && !doc)navigate(id);
                else {render();for(int i=0;i<items.size();i++)if(items.get(i).id==id){list.setSelection(i);break;}}
            }catch(IllegalArgumentException e){EditText field=doc && (original!=null || (name.length()>0 && body.getText().toString().trim().isEmpty()))?body:name;
                field.setError(e.getMessage());field.requestFocus();}
            catch(RuntimeException e){toast("模板未保存，请检查本机存储空间");}
        }});
    }
    void preview(final ChartStore.Node node){
        final String body=store.body(node.id);
        ScrollView sc=new ScrollView(host);TextView text=new TextView(host);
        text.setTextSize(16);text.setText(body);text.setLineSpacing(dp(3),1);text.setTextIsSelectable(true);
        text.setPadding(dp(22),dp(10),dp(22),dp(8));sc.addView(text);
        new AlertDialog.Builder(host).setTitle(node.title).setView(sc).setNegativeButton("取消",null)
            .setNeutralButton("编辑",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){form(node,ChartStore.DOC);}})
            .setPositiveButton("插入聊天",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                Editable draft=chat.getText();int a=chat.getSelectionStart(),b=chat.getSelectionEnd();
                if(a<0 || b<0)a=b=draft.length();
                int at=Math.min(a,b),end=Math.max(a,b);draft.replace(at,end,body);
                chat.setSelection(Math.min(at+body.length(),draft.length()));
                toast("已插入输入框，可编辑后发送");
            }}).show();
    }
}
