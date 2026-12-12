package io.github.medmium.text2blue;

import android.content.ClipData;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.TextView;
import java.util.HashMap;

import static io.github.medmium.text2blue.ChartStore.Placement.*;

/** A local Android drag session. The database changes only on a valid drop. */
final class ChartDrag implements Runnable {
    private final ChartPanel panel;
    final TextView hint;
    private final GradientDrawable marker=new GradientDrawable();
    private final HashMap<Long,Integer> indices=new HashMap<>();
    private ChartPanel.ItemRow source;
    private int first,end,anchor,scroll;
    private ChartStore.Placement placement;
    private float startX,startY,x,y;
    private boolean moved;

    ChartDrag(ChartPanel p){
        panel=p;
        hint=p.text("",14,p.ui.accent);hint.setGravity(Gravity.CENTER_VERTICAL);
        hint.setPadding(p.dp(16),0,p.dp(12),0);hint.setSingleLine();hint.setEllipsize(TextUtils.TruncateAt.END);
        hint.setBackgroundColor(p.ui.tint);hint.setVisibility(View.GONE);
        hint.setOnDragListener(new View.OnDragListener(){public boolean onDrag(View v,DragEvent e){
            if(e.getLocalState()!=ChartDrag.this || source==null)return false;
            switch(e.getAction()){
                case DragEvent.ACTION_DRAG_ENTERED:
                case DragEvent.ACTION_DRAG_LOCATION:
                    clearTarget();label("松开移到顶层末尾");break;
                case DragEvent.ACTION_DROP:return drop(ChartStore.HOME,CHILD);
            }
            return true;
        }});
    }

