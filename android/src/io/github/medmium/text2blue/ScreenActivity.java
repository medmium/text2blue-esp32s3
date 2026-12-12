package io.github.medmium.text2blue;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothGattCharacteristic;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.*;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ScreenActivity extends com.lvgg.text2blue.MainActivity {
    private static final int SCREEN_MENU = 0x6f100001, TIMING_MENU = 0x6f100002;
    private static final int CONNECT=0x7f080056, CONNECTED=0x7f080057, DISCONNECT=0x7f080058,
        NAME=0x7f080059, ABOUT=0x7f08000e, SHARE=0x7f08015d;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService messages=Executors.newSingleThreadExecutor();
    private boolean foreground, disposed;
    // Called by the chat send button after the original GBK/newline conversion.
    public static void sendMessage(com.lvgg.text2blue.MainActivity owner,final BluetoothGattCharacteristic text,final byte[] data){
        final ScreenActivity host=(ScreenActivity)owner;
        final BluetoothGattCharacteristic control=ScreenLink.find(host);
        if(control==null || text==null || !"0000fff2-0000-1000-8000-00805f9b34fb".equals(text.getUuid().toString())){
            owner.N(text,data);return;
        }
        host.messages.execute(new Runnable(){public void run(){
            try{
                for(int pos=0;pos<data.length;pos+=100){
                    if(pos>0)Thread.sleep(1500);
                    final int offset=pos;
                    host.worker.submit(new java.util.concurrent.Callable<Void>(){public Void call() throws Exception {
                        if(ScreenLink.find(host)!=control || host.B!=text)throw new IOException();
                        if(offset==0){
                            byte[] begin={0x4d,2,(byte)data.length,(byte)(data.length>>>8),(byte)(data.length>>>16),(byte)(data.length>>>24)};
                            if(b.a.a.a.d().i(control,begin,begin.length)!=begin.length)throw new IOException();
                        }
                        byte[] chunk=java.util.Arrays.copyOfRange(data,offset,Math.min(data.length,offset+100));
                        if(b.a.a.a.d().i(text,chunk,chunk.length)!=chunk.length)throw new IOException();
                        return null;
                    }}).get();
                }
            }catch(InterruptedException e){Thread.currentThread().interrupt();}
            catch(Exception e){host.runOnUiThread(new Runnable(){public void run(){
                if(!host.disposed)Toast.makeText(host,"本次发送中断，请核对电脑上的文字。",Toast.LENGTH_LONG).show();
            }});}
        }});
    }
    private Controls controls;
    private TimingDialog timing;
    private ChartPanel templates;
    private final Handler nameHandler=new Handler(Looper.getMainLooper());
    private BluetoothGattCharacteristic namedControl;
    private String reportedName="";
    private int nameAttempts;
    private boolean nameBusy;
    private final Runnable nameTask=new Runnable(){public void run(){publishPhoneName();}};

    private String phoneName(){
        String name=null;
        try{
            BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
            if(adapter!=null)name=adapter.getName();
        }catch(SecurityException ignored){}
        if(name==null || name.trim().isEmpty())
            name=android.provider.Settings.Global.getString(getContentResolver(),"device_name");
        return name==null || name.trim().isEmpty()?android.os.Build.MODEL:name.trim();
    }
    private void scheduleName(){
        nameHandler.removeCallbacks(nameTask);nameAttempts=0;
        if(y)nameHandler.postDelayed(nameTask,1200);
        else{namedControl=null;reportedName="";}
    }
    private void publishPhoneName(){
        if(disposed || !y || nameBusy)return;
        final BluetoothGattCharacteristic control=ScreenLink.find(this);
        if(control==null)return;
        if(B==null || !"0000fff2-0000-1000-8000-00805f9b34fb".equals(B.getUuid().toString())){
            retryName();return;
        }
        final String name=phoneName();
        if(control==namedControl && name.equals(reportedName))return;
        nameBusy=true;
        worker.execute(new Runnable(){public void run(){
            boolean ok=false;
            try{
                if(ScreenLink.find(ScreenActivity.this)==control){
                    ScreenLink.publishName(control,name);ok=true;
                }
            }catch(Exception ignored){}
            final boolean sent=ok;
            nameHandler.post(new Runnable(){public void run(){
                nameBusy=false;if(disposed)return;
                if(sent && ScreenLink.find(ScreenActivity.this)==control){namedControl=control;reportedName=name;}
                else retryName();
            }});
        }});
    }
    private void retryName(){
        if(y && ++nameAttempts<6)nameHandler.postDelayed(nameTask,900);
    }

    @Override public void onCreate(android.os.Bundle saved) {
        super.onCreate(saved);
        templates = new ChartPanel(this);
        templates.files.restore(saved);
    }
    @Override public void onSaveInstanceState(android.os.Bundle state) {
        super.onSaveInstanceState(state);
        if (templates != null) templates.files.save(state);
    }
    @Override public void onActivityResult(int request, int result, android.content.Intent data) {
        if (templates != null && templates.files.result(request, result, data)) return;
        super.onActivityResult(request, result, data);
    }
    @Override public void onBackPressed() {
        if (templates == null || !templates.back()) super.onBackPressed();
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        menu.removeItem(ABOUT);menu.removeItem(SHARE);
        MenuItem name=menu.findItem(NAME);
        CharSequence deviceName=name.getTitle();
        name.setTitle("重命名接收器").setVisible(y).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.findItem(DISCONNECT).setVisible(y);
        if(templates!=null)templates.ui.connection(menu.findItem(y?CONNECTED:CONNECT),y,deviceName);
        scheduleName();
        if (menu.findItem(SCREEN_MENU) == null)
            menu.add(0, SCREEN_MENU, 60, "接收器屏幕").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        if (menu.findItem(TIMING_MENU) == null)
            menu.add(0, TIMING_MENU, 70, "中文输入速度").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        return true;
    }
    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == TIMING_MENU) {
            if (timing == null) timing = new TimingDialog(this, worker);
            timing.open(); return true;
        }
        if (item.getItemId() != SCREEN_MENU) return super.onOptionsItemSelected(item);
        if (controls == null) controls = new Controls();
        controls.open(); return true;
    }
    @Override public void onResume() {
        super.onResume(); foreground = true;
        scheduleName();
        if (timing != null) timing.resume();
        if (controls != null && controls.dialog.isShowing()) controls.refresh();
    }
    @Override public void onPause() {
        foreground = false;
        if (timing != null) timing.pause();
        if (controls != null) controls.leave();
        super.onPause();
    }
    @Override public void onDestroy() {
        disposed = true;
        nameHandler.removeCallbacks(nameTask);
        if (timing != null) timing.dispose();
        if (templates != null) templates.close();
        if (controls != null) controls.handler.removeCallbacksAndMessages(null);
        messages.shutdownNow(); worker.shutdownNow(); super.onDestroy();
    }
    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }

    private final class Controls {
        static final long POLL_MS = 1200, DRAG_MS = 300;
        final Handler handler = new Handler(Looper.getMainLooper());
        final LiveScreen state = new LiveScreen();
        final Switch power = new Switch(ScreenActivity.this);
        final String[] moduleLabels={"系统模式","手机名称","传输正文","页码","收发日志","收发统计"};
        final Switch[] modules=new Switch[moduleLabels.length];
        final Button bodyOnly=new Button(ScreenActivity.this);
        final TextView moduleHint=new TextView(ScreenActivity.this);
        final SeekBar slider = new SeekBar(ScreenActivity.this);
        final TextView level = new TextView(ScreenActivity.this), status = new TextView(ScreenActivity.this);
        final AlertDialog dialog;
        BluetoothGattCharacteristic device;
        boolean binding, busy;
        long nextWrite;
        final Runnable tick = new Runnable() { public void run() { pump(); } };

        Controls() {
            LinearLayout col = new LinearLayout(ScreenActivity.this);
            col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(24), dp(12), dp(24), dp(4));
            power.setText("显示屏幕"); power.setMinHeight(dp(48)); col.addView(power);
            TextView detail = new TextView(ScreenActivity.this);
            detail.setText("调节后自动生效。关闭屏幕时，电脑仍会收到文字。"); col.addView(detail);
            level.setPadding(0, dp(18), 0, 0); col.addView(level);
            slider.setMax(99); slider.setMinimumHeight(dp(44)); slider.setContentDescription("背光亮度"); col.addView(slider);
            status.setPadding(0, dp(12), 0, 0); status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); col.addView(status);
            bodyOnly.setText("仅显示正文");col.addView(bodyOnly);
            bodyOnly.setOnClickListener(new View.OnClickListener(){public void onClick(View v){chooseModules(4);}});
            moduleHint.setText("选择板上显示的项目");col.addView(moduleHint);
            for(int i=0;i<modules.length;i++){
                final int bit=1<<i;
                Switch field=modules[i]=new Switch(ScreenActivity.this);
                field.setText(moduleLabels[i]);field.setMinHeight(dp(48));col.addView(field);
                field.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){
                    public void onCheckedChanged(CompoundButton button,boolean checked){
                        if(!binding)chooseModules(checked?state.modules|bit:state.modules&~bit);
                    }
                });
            }
            ScrollView scroll = new ScrollView(ScreenActivity.this); scroll.addView(col);
            dialog = new AlertDialog.Builder(ScreenActivity.this).setTitle("接收器屏幕").setView(scroll)
                .setNegativeButton("完成", null).create();
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface ignored) { leave(); }
            });
            power.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton button, boolean on) {
                    if (!binding && state.select(on, slider.getProgress()+1)) {
                        nextWrite = 0; render(); schedule(0);
                    }
                }
            });
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {
                    if (state.pending) { nextWrite = 0; schedule(0); }
                }
                public void onProgressChanged(SeekBar bar, int pos, boolean user) {
                    if (user && !binding && state.select(power.isChecked(), pos+1)) {
                        render(); schedule(0);
                    }
                }
            });
        }
        void chooseModules(int mask){
            if(state.selectModules(mask)){nextWrite=0;render();schedule(0);}
        }
        void open() { dialog.show(); refresh(); }
        void refresh() {
            if (!busy && !state.pending) state.reset();
            if (!state.ready) message("正在读取接收器…");
            render(); schedule(0);
        }
        boolean viewing() { return foreground && dialog.isShowing(); }
        void leave() {
            handler.removeCallbacks(tick);
            // Finish the last edit even if the user closes the panel immediately.
            if (state.pending && !disposed) { nextWrite = 0; schedule(0); }
        }
        void schedule(long delay) {
            handler.removeCallbacks(tick);
            if (!disposed && (viewing() || state.pending)) handler.postDelayed(tick, Math.max(0L, delay));
        }
        void message(String text) {
            if (!text.contentEquals(status.getText())) status.setText(text);
        }
        void render() {
            binding = true;
            try {
                boolean supported=state.ready && state.modules>=0;
                for(int i=0;i<modules.length;i++){
                    modules[i].setEnabled(supported);
                    modules[i].setChecked(supported && (state.modules&(1<<i))!=0);
                }
                bodyOnly.setEnabled(supported && state.modules!=4);
                moduleHint.setText(state.ready && !supported?"升级接收器固件后可选择显示项目":"选择板上显示的项目");
                power.setEnabled(state.ready); slider.setEnabled(state.ready && state.on);
                if (state.ready) {
                    power.setChecked(state.on); slider.setProgress(state.percent-1);
                    String label = "背光亮度  "+state.percent+"%";
                    if (!label.contentEquals(level.getText())) level.setText(label);
                    message(state.pending ? "正在同步…" :
                        (state.on ? "已亮屏" : "已关屏") + (state.saved ? " · 已同步" : " · 尚未保存"));
                } else { level.setText("背光亮度"); }
            } finally { binding = false; }
        }
        void pump() {
            if (disposed || (!viewing() && !state.pending)) return;
            BluetoothGattCharacteristic found = ScreenLink.find(ScreenActivity.this);
            if (found != device) { state.reset(); device = found; nextWrite = 0; render(); }
            if (found == null || B == null || !"0000fff2-0000-1000-8000-00805f9b34fb".equals(B.getUuid().toString())) {
                if (state.ready) { state.reset(); render(); }
                message(!y ? "尚未连接，请先在主页连接接收器。" : found == null ?
                    "未发现屏控服务。升级过固件时，请仅重新配对这块接收器。" : "等待跨屏通完成连接…");
                schedule(POLL_MS); return;
            }
            if (busy) return;
            long now = SystemClock.uptimeMillis();
            if (state.pending && now < nextWrite) { schedule(nextWrite-now); return; }
            final LiveScreen.Request op = state.start(viewing());
            if (op == null) return;
            final BluetoothGattCharacteristic target = found;
            busy = true;
            if (op.write) nextWrite = now + DRAG_MS;
            worker.execute(new Runnable() { public void run() {
                byte[] result = null; String error = null;
                try { result = op.write ? ScreenLink.apply(target, op.on, op.percent,op.modules) : ScreenLink.readControls(target); }
                catch (Exception e) { error = e instanceof IOException ? e.getMessage() : "蓝牙通信失败，正在重新读取。"; }
                final byte[] reply = result; final String failure = error;
                handler.post(new Runnable() { public void run() {
                    if (disposed) return;
                    busy = false;
                    if (ScreenLink.find(ScreenActivity.this) != target) {
                        state.reset(); device = null; render(); schedule(0); return;
                    }
                    if (state.complete(op, reply)) {
                        render(); if (failure != null) message(failure);
                    }
                    schedule(state.pending ? 0 : POLL_MS);
                }});
            }});
        }
    }
}
