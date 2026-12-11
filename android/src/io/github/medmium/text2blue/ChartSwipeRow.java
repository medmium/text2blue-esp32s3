package io.github.medmium.text2blue;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

/** Horizontal reveal on a single list row. Taps and long presses belong to the foreground. */
final class ChartSwipeRow extends FrameLayout {
    interface Listener { void reveal(long id); }
    private static final int SHOW_DELETE=0x6f110001, HIDE_DELETE=0x6f110002;
    final long id;
    boolean editing;
    private final View face,delete;
    private final Listener listener;
    private final int width,slop;
    private boolean open,drag,ignore;
    private float startX,startY;
    ChartSwipeRow(Context context,long id,View face,View delete,int width,boolean open,Listener listener) {
        super(context);this.id=id;this.face=face;this.delete=delete;this.width=width;this.listener=listener;
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        addView(delete,new LayoutParams(width,-1,Gravity.RIGHT));addView(face,new LayoutParams(-1,-1));
        face.setAccessibilityDelegate(new AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo n){
                super.onInitializeAccessibilityNodeInfo(v,n);
                if(editing)return;
                n.addAction(new AccessibilityNodeInfo.AccessibilityAction(ChartSwipeRow.this.open?HIDE_DELETE:SHOW_DELETE,
                    ChartSwipeRow.this.open?"收起删除按钮":"显示删除按钮"));
            }
            @Override public boolean performAccessibilityAction(View v,int action,Bundle args){
                if(action==SHOW_DELETE || action==HIDE_DELETE){
                    if(editing)return false;
                    ChartSwipeRow.this.listener.reveal(action==SHOW_DELETE?ChartSwipeRow.this.id:-1);return true;
                }
                return super.performAccessibilityAction(v,action,args);
            }
        });
        setOpen(open);
    }
    void setOpen(boolean value){
        open=value;face.setTranslationX(value?-width:0);
        delete.setVisibility(value?VISIBLE:INVISIBLE);delete.setEnabled(value);
        delete.setImportantForAccessibility(value?IMPORTANT_FOR_ACCESSIBILITY_YES:IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private void move(float x){
        float offset=Math.max(-width,Math.min(0,(open?-width:0)+x-startX));
        face.setTranslationX(offset);delete.setVisibility(offset<0?VISIBLE:INVISIBLE);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        if(editing)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                startX=e.getX();startY=e.getY();drag=false;ignore=false;
                getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_MOVE:
                if(ignore)break;
                float dx=e.getX()-startX,dy=e.getY()-startY;
                if(Math.abs(dy)>slop && Math.abs(dy)>=Math.abs(dx)){
                    ignore=true;getParent().requestDisallowInterceptTouchEvent(false);break;
                }
                if(Math.abs(dx)>slop && Math.abs(dx)>1.3f*Math.abs(dy)){
                    drag=true;delete.setEnabled(false);move(e.getX());return true;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                ignore=true;getParent().requestDisallowInterceptTouchEvent(false);break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!drag)return super.onTouchEvent(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE:move(e.getX());break;
            case MotionEvent.ACTION_UP:
                float dx=e.getX()-startX;
                boolean next=Math.abs(dx)>=Math.max(slop*2,width/3)?dx<0:open;
                drag=false;listener.reveal(next?id:-1);getParent().requestDisallowInterceptTouchEvent(false);break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                drag=false;setOpen(open);getParent().requestDisallowInterceptTouchEvent(false);break;
        }
        return true;
    }
}
