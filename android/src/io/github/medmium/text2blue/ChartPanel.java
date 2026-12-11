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
        list=new ListView(host);list.setDividerHeight(0);content.addView(list,-1,dp(48));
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
        if(revealed!=-1){reveal(-1);return true;}
        if(current!=ChartStore.HOME)navigate(store.get(current).parent);else show(false);
        return true;
    }
    void close(){if(store!=null)store.close();}
    void show(boolean open){
        if(open){
            try {if(store==null)store=new ChartStore(host);render();}
            catch(RuntimeException e){toast("模板库暂时无法读取");return;}
            InputMethodManager im=(InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE);
            if(im!=null)im.hideSoftInputFromWindow(chat.getWindowToken(),0);
        }
        if(!open)reveal(-1);
        expanded=open;content.setVisibility(open?View.VISIBLE:View.GONE);
        indicator.setText(open?"收起  ▴":"展开  ▾");head.setContentDescription(open?"收起病历模板":"展开病历模板");
    }
    void navigate(long to){current=to;render();}
    void render(){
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
            public View getView(int i,View convert,ViewGroup parent){return itemRow(getItem(i));}
        });
        list.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        list.getLayoutParams().height=dp(48)*Math.min(items.size(),host.getResources().getConfiguration().screenHeightDp<560?2:4);
        list.requestLayout();list.setSelection(0);
        empty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
        empty.setText(dir.kind==ChartStore.ROOT?"还没有科室，点上方「＋ 科室」开始。":dir.kind==ChartStore.DEPT?"点「＋ 病种」创建病种及两份常用文书。":"这里还没有条目，点「＋ 新建」添加。");
    }
    View itemRow(final ChartStore.Node node){
        final boolean doc=node.kind==ChartStore.DOC;
        LinearLayout open=row();open.setFocusable(true);open.setContentDescription(ChartStore.type(node.kind)+"："+node.title);
        open.setPadding(dp(14),0,dp(14),0);open.setBackgroundColor(Color.WHITE);
        TextView badge=text(ChartStore.type(node.kind),12,doc?0xff385284:ACCENT);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(5));bg.setColor(doc?0xffe9eef9:PALE);badge.setBackground(bg);
        badge.setPadding(dp(6),dp(3),dp(6),dp(3));open.addView(badge);
        TextView name=text(node.title,15,INK);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(dp(10),0,dp(6),0);open.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        if(!doc)open.addView(text("›",20,MUTED));
        open.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            boolean closing=revealed==node.id;reveal(-1);if(closing)return;
            if(doc)preview(node);else navigate(node.id);
        }});
        open.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){
            reveal(-1);form(node,node.kind,true);return true;
        }});
        TextView delete=text("删除",15,Color.WHITE);delete.setGravity(Gravity.CENTER);
        delete.setBackgroundColor(0xffa92e32);delete.setContentDescription("删除："+node.title);delete.setFocusable(true);
        delete.setOnClickListener(new View.OnClickListener(){public void onClick(View v){reveal(-1);confirmDelete(node);}});
        ChartSwipeRow r=new ChartSwipeRow(host,node.id,open,delete,dp(76),revealed==node.id,
            new ChartSwipeRow.Listener(){public void reveal(long id){ChartPanel.this.reveal(id);}});
        r.setLayoutParams(new AbsListView.LayoutParams(-1,dp(48)));return r;
    }
    void reveal(long id){
        revealed=id;
        for(int i=0;i<list.getChildCount();i++){
            View child=list.getChildAt(i);
            if(child instanceof ChartSwipeRow){ChartSwipeRow r=(ChartSwipeRow)child;r.setOpen(r.id==id);}
        }
    }
    void addHere(){
        int k=store.get(current).kind;
        if(k==ChartStore.ROOT || k==ChartStore.DEPT){form(null,k==ChartStore.ROOT?ChartStore.DEPT:ChartStore.DISEASE,false);return;}
        new AlertDialog.Builder(host).setTitle("新建条目").setItems(new String[]{"新建目录","新建模板"},
            new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int which){
                form(null,which==0?ChartStore.FOLDER:ChartStore.DOC,false);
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
    void form(final ChartStore.Node original,final int kind,final boolean rename){
        final boolean doc=kind==ChartStore.DOC;
        LinearLayout fields=column();fields.setPadding(dp(20),dp(8),dp(20),dp(4));fields.setFocusableInTouchMode(true);
        final EditText name=new EditText(host);name.setSingleLine();name.setHint(ChartStore.type(kind)+"名称");
        name.setContentDescription(ChartStore.type(kind)+"名称");if(original==null || rename)fields.addView(name,-1,-2);
        final EditText body=new EditText(host);
        if(doc && !rename){
            body.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            body.setMinLines(5);body.setGravity(Gravity.TOP|Gravity.START);body.setHint("填写可重复使用的空白文书或提示语");
            body.setContentDescription("模板正文");fields.addView(body,-1,-2);
        }else if(kind==ChartStore.DISEASE && original==null){
            TextView hint=new TextView(host);hint.setText("创建后会自动添加「入院记录」和「首次病程记录」。");fields.addView(hint);
        }
        if(original!=null){
            if(rename){name.setText(original.title);name.setSelectAllOnFocus(true);}
            else body.setText(store.body(original.id));
        }
        ScrollView sc=new ScrollView(host);sc.addView(fields);
        final AlertDialog d=new AlertDialog.Builder(host)
            .setTitle((original==null?"新建":rename?"重命名":"编辑")+ChartStore.type(kind)).setView(sc)
            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        d.show();
        if(rename){name.requestFocus();name.selectAll();}
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            try{
                long id;
                if(original==null)id=store.add(current,kind,name.getText().toString(),body.getText().toString());
                else {id=original.id;if(rename)store.rename(id,name.getText().toString());else store.updateBody(id,body.getText().toString());}
                d.dismiss();
                if(original==null && !doc)navigate(id);
                else {render();for(int i=0;i<items.size();i++)if(items.get(i).id==id){list.setSelection(i);break;}}
            }catch(IllegalArgumentException e){EditText field=doc && !rename && (original!=null || (name.length()>0 && body.getText().toString().trim().isEmpty()))?body:name;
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
            .setNeutralButton("编辑",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){form(node,ChartStore.DOC,false);}})
            .setPositiveButton("插入聊天",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){
                Editable draft=chat.getText();int a=chat.getSelectionStart(),b=chat.getSelectionEnd();
                if(a<0 || b<0)a=b=draft.length();
                int at=Math.min(a,b),end=Math.max(a,b);draft.replace(at,end,body);
                chat.setSelection(Math.min(at+body.length(),draft.length()));
                toast("已插入输入框，可编辑后发送");
            }}).show();
    }
}
