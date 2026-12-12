package io.github.medmium.text2blue;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/** Swiping only exposes a button. Both directions share the same distance and threshold. */
final class ChartSwipeRow extends FrameLayout {
    static final int CLOSED=0, EDIT=1, DELETE=-1;
    interface Listener { void reveal(long id,int side); }
    private static final int SHOW_EDIT=0x6f110003,SHOW_DELETE=0x6f110001,HIDE=0x6f110002;
    final long id;
    boolean editing;
    private final View face,edit,delete;
    private final Listener listener;
    private final int width,slop,threshold;
    private int side;
    private boolean dragging,vertical;
    private float startX,startY;
    private ValueAnimator animation;

    ChartSwipeRow(Context ctx,long id,View face,View edit,View delete,int width,int side,Listener listener){
        super(ctx);this.id=id;this.face=face;this.edit=edit;this.delete=delete;this.width=width;this.listener=listener;
        slop=ViewConfiguration.get(ctx).getScaledTouchSlop();threshold=Math.max(slop*2,width/3);
        addView(edit,new LayoutParams(width,-1,Gravity.LEFT));
        addView(delete,new LayoutParams(width,-1,Gravity.RIGHT));addView(face,new LayoutParams(-1,-1));
        face.setAccessibilityDelegate(new AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo n){
                super.onInitializeAccessibilityNodeInfo(v,n);if(editing)return;
                if(ChartSwipeRow.this.side==CLOSED){
                    n.addAction(new AccessibilityNodeInfo.AccessibilityAction(SHOW_EDIT,"显示编辑按钮"));
                    n.addAction(new AccessibilityNodeInfo.AccessibilityAction(SHOW_DELETE,"显示删除按钮"));
                }else n.addAction(new AccessibilityNodeInfo.AccessibilityAction(HIDE,"收起操作按钮"));
            }
            @Override public boolean performAccessibilityAction(View v,int action,Bundle args){
                if(!editing && (action==SHOW_EDIT || action==SHOW_DELETE || action==HIDE)){
                    ChartSwipeRow.this.listener.reveal(ChartSwipeRow.this.id,action==SHOW_EDIT?EDIT:action==SHOW_DELETE?DELETE:CLOSED);return true;
                }
                return super.performAccessibilityAction(v,action,args);
            }
        });
        settle(side,false);
    }
    float downX(){return startX;}
    float downY(){return startY;}
    private void button(View b,boolean visible,boolean usable){
        b.setVisibility(visible?VISIBLE:INVISIBLE);b.setEnabled(usable);
        b.setImportantForAccessibility(usable?IMPORTANT_FOR_ACCESSIBILITY_YES:IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private void position(float x){
        face.setTranslationX(x);
        button(edit,x>0, !dragging && side==EDIT && x==width);
        button(delete,x<0,!dragging && side==DELETE && x==-width);
    }
    void settle(int next,boolean animate){
        if(animation!=null){animation.cancel();animation=null;}
        side=next;float target=side*width,from=face.getTranslationX();
        if(!animate || from==target){position(target);return;}
        animation=ValueAnimator.ofFloat(from,target);animation.setDuration(160);
        animation.setInterpolator(new DecelerateInterpolator());
        animation.addUpdateListener(new ValueAnimator.AnimatorUpdateListener(){public void onAnimationUpdate(ValueAnimator a){
            position((Float)a.getAnimatedValue());
        }});animation.start();
    }
    private void move(float dx){
        // An open button can be closed without crossing into the opposite action.
        float lo=side==EDIT?0:-width,hi=side==DELETE?0:width;
        position(Math.max(lo,Math.min(hi,side*width+dx)));
    }
    @Override protected void onDetachedFromWindow(){dragging=false;settle(side,false);super.onDetachedFromWindow();}
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        if(editing)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                dragging=false;vertical=false;settle(side,false);startX=e.getX();startY=e.getY();
                getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_MOVE:
                if(vertical)break;
                float dx=e.getX()-startX,dy=e.getY()-startY;
                if(Math.abs(dy)>slop && Math.abs(dy)>=Math.abs(dx)){
                    vertical=true;getParent().requestDisallowInterceptTouchEvent(false);break;
                }
                if(Math.abs(dx)>slop && Math.abs(dx)>1.3f*Math.abs(dy)){
                    if(side==CLOSED)listener.reveal(id,CLOSED);
                    dragging=true;move(dx);return true;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                vertical=true;getParent().requestDisallowInterceptTouchEvent(false);break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!dragging)return super.onTouchEvent(e);
        float dx=e.getX()-startX;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:move(dx);break;
            case MotionEvent.ACTION_UP:
                move(dx);int next=side;
                if(Math.abs(dx)>=threshold){
                    int direction=dx>0?EDIT:DELETE;next=(side==CLOSED || side==direction)?direction:CLOSED;
                }
                dragging=false;getParent().requestDisallowInterceptTouchEvent(false);listener.reveal(id,next);break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                dragging=false;getParent().requestDisallowInterceptTouchEvent(false);settle(side,true);break;
        }
        return true;
    }
}
