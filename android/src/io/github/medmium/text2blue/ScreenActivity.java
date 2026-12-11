package io.github.medmium.text2blue;

import android.app.AlertDialog;
import android.bluetooth.BluetoothGattCharacteristic;
import android.content.DialogInterface;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.*;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ScreenActivity extends com.lvgg.text2blue.MainActivity {
    private static final int SCREEN_MENU=0x6f100001;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public boolean onCreateOptionsMenu(Menu menu) {
        super.onCreateOptionsMenu(menu);
        if(menu.findItem(SCREEN_MENU)==null)
            menu.add(0,SCREEN_MENU,104,"接收器屏幕").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        return true;
    }
    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if(item.getItemId()!=SCREEN_MENU)return super.onOptionsItemSelected(item);
        new Controls().open();return true;
    }
    @Override public void onDestroy(){worker.shutdownNow();super.onDestroy();}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private final class Controls {
        final Switch power=new Switch(ScreenActivity.this);
        final SeekBar slider=new SeekBar(ScreenActivity.this);
        final TextView level=new TextView(ScreenActivity.this),status=new TextView(ScreenActivity.this);
        final BluetoothGattCharacteristic device=ScreenLink.find(ScreenActivity.this);
        AlertDialog dialog; boolean ready=false;
        void enabled(boolean canEdit){
            ready=canEdit;power.setEnabled(canEdit);slider.setEnabled(canEdit && power.isChecked());
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(canEdit);
        }
        void open(){
            LinearLayout col=new LinearLayout(ScreenActivity.this);col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(24),dp(12),dp(24),dp(4));
            power.setText("显示屏幕");power.setMinHeight(dp(48));col.addView(power);
            TextView detail=new TextView(ScreenActivity.this);detail.setText("关屏会熄灭背光，隐藏正文和日志。电脑仍会收到文字。");
            col.addView(detail);level.setPadding(0,dp(18),0,0);level.setText("背光亮度");col.addView(level);
            slider.setMax(99);slider.setMinimumHeight(dp(44));slider.setContentDescription("背光亮度");col.addView(slider);
            status.setPadding(0,dp(12),0,0);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);col.addView(status);
            ScrollView scroll=new ScrollView(ScreenActivity.this);scroll.addView(col);
            dialog=new AlertDialog.Builder(ScreenActivity.this).setTitle("接收器屏幕").setView(scroll)
                .setNegativeButton("关闭",null).setPositiveButton("应用",null).create();
            dialog.show();
            power.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){
                public void onCheckedChanged(CompoundButton button,boolean on){slider.setEnabled(ready && on);}
            });
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar bar){} public void onStopTrackingTouch(SeekBar bar){}
                public void onProgressChanged(SeekBar bar,int pos,boolean user){level.setText("背光亮度  "+(pos+1)+"%");}
            });
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){
                public void onClick(View v){if(ready)transfer(true);}
            });
            enabled(false);
            if(device==null){status.setText(y?"未发现屏控服务。请确认已升级配套固件，再关闭手机蓝牙、重新开启并连接。若仍未发现，可在系统蓝牙中取消本板配对后重新配对。":"尚未连接。请先在跨屏通主页连接接收器。");return;}
            waitForTextChannel(0);
        }
        void waitForTextChannel(final int attempt){
            if(!dialog.isShowing() || isDestroyed())return;
            if(ScreenLink.find(ScreenActivity.this)!=device){status.setText("连接已变更，请重新打开。");return;}
            if(B!=null && B.getUuid().toString().equals("0000fff2-0000-1000-8000-00805f9b34fb")){transfer(false);return;}
            if(attempt>=30){status.setText("接收器尚未准备好，请重连后再试。");return;}
            status.setText("等待跨屏通完成连接…");
            status.postDelayed(new Runnable(){public void run(){waitForTextChannel(attempt+1);}},150);
        }
        void transfer(final boolean write){
            if(ScreenLink.find(ScreenActivity.this)!=device){enabled(false);status.setText("连接已变更，请重新打开。");return;}
            final boolean on=power.isChecked();final int pct=slider.getProgress()+1;
            enabled(false);status.setText(write?"正在等待接收器确认…":"正在读取接收器…");
            worker.execute(new Runnable(){public void run(){
                byte[] result=null;String error=null;
                try {result=write?ScreenLink.apply(device,on,pct):ScreenLink.read(device);}
                catch(Exception e){error=e instanceof IOException?e.getMessage():"蓝牙操作未完成，请重连后再试。";}
                final byte[] state=result;final String failure=error;
                runOnUiThread(new Runnable(){public void run(){
                    if(isFinishing() || isDestroyed() || !dialog.isShowing())return;
                    if(ScreenLink.find(ScreenActivity.this)!=device){status.setText("连接已变更，请重新打开。");return;}
                    if(failure!=null){status.setText(failure);return;}
                    power.setChecked(state[2]!=0);slider.setProgress(state[3]-1);level.setText("背光亮度  "+state[3]+"%");
                    enabled(true);
                    status.setText((state[4]&1)==0?"设置已生效，接收器尚未确认保存。":write?"接收器已应用并保存。":"已读取接收器保存的设置。");
                }});
            }});
        }
    }
}
