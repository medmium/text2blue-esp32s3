package io.github.medmium.text2blue;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.KeyListener;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

/** A row label until its parent receives a long press. */
final class ChartNameField extends EditText {
    interface Actions { void save(); void cancel(); }
    private final KeyListener keys;
    private final GradientDrawable outline=new GradientDrawable();
    private final Actions actions;
    private final String label;
    private boolean editing,backDown;

    ChartNameField(Context ctx,String title,String label,Actions actions) {
        super(ctx);this.actions=actions;this.label=label;
        setSingleLine(true);setInputType(InputType.TYPE_CLASS_TEXT);keys=getKeyListener();
        setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        setTextSize(15);setTextColor(0xff172d35);setText(title);setMinWidth(0);
        float density=getResources().getDisplayMetrics().density;
        outline.setCornerRadius(4*density);outline.setColor(Color.WHITE);
        outline.setStroke(Math.max(1,Math.round(density)),0xff11635f);
        setMode(false);
        setOnEditorActionListener(new TextView.OnEditorActionListener(){
            public boolean onEditorAction(TextView v,int action,KeyEvent e){
                if(!editing)return false;
                if(action==EditorInfo.IME_ACTION_DONE || (e!=null && (e.getKeyCode()==KeyEvent.KEYCODE_ENTER || e.getKeyCode()==KeyEvent.KEYCODE_NUMPAD_ENTER))){
                    if(e==null || (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0))actions.save();
                    return true;
                }
                return false;
            }
        });
    }
    void setMode(boolean on){
        editing=on;backDown=false;setError(null);setKeyListener(on?keys:null);
        setFocusableInTouchMode(on);setFocusable(on);setClickable(on);setLongClickable(on);
        setCursorVisible(on);setBackground(on?outline:null);
        float d=getResources().getDisplayMetrics().density;setPadding(Math.round(10*d),0,Math.round(6*d),0);
        setEllipsize(on?null:TextUtils.TruncateAt.END);
        setImportantForAccessibility(on?IMPORTANT_FOR_ACCESSIBILITY_YES:IMPORTANT_FOR_ACCESSIBILITY_NO);
        setContentDescription(on?label:null);
    }
    @Override public boolean onTouchEvent(MotionEvent e){return editing && super.onTouchEvent(e);}
    @Override public boolean onKeyPreIme(int key,KeyEvent e){
        if(editing && key==KeyEvent.KEYCODE_BACK){
            if(e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0){backDown=true;return true;}
            if(e.getAction()==KeyEvent.ACTION_UP && backDown){backDown=false;if(!e.isCanceled())actions.cancel();return true;}
        }
        return super.onKeyPreIme(key,e);
    }
}
