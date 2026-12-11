package io.github.medmium.text2blue;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;

/** Document picker and subtree selection for the template panel. */
final class ChartFiles {
    private static final int OPEN = 0x4c01, CREATE = 0x4c02;
    private static final String PENDING = "chart.export.ids";
    final ChartPanel panel;
    final Activity host;
    private long[] pendingExport;
    private ProgressDialog progress;

    ChartFiles(ChartPanel panel) { this.panel = panel; host = panel.host; }

    void save(Bundle state) { if (pendingExport != null) state.putLongArray(PENDING, pendingExport); }
    void restore(Bundle state) { if (state != null) pendingExport = state.getLongArray(PENDING); }
    void close() { if (progress != null) progress.dismiss(); }

    void exportFile() {
        final List<ChartTree.Row> rows = panel.tree.ordered(true);
        if (rows.isEmpty()) { panel.toast("还没有可以导出的条目"); return; }
        choose("选择导出条目", "保存到文件", new Choices(rows), new Selection() {
            public void accept(boolean[] checked, int count) {
                if (count > ChartArchive.MAX_ITEMS) { panel.toast("每次最多导出 20000 个条目"); return; }
                pendingExport = new long[count];
                int next = 0;
                for (int i = 0; i < rows.size(); i++) if (checked[i]) pendingExport[next++] = rows.get(i).node.id;
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json");
                intent.putExtra(Intent.EXTRA_TITLE, "病历模板.json");
                launch(intent, CREATE);
            }
        });
    }

