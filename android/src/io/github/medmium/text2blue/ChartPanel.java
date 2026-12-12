package io.github.medmium.text2blue;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.view.WindowManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

/** An inline browser between the original toolbar and chat messages. */
final class ChartPanel {
    // Public resource IDs of the pinned base APK.
    static final int APP_BAR=0x7f080051, CHAT_INPUT=0x7f0800ac, EDITOR=0x7f08013e,
        HISTORY=0x7f0800f0, BACKSPACE=0x7f0800b1;
    private static final int HEADER_DP=54, NAV_DP=44, ROW_DP=48, PANEL_GAP=8;
    final Activity host;
    final ChatAppearance ui;
    final ChartFiles files;
    final EditText chat;
    final LinearLayout shell,content,head,nav;
    final ImageView indicator;
    final TextView contextAction,empty;
    final ChartTree tree=new ChartTree();
    final BaseAdapter adapter;
    final ListView list;
    final ChartDrag drag;
    final FrameLayout composer;
    ChartStore store;
    boolean expanded;
    long revealed=-1;
    int revealedSide=ChartSwipeRow.CLOSED;
    ItemRow editing;
    List<ChartTree.Row> items=Collections.emptyList();

    ChartPanel(Activity host) {
        this.host=host;ui=new ChatAppearance(host);files=new ChartFiles(this);chat=(EditText)host.findViewById(CHAT_INPUT);
        normalizeDraftLineEndings(chat);
        shell=column();shell.setBackground(ui.surface(ui.paper,ui.line,16));shell.setClipToOutline(true);
        shell.setPadding(dp(1),dp(1),dp(1),dp(1));
        composer=mountChatLayout();
        head=row();head.setPadding(dp(12),0,dp(14),0);head.setBackground(ui.touch(ui.paper,0,16));
        head.setFocusable(true);shell.addView(head,-1,dp(HEADER_DP));
        ImageView mark=new ImageView(host);mark.setImageDrawable(ui.icon(DeskIcon.Shape.LIBRARY,20,ui.accent));
        mark.setScaleType(ImageView.ScaleType.CENTER);mark.setBackground(ui.surface(ui.tint,0,9));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);head.addView(mark,dp(32),dp(32));
        TextView title=text("病历模板",17,ui.ink);title.setPadding(dp(10),0,0,0);title.setTypeface(ChatAppearance.MEDIUM);
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        indicator=new ImageView(host);indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(indicator,dp(18),dp(18));
        head.setOnClickListener(new View.OnClickListener(){public void onClick(View v){show(!expanded);}});
        content=column();shell.addView(content,-1,-2);
        nav=row();nav.setPadding(dp(8),0,dp(6),0);content.addView(nav,-1,dp(NAV_DP));
        TextView root=text("全部条目",13,ui.muted);root.setSingleLine();root.setPadding(dp(6),0,0,0);
        nav.addView(root,new LinearLayout.LayoutParams(0,-2,1));
        fileButton("导入",new View.OnClickListener(){public void onClick(View v){files.importFile();}});
        fileButton("导出",new View.OnClickListener(){public void onClick(View v){files.exportFile();}});
        contextAction=text("＋ 新建",14,ui.accent);contextAction.setPadding(dp(9),0,dp(10),0);contextAction.setGravity(Gravity.CENTER);
        contextAction.setBackground(ui.touch(ui.tint,0,10));contextAction.setTypeface(ChatAppearance.MEDIUM);
        contextAction.setFocusable(true);contextAction.setContentDescription("新建顶层条目");nav.addView(contextAction,-2,dp(36));
        contextAction.setOnClickListener(new View.OnClickListener(){public void onClick(View v){addAt(ChartStore.HOME);}});
        drag=new ChartDrag(this);content.addView(drag.hint,-1,dp(NAV_DP));
        list=new ListView(host){
            @Override public boolean dispatchDragEvent(android.view.DragEvent event){
                if(event.getLocalState()==drag)return drag.listEvent(event);
                return super.dispatchDragEvent(event);
            }
            @Override protected void onMeasure(int width,int height){
                int desired=dp(ROW_DP)*Math.min(7,items.size());
                int pixels=View.resolveSize(desired,height);
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(pixels,MeasureSpec.EXACTLY));
            }
        };
        list.setContentDescription("病历模板目录树");list.setItemsCanFocus(true);list.setDividerHeight(0);content.addView(list,-1,-2);
        adapter=new BaseAdapter(){
            public int getCount(){return items.size();}
            public ChartTree.Row getItem(int i){return items.get(i);}
            public long getItemId(int i){return getItem(i).node.id;}
            public boolean hasStableIds(){return true;}
            public View getView(int i,View convert,ViewGroup parent){
                ChartTree.Row r=getItem(i);
                if(editing!=null && editing.node.id==r.node.id)return editing.swipe;
                if(convert!=null && convert.getTag() instanceof ItemRow){
                    ItemRow old=(ItemRow)convert.getTag();if(old.row==r)return convert;
                }
                return new ItemRow(r).swipe;
            }
        };list.setAdapter(adapter);
        empty=text("",14,ui.muted);empty.setPadding(dp(16),0,dp(16),0);empty.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(empty,-1,dp(50));
        ui.toolbar();
        show(false);
    }
    // The base sender changes every LF to CR. Normalize pasted and imported
    // Windows line endings before that conversion makes CRLF indistinguishable from a blank line.
    private static void normalizeDraftLineEndings(EditText draft) {
        InputFilter[] original=draft.getFilters();
        InputFilter[] filters=Arrays.copyOf(original,original.length+1);
        filters[original.length]=new InputFilter() {
            public CharSequence filter(CharSequence src,int start,int end,Spanned dest,int from,int to) {
                if(TextUtils.indexOf(src,'\r',start,end)<0)return null;
                SpannableStringBuilder result=new SpannableStringBuilder(src,start,end);
                for(int i=end-1;i>=start;i--){
                    if(src.charAt(i)!='\r')continue;
                    int offset=i-start;
                    if(i+1<end && src.charAt(i+1)=='\n')result.delete(offset,offset+1);
                    else result.replace(offset,offset+1,"\n");
                }
                return result;
            }
        };
        draft.setFilters(filters);
    }
    private FrameLayout mountChatLayout(){
        View bar=host.findViewById(APP_BAR), editor=host.findViewById(EDITOR);
        View history=host.findViewById(HISTORY), backspace=host.findViewById(BACKSPACE);
        ViewGroup root=(ViewGroup)bar.getParent();
        FrameLayout.LayoutParams floating=new FrameLayout.LayoutParams((ViewGroup.MarginLayoutParams)backspace.getLayoutParams());
        floating.gravity=Gravity.BOTTOM|Gravity.END;
        root.removeView(bar);root.removeView(editor);root.removeView(history);root.removeView(backspace);

        LinearLayout page=column(), body=column(), middle=column();
        root.addView(page,-1,-1);
        page.setBackgroundColor(ui.canvas);
        page.addView(bar,-1,-2);
        page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        // The composer is measured first. Only the remaining height goes to the tree and messages.
        body.addView(middle,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout composer=new FrameLayout(host){
            @Override protected void onMeasure(int width,int height){
                if(MeasureSpec.getMode(height)==MeasureSpec.AT_MOST){
                    int available=MeasureSpec.getSize(height);
                    // Keep the toggle reachable even when a long draft fills a collapsed page.
                    int reserved=dp(HEADER_DP)+2*dp(1)+2*dp(PANEL_GAP);
                    if(expanded)reserved+=dp(NAV_DP)+dp(ROW_DP);
                    int desired=expanded?available/2:available;
                    int limit=Math.min(available,Math.max(dp(60),Math.min(desired,available-reserved)));
                    height=MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST);
                }
                super.onMeasure(width,height);
            }
        };
        body.addView(composer,-1,-2);composer.addView(editor,-1,-2);
        LinearLayout.LayoutParams panelSize=new LinearLayout.LayoutParams(-1,-2);
        panelSize.setMargins(dp(12),dp(PANEL_GAP),dp(12),dp(PANEL_GAP));middle.addView(shell,panelSize);
        FrameLayout messages=new FrameLayout(host);
        middle.addView(messages,new LinearLayout.LayoutParams(-1,0,1));
        messages.addView(history,-1,-1);
        ui.history(messages,(androidx.cardview.widget.CardView)history);
        messages.addView(backspace,floating);ui.composer(chat,editor);
        return composer;
    }
    int dp(float n){return Math.round(host.getResources().getDisplayMetrics().density*n);}
    private void fileButton(String label,View.OnClickListener action){
        TextView button=text(label,14,ui.accent);button.setGravity(Gravity.CENTER);
        button.setBackground(ui.touch(Color.TRANSPARENT,0,10));
        button.setFocusable(true);button.setContentDescription(label+"模板条目");
        nav.addView(button,dp(48),-1);button.setOnClickListener(action);
    }
    LinearLayout row(){LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    LinearLayout column(){LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.VERTICAL);return v;}
    TextView text(String s,int sp,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(sp);t.setTextColor(color);return t;}
    void toast(String msg){Toast.makeText(host,msg,Toast.LENGTH_SHORT).show();}
    boolean back(){
        if(!expanded)return false;
        if(editing!=null){editing.cancel();return true;}
        if(revealed!=-1){closeActions();return true;}
        show(false);
        return true;
    }
    void close(){drag.finish();files.close();if(editing!=null)editing.cancel();if(store!=null)store.close();}
    void show(boolean open){
        if(open){
            try {if(store==null){store=new ChartStore(host);refresh(true,-1);}}
            catch(RuntimeException e){toast("模板库暂时无法读取");return;}
        }
        if(!open){drag.finish();if(editing!=null)editing.cancel();closeActions();}
        expanded=open;content.setVisibility(open?View.VISIBLE:View.GONE);composer.requestLayout();
        indicator.setImageDrawable(ui.icon(open?DeskIcon.Shape.UP:DeskIcon.Shape.DOWN,18,ui.muted));
        head.setContentDescription(open?"收起病历模板":"展开病历模板");
    }
    int indexOf(long id){
        for(int i=0;i<items.size();i++)if(items.get(i).node.id==id)return i;
        return -1;
    }
    void refresh(boolean reload,long showId){
        if(editing!=null)editing.cancel();
        closeActions();
        int first=list.getFirstVisiblePosition();
        View top=list.getChildAt(0);
        int offset=top==null?0:top.getTop();
        long anchor=first>=0 && first<items.size()?items.get(first).node.id:-1;
        if(reload)tree.replace(store.catalog());
        items=tree.visible();
        list.setVisibility(items.isEmpty()?View.GONE:View.VISIBLE);
        empty.setText("暂无模板，点「新建」添加条目");empty.setVisibility(items.isEmpty()?View.VISIBLE:View.GONE);
        adapter.notifyDataSetChanged();
        if(!items.isEmpty()){
            int start=indexOf(anchor);if(start<0)start=Math.max(0,Math.min(first,items.size()-1));
            int target=indexOf(showId);
            int rows=Math.max(1,list.getHeight()/dp(ROW_DP));
            if(target>=0 && (target<start || target>=start+rows)){start=Math.max(0,target-rows+1);offset=0;}
            list.setSelectionFromTop(start,offset);
        }
        list.requestLayout();
    }
    final class ItemRow implements ChartNameField.Actions {
        final ChartTree.Row row;
        final ChartStore.Node node;
        final LinearLayout face,titleLine;
        final ChartNameField name;
        final ImageView arrow,handle;
        final TextView bodyMark,add,save,cancel,delete;
        final ChartSwipeRow swipe;
        ItemRow(ChartTree.Row entry){
            row=entry;node=entry.node;
            face=row();face.setFocusable(true);
            face.setPadding(dp(3+Math.min(5,entry.depth)*12),0,dp(4),0);face.setBackground(ui.touch(ui.paper,0,0));
            arrow=new ImageView(host);arrow.setScaleType(ImageView.ScaleType.CENTER);
            if(tree.hasChildren(node.id))
                arrow.setImageDrawable(ui.icon(tree.isOpen(node.id)?DeskIcon.Shape.DOWN:DeskIcon.Shape.RIGHT,18,ui.accent));
            face.addView(arrow,dp(44),-1);
            arrow.setFocusable(true);arrow.setOnClickListener(new View.OnClickListener(){public void onClick(View v){toggleChildren();}});
            name=new ChartNameField(host,node.title,"条目名称",this,ui);
            if(entry.depth==0)name.setTypeface(ChatAppearance.MEDIUM);
            FrameLayout titleArea=new FrameLayout(host);
            face.addView(titleArea,new LinearLayout.LayoutParams(0,dp(40),1));
            titleLine=row();titleLine.setBaselineAligned(false);
            titleArea.addView(titleLine,new FrameLayout.LayoutParams(-2,-1));
            // Wrap short titles with their mark. On narrow rows only the title shrinks.
            titleLine.addView(name,new LinearLayout.LayoutParams(-2,-1,1));
            bodyMark=text("≡",16,ui.accent);
            bodyMark.setSingleLine();bodyMark.setContentDescription("有正文");
            titleLine.addView(bodyMark,-2,-2);
            handle=new ImageView(host);handle.setScaleType(ImageView.ScaleType.CENTER);
            handle.setImageDrawable(ui.icon(DeskIcon.Shape.GRIP,20,ui.muted));
            handle.setBackground(ui.touch(ui.paper,0,6));handle.setFocusable(true);
            handle.setContentDescription("拖动排序："+node.title);face.addView(handle,dp(48),-1);
            handle.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){
                return drag.start(ItemRow.this);
            }});
            add=button("＋","");add.setTextSize(20);
            add.setOnClickListener(new View.OnClickListener(){public void onClick(View v){addAt(node.id);}});
            save=button("完成","保存名称");cancel=button("取消","取消改名");
            save.setOnClickListener(new View.OnClickListener(){public void onClick(View v){save();}});
            cancel.setOnClickListener(new View.OnClickListener(){public void onClick(View v){cancel();}});
            face.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
                if(editing==ItemRow.this)return;
                if(editing!=null)editing.cancel();
                boolean closing=revealed==node.id;closeActions();if(closing)return;
                if(node.hasBody)insertBody(node);else if(tree.hasChildren(node.id))toggleChildren();else toast("本条目暂无正文，可右滑后点「编辑」，或点＋添加子条目");
            }});
            face.setOnLongClickListener(new View.OnLongClickListener(){public boolean onLongClick(View v){
                begin();return true;
            }});
            delete=text("删除",15,Color.WHITE);delete.setGravity(Gravity.CENTER);
            delete.setBackgroundColor(0xffa92e32);delete.setFocusable(true);
            delete.setOnClickListener(new View.OnClickListener(){public void onClick(View v){closeActions();confirmDelete(node);}});
            TextView edit=text("编辑",15,Color.WHITE);edit.setGravity(Gravity.CENTER);
            edit.setBackgroundColor(0xff235943);edit.setFocusable(true);edit.setContentDescription("编辑："+node.title);
            edit.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
                if(editing!=null)editing.cancel();
                closeActions();form(node.parent,node);
            }});
            swipe=new ChartSwipeRow(host,node.id,face,edit,delete,dp(76),revealed==node.id?revealedSide:ChartSwipeRow.CLOSED,
                new ChartSwipeRow.Listener(){public void reveal(long id,int side){ChartPanel.this.reveal(id,side);}});
            swipe.setLayoutParams(new AbsListView.LayoutParams(-1,dp(ROW_DP)));swipe.setTag(this);display(false);
        }
        void toggleChildren(){
            if(!tree.hasChildren(node.id))return;
            if(editing!=null)editing.cancel();
            tree.toggle(node.id);refresh(false,-1);
        }
        TextView button(String title,String desc){
            TextView b=text(title,14,ui.accent);b.setGravity(Gravity.CENTER);b.setContentDescription(desc);
            b.setFocusable(true);face.addView(b,dp(48),-1);return b;
        }
        void display(boolean active){
            face.setContentDescription(active?null:"条目："+node.title);
            bodyMark.setVisibility(node.hasBody && !active?View.VISIBLE:View.GONE);
            handle.setVisibility(active?View.GONE:View.VISIBLE);
            FrameLayout.LayoutParams titleSize=(FrameLayout.LayoutParams)titleLine.getLayoutParams();
            titleSize.width=active?ViewGroup.LayoutParams.MATCH_PARENT:ViewGroup.LayoutParams.WRAP_CONTENT;
            titleLine.setLayoutParams(titleSize);
            delete.setContentDescription("删除："+node.title);
            boolean branch=tree.hasChildren(node.id);
            arrow.setVisibility(active?View.GONE:branch?View.VISIBLE:View.INVISIBLE);arrow.setClickable(branch);arrow.setFocusable(branch);
            arrow.setImportantForAccessibility(branch?View.IMPORTANT_FOR_ACCESSIBILITY_YES:View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            arrow.setContentDescription(branch?(tree.isOpen(node.id)?"收起子项：":"展开子项：")+node.title:null);
            add.setContentDescription("在"+node.title+"下新建");add.setVisibility(active?View.GONE:View.VISIBLE);
            save.setVisibility(active?View.VISIBLE:View.GONE);cancel.setVisibility(active?View.VISIBLE:View.GONE);
            swipe.editing=active;
        }
        void begin(){
            if(editing==this)return;
            if(editing!=null)editing.cancel();
            closeActions();editing=this;swipe.setHasTransientState(true);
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
                store.rename(node.id,name.getText().toString());finish();refresh(true,-1);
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
    void closeActions(){reveal(-1,ChartSwipeRow.CLOSED);}
    void reveal(long id,int side){
        if(side!=ChartSwipeRow.CLOSED && editing!=null)editing.cancel();
        revealed=side==ChartSwipeRow.CLOSED?-1:id;revealedSide=side;
        for(int i=0;i<list.getChildCount();i++){
            View child=list.getChildAt(i);
            if(child instanceof ChartSwipeRow){
                ChartSwipeRow r=(ChartSwipeRow)child;
                r.settle(r.id==revealed?side:ChartSwipeRow.CLOSED,r.id==id);
            }
        }
    }
    void addAt(final long parent){
        if(editing!=null)editing.cancel();
        closeActions();form(parent,null);
    }
    void confirmDelete(final ChartStore.Node node){
        String details=tree.hasChildren(node.id)?"其中的全部子条目也会删除。":"此条目将从本机删除。";
        new AlertDialog.Builder(host).setTitle("删除“"+node.title+"”？").setMessage(details)
            .setNegativeButton("取消",null).setPositiveButton("删除",new DialogInterface.OnClickListener(){
                public void onClick(DialogInterface dialog,int which){
                    try{store.remove(node.id);refresh(true,-1);}catch(RuntimeException e){toast("未能删除，请重试");}
                }}).show();
    }
    void form(final long parent,final ChartStore.Node original){
        LinearLayout fields=column();fields.setPadding(dp(20),dp(8),dp(20),dp(4));fields.setFocusableInTouchMode(true);
        final EditText name=new EditText(host);name.setSingleLine();name.setHint("名称");
        name.setContentDescription("条目名称");fields.addView(name,-1,-2);
        if(original!=null)name.setText(original.title);
        final EditText body=new EditText(host);
        body.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setMinLines(4);body.setGravity(Gravity.TOP|Gravity.START);body.setHint("正文（可留空）");
        body.setContentDescription("条目正文");fields.addView(body,-1,-2);
        if(original!=null)body.setText(store.body(original.id));
        ScrollView sc=new ScrollView(host);sc.addView(fields);
        final AlertDialog d=new AlertDialog.Builder(host)
            .setTitle(original==null?(parent==ChartStore.HOME?"新建顶层条目":"添加子条目 · "+store.get(parent).title):"编辑正文 · "+original.title).setView(sc)
            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        if(original!=null){
            body.requestFocus();
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        d.show();
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){public void onClick(View v){
            try{
                long id;
                if(original==null)id=store.add(parent,name.getText().toString(),body.getText().toString());
                else {id=original.id;store.update(id,name.getText().toString(),body.getText().toString());}
                d.dismiss();
                if(original==null)tree.open(parent);
                refresh(true,original==null?id:-1);
            }catch(IllegalArgumentException e){EditText field=name;
                field.setError(e.getMessage());field.requestFocus();}
            catch(RuntimeException e){toast("模板未保存，请检查本机存储空间");}
        }});
    }
    void insertBody(ChartStore.Node node){
        String body=store.body(node.id);Editable draft=chat.getText();
        int a=chat.getSelectionStart(),b=chat.getSelectionEnd();
        if(a<0 || b<0)a=b=draft.length();
        int at=Math.min(a,b),end=Math.max(a,b),suffix=draft.length()-end;
        draft.replace(at,end,body);
        chat.requestFocus();
        chat.setSelection(Math.max(0,draft.length()-suffix));
        chat.bringPointIntoView(chat.getSelectionEnd());
        toast("已插入待发送框");
    }
}
