package io.github.medmium.text2blue;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.widget.Toolbar;
import androidx.cardview.widget.CardView;
import com.google.android.material.button.MaterialButton;

final class ChatAppearance {
    static final int HEADER = 0xff183f38, ON_HEADER = 0xfff5faf5, GOLD = 0xffdbbd77;
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    final Activity host;
    final int canvas, paper, ink, muted, accent, tint, line, entry, button, onButton;
    ChatAppearance(Activity host) {
        this.host=host;
        boolean dark=(host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            ==Configuration.UI_MODE_NIGHT_YES;
        canvas=dark?0xff17201e:0xfff4f5f0;
        paper=dark?0xff22302c:Color.WHITE;
        ink=dark?0xffedf4ef:0xff172d27;
        muted=dark?0xffa7b8af:0xff596d63;
        accent=dark?0xff9dd9bc:0xff23604c;
        tint=dark?0xff304a3e:0xffe3eee4;
        line=dark?0xff3b4c43:0xffd9e1d7;
        entry=dark?0xff2b3933:0xfff2f5ef;
        button=dark?0xffacd7b9:0xff235943;
        onButton=dark?0xff142c1f:Color.WHITE;
    }
    int dp(int value){return Math.round(host.getResources().getDisplayMetrics().density*value);}
    GradientDrawable surface(int fill,int border,int radius) {
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));
        if(border!=0)d.setStroke(dp(1),border);
        return d;
    }
    Drawable touch(int fill,int border,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x2988b29b),surface(fill,border,radius),null);
    }
    DeskIcon icon(DeskIcon.Shape shape,int size,int color){
        return new DeskIcon(shape,dp(size),color,tint);
    }
    void toolbar() {
        host.getWindow().setStatusBarColor(HEADER);
        Toolbar bar=(Toolbar)host.findViewById(0x7f0801a9);
        bar.setElevation(0);bar.setBackgroundColor(HEADER);
        View appBar=(View)bar.getParent();appBar.setStateListAnimator(null);appBar.setElevation(0);
        bar.setLogo(new InsetDrawable(new DeskIcon(DeskIcon.Shape.SCREENS,dp(28),ON_HEADER,GOLD),0,0,dp(6),0));
        bar.setTitleMarginStart(dp(10));host.setTitle("跨屏通");bar.setTitle("跨屏通");bar.setTitleTextColor(ON_HEADER);
        bar.setOverflowIcon(icon(DeskIcon.Shape.MORE,21,ON_HEADER));
        for(int i=0;i<bar.getChildCount();i++){
            View child=bar.getChildAt(i);
            if(child instanceof TextView && "跨屏通".contentEquals(((TextView)child).getText())){
                TextView title=(TextView)child;title.setTextSize(19);title.setTypeface(MEDIUM);
            }
        }
    }
    void connection(final MenuItem item, boolean linked, CharSequence name) {
        String label=linked && !TextUtils.isEmpty(name)?name.toString():linked?"已连接":"连接蓝牙";
        FrameLayout hit=new FrameLayout(host);hit.setId(item.getItemId());
        hit.setFocusable(true);hit.setContentDescription(linked?(TextUtils.isEmpty(name)?"已连接":"已连接 "+name)+"，选择接收器":"连接蓝牙");
        TextView chip=new TextView(host);chip.setSingleLine();chip.setMaxWidth(dp(128));chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chip.setText(label);chip.setTextSize(13);chip.setTypeface(MEDIUM);chip.setTextColor(ON_HEADER);
        chip.setCompoundDrawablesWithIntrinsicBounds(icon(DeskIcon.Shape.BLUETOOTH,15,linked?0xffacd9ad:ON_HEADER),null,null,null);
        chip.setCompoundDrawablePadding(dp(4));chip.setGravity(Gravity.CENTER);
        chip.setBackground(surface(linked?0xff315d49:0xff2c5148,0xff497065,18));chip.setPadding(dp(10),0,dp(12),0);
        hit.setMinimumHeight(dp(48));hit.setForeground(touch(Color.TRANSPARENT,0,18));
        hit.addView(chip,new FrameLayout.LayoutParams(-2,dp(34),Gravity.CENTER));
        hit.setOnClickListener(new View.OnClickListener(){public void onClick(View v){host.onOptionsItemSelected(item);}});
        item.setActionView(hit);item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
    }

    void composer(EditText chat, View editor) {
        editor.setBackgroundColor(paper);editor.setPadding(dp(8),dp(6),dp(8),dp(6));
        ScrollView outer=(ScrollView)chat.getParent();
        CardView card=(CardView)outer.getParent();
        // Let the editor own the viewport so it can scroll the caret into view.
        outer.removeView(chat);card.removeView(outer);
        card.addView(chat,new FrameLayout.LayoutParams(-1,-2));
        chat.setVerticalScrollBarEnabled(true);
        card.setCardElevation(0);card.setCardBackgroundColor(entry);card.setRadius(dp(16));
        chat.setBackgroundTintList(null);chat.setBackgroundColor(Color.TRANSPARENT);
        chat.setTextSize(16);chat.setTextColor(ink);chat.setHintTextColor(muted);
        chat.setOnFocusChangeListener(null);chat.setHint("输入待发送文字");
        chat.setPadding(dp(14),dp(11),dp(14),dp(11));
        MaterialButton send=(MaterialButton)host.findViewById(0x7f080063);
        send.setStateListAnimator(null);send.setElevation(0);send.setMinWidth(dp(64));send.setMinimumWidth(dp(64));
        send.setPadding(dp(14),0,dp(14),0);send.setTextSize(15);send.setTypeface(MEDIUM);
        send.setCornerRadius(dp(16));send.setBackgroundTintList(ColorStateList.valueOf(button));send.setTextColor(onButton);
    }

    void history(FrameLayout area, CardView history) {
        history.setBackgroundTintList(null);history.setCardBackgroundColor(canvas);history.setCardElevation(0);
        area.setBackgroundColor(canvas);
        final ViewGroup list=(ViewGroup)host.findViewById(0x7f08013f);
        final LinearLayout empty=new LinearLayout(host);empty.setOrientation(LinearLayout.VERTICAL);empty.setGravity(Gravity.CENTER);
        ImageView drawing=new ImageView(host);
        drawing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        drawing.setImageDrawable(icon(DeskIcon.Shape.HISTORY,74,muted));empty.addView(drawing,dp(74),dp(74));
        TextView label=new TextView(host);label.setText("暂无发送记录");label.setTextColor(muted);label.setTextSize(14);
        label.setGravity(Gravity.CENTER);label.setPadding(0,dp(3),0,0);
        empty.addView(label);area.addView(empty,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        // The base adapter owns the message data and row click handlers.
        list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener(){
            public void onChildViewAdded(View parent,View row){styleMessage(row);empty.setVisibility(View.GONE);}
            public void onChildViewRemoved(View parent,View row){if(list.getChildCount()==0)empty.setVisibility(View.VISIBLE);}
        });
        for(int i=0;i<list.getChildCount();i++)styleMessage(list.getChildAt(i));
        empty.setVisibility(list.getChildCount()==0?View.VISIBLE:View.GONE);
    }
    private void styleMessage(View row) {
        CardView card=(CardView)row.findViewById(0x7f08006a);TextView text=(TextView)row.findViewById(0x7f0801be);
        if(card==null || text==null)return;
        card.setCardBackgroundColor(tint);card.setCardElevation(0);card.setRadius(dp(14));
        text.setTextColor(ink);text.setTextSize(16);text.setPadding(dp(4),dp(3),dp(4),dp(3));
        text.setLineSpacing(dp(2),1);
    }
}