    void importFile() {
        // File managers may report JSON from a messaging app as text or a binary file.
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), OPEN);
    }

    private void launch(Intent intent, int request) {
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try { host.startActivityForResult(intent, request); }
        catch (ActivityNotFoundException e) { pendingExport = null; panel.toast("系统文件选择器不可用"); }
    }

    boolean result(int request, int code, Intent data) {
        if (request != OPEN && request != CREATE) return false;
        final long[] ids = pendingExport;
        pendingExport = null;
        if (code != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        final Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) { panel.toast("请选择系统文件选择器中的文档"); return true; }
        panel.show(true);
        if (panel.store == null) return true;
        if (request == CREATE) {
            if (ids == null) { panel.toast("请重新选择要导出的条目"); return true; }
            new Job<Integer>("正在导出模板") {
                Integer work() throws Exception {
                    byte[] bytes;
                    ChartStore db = new ChartStore(host.getApplicationContext());
                    try { bytes = ChartArchive.encode(db.exportItems(ids)); }
                    finally { db.close(); }
                    try (OutputStream out = host.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new IOException("无法打开目标文件");
                        out.write(bytes);
                    }
                    return ids.length;
                }
                void done(Integer count) { panel.toast("已导出 " + count + " 个条目"); }
            }.start();
        } else {
            new Job<List<ChartArchive.Item>>("正在读取模板") {
                List<ChartArchive.Item> work() throws Exception {
                    try (InputStream in = host.getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new IOException("无法打开模板文件");
                        return ChartArchive.read(in);
                    }
                }
                void done(final List<ChartArchive.Item> items) {
                    Choices choices = new Choices(items.size());
                    for (int i = 0; i < items.size(); i++)
                        choices.set(i, items.get(i).depth, items.get(i).title);
                    choose("选择导入条目", "选择导入位置", choices, new Selection() {
                        public void accept(boolean[] checked, int count) { destination(items, checked, count); }
                    });
                }
            }.start();
        }
        return true;
    }

    private void destination(final List<ChartArchive.Item> items, final boolean[] checked, final int count) {
        final List<ChartTree.Row> rows = panel.tree.ordered(true);
        String[] labels = new String[rows.size() + 1];
        labels[0] = "全部条目（顶层）";
        for (int i = 0; i < rows.size(); i++) {
            ChartTree.Row row = rows.get(i);
            labels[i + 1] = Choices.label(row.depth + 1, row.node.title);
        }
        final AlertDialog dialog = new AlertDialog.Builder(host).setTitle("导入到")
            .setSingleChoiceItems(labels, 0, null).setNegativeButton("取消", null)
            .setPositiveButton("导入 " + count + " 项", null).create();
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                int pos = dialog.getListView().getCheckedItemPosition();
                if (pos < 0) return;
                final long parent = pos == 0 ? ChartStore.HOME : rows.get(pos - 1).node.id;
                dialog.dismiss();
                new Job<Long>("正在导入模板") {
                    Long work() {
                        ChartStore db = new ChartStore(host.getApplicationContext());
                        try { return db.importItems(parent, items, checked); }
                        finally { db.close(); }
                    }
                    void done(Long first) {
                        long id = parent;
                        while (id != ChartStore.HOME) { panel.tree.open(id); id = panel.store.get(id).parent; }
                        panel.refresh(true, first);
                        panel.toast("已导入 " + count + " 个条目");
                    }
                }.start();
            }
        });
    }

    private interface Selection { void accept(boolean[] checked, int count); }

    private static final class Choices {
        final String[] labels;
        final int[] depths;
        Choices(int size) { labels = new String[size]; depths = new int[size]; }
        Choices(List<ChartTree.Row> rows) {
            this(rows.size());
            for (int i = 0; i < rows.size(); i++) set(i, rows.get(i).depth, rows.get(i).node.title);
        }
        void set(int i, int depth, String name) { depths[i] = depth; labels[i] = label(depth, name); }
        static String label(int depth, String name) {
            StringBuilder label = new StringBuilder();
            for (int i = 0; i < Math.min(depth, 8); i++) label.append("　");
            if (depth > 8) label.append("… ");
            return label.append(name).toString();
        }
    }

    private void choose(String title, String action, final Choices choices, final Selection selection) {
        final boolean[] checked = new boolean[choices.labels.length];
        final AlertDialog dialog = new AlertDialog.Builder(host).setTitle(title)
            .setMultiChoiceItems(choices.labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                public void onClick(DialogInterface which, int position, boolean value) {
                    AlertDialog d = (AlertDialog)which;
                    checked[position] = value;
                    ListView list = d.getListView();
                    for (int i = position + 1; i < checked.length && choices.depths[i] > choices.depths[position]; i++) {
                        checked[i] = value; list.setItemChecked(i, value);
                    }
                    sync(d, checked);
                }
            }).setPositiveButton(action, null).setNegativeButton("取消", null).setNeutralButton("全选", null).create();
        dialog.show();
        sync(dialog, checked);
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean value = count(checked) < checked.length;
                Arrays.fill(checked, value);
                for (int i = 0; i < checked.length; i++) dialog.getListView().setItemChecked(i, value);
                sync(dialog, checked);
            }
        });
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dialog.dismiss();
                selection.accept(checked, count(checked));
            }
        });
    }

    private static int count(boolean[] checked) {
        int total = 0;
        for (boolean value : checked) if (value) total++;
        return total;
    }
    private static void sync(AlertDialog dialog, boolean[] checked) {
        int total = count(checked);
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(total > 0);
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setText(total == checked.length ? "清空选择" : "全选");
    }

    private abstract class Job<T> extends AsyncTask<Void, Void, T> {
        final String message;
        String error;
        Job(String message) { this.message = message; }
        abstract T work() throws Exception;
        abstract void done(T result);
        void start() {
            progress = ProgressDialog.show(host, null, message, true, false);
            executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
        }
        @Override protected T doInBackground(Void... unused) {
            try { return work(); }
            catch (Exception e) {
                error = e instanceof IllegalArgumentException || e instanceof IOException ? e.getMessage() : null;
                if (error == null) error = "请检查文件和存储空间后重试";
                return null;
            }
        }
        @Override protected void onPostExecute(T result) {
            if (host.isDestroyed() || host.isFinishing()) return;
            progress.dismiss(); progress = null;
            if (error != null) new AlertDialog.Builder(host).setTitle("模板文件操作失败")
                .setMessage(error).setPositiveButton("确定", null).show();
            else done(result);
        }
    }
}
