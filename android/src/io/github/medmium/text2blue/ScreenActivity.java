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
    private boolean foreground, disposed;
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
        worker.shutdownNow(); super.onDestroy();
    }
    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }

    private final class Controls {
        static final long POLL_MS = 1200, DRAG_MS = 300;
        final Handler handler = new Handler(Looper.getMainLooper());
        final LiveScreen state = new LiveScreen();
        final Switch power = new Switch(ScreenActivity.this);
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
                try { result = op.write ? ScreenLink.apply(target, op.on, op.percent) : ScreenLink.read(target); }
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