    boolean start(ChartPanel.ItemRow item){
        if(source!=null)return false;
        if(panel.editing!=null)panel.editing.cancel();
        panel.closeActions();
        source=item;first=panel.indexOf(item.node.id);end=first+1;
        if(first<0){source=null;return false;}
        while(end<panel.items.size() && row(end).depth>item.row.depth)end++;
        for(int i=0;i<panel.items.size();i++)indices.put(row(i).node.id,i);
        startX=item.swipe.downX()+item.swipe.getLeft();startY=item.swipe.downY()+item.swipe.getTop();
        moved=false;anchor=-1;
        panel.nav.setVisibility(View.GONE);hint.setVisibility(View.VISIBLE);
        label("上下拖动排序，拖到这里移至顶层");
        panel.list.getOverlay().add(marker);marker.setVisible(false,false);

        final TextView chip=panel.text(item.node.title,15,panel.ui.ink);
        chip.setSingleLine();chip.setEllipsize(TextUtils.TruncateAt.END);chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(panel.dp(12),0,panel.dp(12),0);
        chip.setBackground(panel.ui.surface(panel.ui.paper,panel.ui.accent,8));
        chip.measure(View.MeasureSpec.makeMeasureSpec(panel.list.getWidth()*2/3,View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(panel.dp(38),View.MeasureSpec.EXACTLY));
        chip.layout(0,0,chip.getMeasuredWidth(),chip.getMeasuredHeight());
        View.DragShadowBuilder shadow=new View.DragShadowBuilder(chip){
            @Override public void onProvideShadowMetrics(Point size,Point touch){
                size.set(chip.getWidth(),chip.getHeight()+panel.dp(8));touch.set(size.x/2,size.y-1);
            }
        };
        ClipData data=new ClipData("模板条目",new String[]{"application/vnd.text2blue.template"},new ClipData.Item(""));
        if(item.face.startDrag(data,shadow,this,0))return true;
        finish();return false;
    }
    private ChartTree.Row row(int index){return panel.items.get(index);}
    private void label(String s){if(!s.contentEquals(hint.getText()))hint.setText(s);}
    private void clearTarget(){
        anchor=-1;marker.setVisible(false,false);setScroll(0);
    }
    boolean listEvent(DragEvent e){
        if(source==null)return false;
        switch(e.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:return true;
            case DragEvent.ACTION_DRAG_LOCATION:
                update(e.getX(),e.getY());break;
            case DragEvent.ACTION_DRAG_EXITED:
                clearTarget();break;
            case DragEvent.ACTION_DROP:
                update(e.getX(),e.getY());
                if(!moved){
                    final ChartPanel.ItemRow item=source;
                    panel.list.post(new Runnable(){public void run(){if(item.swipe.isShown())item.begin();}});
                    return true;
                }
                return anchor>=0 && drop(row(anchor).node.id,placement);
            case DragEvent.ACTION_DRAG_ENDED:finish();break;
        }
        return true;
    }
    private boolean drop(long target,ChartStore.Placement where){
        try{
            long id=source.node.id;
            long parent=panel.store.move(id,target,where);
            panel.tree.open(parent);panel.refresh(true,id);return true;
        }catch(IllegalArgumentException e){panel.toast(e.getMessage());}
        catch(RuntimeException e){panel.toast("移动失败，请重试");}
        return false;
    }
    private void update(float touchX,float touchY){
        x=touchX;y=touchY;
        float dx=x-startX;
        if(!moved && Math.hypot(dx,y-startY)<=ViewConfiguration.get(panel.host).getScaledTouchSlop())return;
        moved=true;
        int index=panel.list.pointToPosition((int)x,(int)y);
        if(index<0){clearTarget();return;}
        int firstVisible=panel.list.getFirstVisiblePosition();
        View hit=panel.list.getChildAt(index-firstVisible);
        float fraction=(y-hit.getTop())/hit.getHeight();
        float edge=Math.min(panel.dp(32),panel.list.getHeight()/4f);
        int step=0;
        if(edge>0 && y<edge)step=-Math.round(panel.dp(8)*(edge-y)/edge);
        if(edge>0 && y>panel.list.getHeight()-edge)step=Math.round(panel.dp(8)*(y-panel.list.getHeight()+edge)/edge);
        setScroll(step);
        anchor=index;
        if(index>first && index<end){unavailable("不能移入自己的子项");return;}
        int indent=panel.dp(32);
        if(dx<=-indent && row(index).depth>0){
            int levels=(int)(-dx/indent);
            while(levels-->0 && row(anchor).depth>0)anchor=indices.get(row(anchor).node.parent);
            placement=AFTER;
        }else if(index==first){
            if(dx<indent || first==0){unavailable("拖到目标位置");return;}
            anchor=first-1;
            while(row(anchor).depth>row(first).depth)anchor=indices.get(row(anchor).node.parent);
            if(row(anchor).node.parent!=source.node.parent){unavailable("拖到目标位置");return;}
            placement=CHILD;
        }else if(dx>=indent){placement=CHILD;}
        else if(fraction<0.30f){placement=BEFORE;}
        else if(fraction>0.70f || dx<=-indent){placement=AFTER;}
        else{placement=CHILD;}
        showTarget();
    }
    private void unavailable(String reason){anchor=-1;marker.setVisible(false,false);label(reason);}
    private void showTarget(){
        ChartTree.Row target=row(anchor);String title="「"+target.node.title+"」";
        label(placement==CHILD?"松开移入"+title:"松开放在"+title+(placement==BEFORE?"之前":"之后"));
        int markRow=anchor;
        if(placement==AFTER){
            while(markRow+1<panel.items.size() && row(markRow+1).depth>target.depth)markRow++;
        }
        int screenRow=markRow-panel.list.getFirstVisiblePosition();
        int h=panel.list.getHeight(),w=panel.list.getWidth(),unit=panel.dp(2);
        View v=screenRow>=0 && screenRow<panel.list.getChildCount()?panel.list.getChildAt(screenRow):null;
        int top=v!=null?v.getTop():(screenRow<0?0:h),bottom=v!=null?v.getBottom():top;
        int left=panel.dp(5+12*Math.min(5,target.depth));
        if(placement==CHILD){
            marker.setColor((panel.ui.accent&0xffffff)|0x18000000);marker.setStroke(unit,panel.ui.accent);
            marker.setCornerRadius(panel.dp(6));marker.setBounds(left,top,w-panel.dp(4),bottom);
        }else{
            int line=Math.max(0,Math.min(h-unit,placement==BEFORE?top:bottom-unit));
            marker.setColor(panel.ui.accent);marker.setStroke(0,0);marker.setCornerRadius(0);
            marker.setBounds(left,line,w-panel.dp(4),line+unit);
        }
        marker.setVisible(true,false);
    }
    private void setScroll(int step){
        if(step!=0 && !panel.list.canScrollVertically(Integer.signum(step)))step=0;
        if(scroll==step)return;
        scroll=step;panel.list.removeCallbacks(this);
        if(scroll!=0)panel.list.postOnAnimation(this);
    }
    @Override public void run(){
        if(source==null || scroll==0)return;
        int step=scroll;scroll=0;panel.list.scrollListBy(step);update(x,y);
    }
    void finish(){
        clearTarget();panel.list.getOverlay().remove(marker);indices.clear();source=null;
        hint.setVisibility(View.GONE);panel.nav.setVisibility(View.VISIBLE);
    }
}
