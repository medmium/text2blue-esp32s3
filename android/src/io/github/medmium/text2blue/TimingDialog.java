package io.github.medmium.text2blue;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.bluetooth.BluetoothGattCharacteristic;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.*;
import java.util.concurrent.ExecutorService;

final class TimingDialog {
    private final ScreenActivity owner;
    private final ExecutorService worker;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final TypingDelay state=new TypingDelay();
    private final AlertDialog dialog;
    private final TextView label, status;
    private final SeekBar bar;
    private final Button quick, original;
    private BluetoothGattCharacteristic target;
    private boolean active=true, busy, disposed, binding;
    private long nextWrite;
    private final Runnable tick=new Runnable(){ public void run(){pump();} };
    private int dp(int n){return Math.round(owner.getResources().getDisplayMetrics().density*n);}
    TimingDialog(ScreenActivity a,ExecutorService worker){
        this.owner=a;this.worker=worker;
        LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(24),dp(16),dp(24),dp(4));
        label=new TextView(a);col.addView(label);
        bar=new SeekBar(a);bar.setMax(TypingDelay.MAX-TypingDelay.MIN);bar.setMinimumHeight(dp(48));
        bar.setContentDescription("中文按键等待时间");col.addView(bar);
        TextView detail=new TextView(a);
        detail.setText("数值越小，中文输入越快。如果出现漏字或错字，请调大等待时间。Windows 和 Ubuntu 共用此设置。");col.addView(detail);
        LinearLayout buttons=new LinearLayout(a);col.addView(buttons);
        quick=new Button(a);quick.setText("快速 4 毫秒");buttons.addView(quick);
        original=new Button(a);original.setText("原速 20 毫秒");buttons.addView(original);
        status=new TextView(a);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);col.addView(status);
        ScrollView scroll=new ScrollView(a);scroll.addView(col);
        dialog=new AlertDialog.Builder(a).setTitle("中文输入速度").setView(scroll).setNegativeButton("完成",null).create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener(){public void onDismiss(DialogInterface d){schedule(0);}});
        quick.setOnClickListener(new View.OnClickListener(){public void onClick(View v){select(TypingDelay.FAST,true);}});
        original.setOnClickListener(new View.OnClickListener(){public void onClick(View v){select(TypingDelay.LEGACY,true);}});
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user && !binding)select(TypingDelay.MIN+n,false);}
            public void onStopTrackingTouch(SeekBar b){nextWrite=0;schedule(0);}
        });
    }
    void open(){active=true;if(!busy && !state.pending()) state.reset();dialog.show();render();schedule(0);}
    void pause(){active=false;schedule(0);}
    void resume(){active=true;schedule(0);}
    void dispose(){disposed=true;handler.removeCallbacks(tick);}
    private void select(int ms,boolean now){if(state.select(ms)){if(now)nextWrite=0;render();schedule(0);}}
    private boolean viewing(){return active && dialog.isShowing();}
    private void schedule(long ms){
        handler.removeCallbacks(tick);
        if(!disposed && (viewing() || state.pending()))handler.postDelayed(tick,ms);
    }
    private void render(){
        boolean ready=state.actual!=0;
        binding=true;
        try{
            bar.setEnabled(ready);quick.setEnabled(ready);original.setEnabled(ready);
            if(ready)bar.setProgress(state.wanted-TypingDelay.MIN);
            label.setText(ready?"中文按键等待  "+state.wanted+" 毫秒":"中文按键等待");
            status.setText(!ready?"正在读取接收器…":state.pending()?"正在同步…":
                state.saved?"已生效 · 已保存到接收器":"已生效 · 等待接收器保存");
        }finally{binding=false;}
    }
    private void pump(){
        if(disposed || busy || (!viewing() && !state.pending()))return;
        final BluetoothGattCharacteristic found=ScreenLink.find(owner);
        if(found!=target){target=found;state.reset();nextWrite=0;render();}
        if(found==null || owner.B==null || !"0000fff2-0000-1000-8000-00805f9b34fb".equals(owner.B.getUuid().toString())){
            state.reset();render();
            status.setText(!owner.y?"请先连接接收器。":"等待接收器控制服务，请核对固件版本和连接。");schedule(1200);return;
        }
        final boolean write=state.pending();
        if(!write && !viewing())return;
        long now=SystemClock.uptimeMillis();
        if(write && now<nextWrite){schedule(nextWrite-now);return;}
        final int selected=state.wanted;
        busy=true;if(write)nextWrite=now+300;
        worker.execute(new Runnable(){public void run(){
            byte[] report=null;String error=null;
            try {report=write?TypingDelay.apply(found,selected):ScreenLink.report(found);}
            catch(Exception e){error=e.getMessage();}
            final byte[] reply=report;final String failure=error;
            handler.post(new Runnable(){public void run(){
                if(disposed)return;busy=false;
                if(found!=ScreenLink.find(owner)){target=null;state.reset();render();schedule(0);return;}
                if(reply!=null)state.accept(reply,selected);else state.reset();
                render();
                if(reply==null)status.setText(failure==null?"蓝牙通信失败，请重新连接。":failure);
                else if(state.actual==0)status.setText("当前固件不支持调速，请升级接收器。");
                schedule(state.pending()?0:1200);
            }});
        }});
    }
}
