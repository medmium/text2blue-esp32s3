package io.github.medmium.text2blue;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Local, transactional template library. The file is excluded from Android Auto Backup. */
final class ChartStore {
    // Existing v1 files require a kind value on INSERT. No application behavior reads it.
    private static final int LEGACY_KIND=4;
    static final long HOME=1;
    // New rows sort by their monotonically increasing ID until a drop records an explicit order.
    private static final String ORDER="COALESCE(position,id),id";
    enum Placement { BEFORE, AFTER, CHILD }
    private final SQLiteDatabase db;
    static final class Node {
        final long id,parent;
        final boolean hasBody;
        final String title;
        Node(long id,long parent,boolean hasBody,String title) {
            this.id=id;this.parent=parent;this.hasBody=hasBody;this.title=title;
        }
    }
    static final String ADMISSION="入院记录", FIRST="首次病程记录";
    static final String ADMISSION_BODY="主诉：\n现病史：\n既往史：\n个人史及家族史：\n体格检查：\n辅助检查：\n初步诊断：";
    static final String FIRST_BODY="病例特点：\n拟诊讨论（诊断依据及鉴别诊断）：\n诊疗计划：";

    ChartStore(Context context) {
        db=SQLiteDatabase.openOrCreateDatabase(new File(context.getNoBackupFilesDir(),"chart-templates.db"),null);
        try {
            db.setForeignKeyConstraintsEnabled(true);
            db.beginTransaction();
            try {
                int version=db.getVersion();
                if(version==0){
                    db.execSQL("CREATE TABLE nodes (id INTEGER PRIMARY KEY AUTOINCREMENT,parent INTEGER REFERENCES nodes(id) ON DELETE CASCADE,kind INTEGER NOT NULL CHECK(kind BETWEEN 0 AND 4),title TEXT NOT NULL COLLATE NOCASE,body TEXT NOT NULL DEFAULT '',position INTEGER,UNIQUE(parent,title))");
                    db.execSQL("INSERT INTO nodes(id,parent,kind,title) VALUES(1,NULL,0,'全部条目')");
                    seed("呼吸内科","肺炎");seed("心血管内科","高血压");
                }else if(version==1){
                    db.execSQL("ALTER TABLE nodes ADD COLUMN position INTEGER");
                }else if(version!=2)throw new SQLException("未知的模板库版本");
                if(version<2)db.setVersion(2);
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        } catch (RuntimeException ex) {db.close();throw ex;}
    }
    void close(){db.close();}
    private void seed(String dept,String disease) {
        long d=insert(HOME,dept,""),id=insert(d,disease,"");
        insert(id,ADMISSION,ADMISSION_BODY);insert(id,FIRST,FIRST_BODY);
    }
    static String name(String input) {
        String s=input.trim();
        if(s.isEmpty())throw new IllegalArgumentException("请填写名称");
        if(s.indexOf('\n')>=0 || s.indexOf('\r')>=0)throw new IllegalArgumentException("名称不能换行");
        return s;
    }
    private long insert(long parent,String title,String body) {
        ContentValues v=new ContentValues();v.put("parent",parent);v.put("kind",LEGACY_KIND);v.put("title",title);v.put("body",body);
        return db.insertOrThrow("nodes",null,v);
    }
    private static Node node(Cursor c){return new Node(c.getLong(0),c.getLong(1),c.getInt(2)!=0,c.getString(3));}
    Node get(long id) {
        try(Cursor c=db.rawQuery("SELECT id,parent,(body<>''),title FROM nodes WHERE id=?",new String[]{String.valueOf(id)})) {
            if(!c.moveToFirst())throw new IllegalArgumentException("这个条目已不存在");return node(c);
        }
    }
    List<Node> catalog() {
        List<Node> out=new ArrayList<Node>();
        try(Cursor c=db.rawQuery("SELECT id,parent,(body<>''),title FROM nodes WHERE parent IS NOT NULL ORDER BY parent,"+ORDER,null)) {
            while(c.moveToNext())out.add(node(c));
        }
        return out;
    }
    List<Node> children(long parent) {
        List<Node> out=new ArrayList<Node>();
        try(Cursor c=db.rawQuery("SELECT id,parent,(body<>''),title FROM nodes WHERE parent=? ORDER BY "+ORDER,new String[]{String.valueOf(parent)})) {
            while(c.moveToNext())out.add(node(c));
        }
        return out;
    }
    String body(long id) {
        try(Cursor c=db.rawQuery("SELECT body FROM nodes WHERE id=?",new String[]{String.valueOf(id)})) {
            if(!c.moveToFirst())throw new IllegalArgumentException("这个条目已不存在");return c.getString(0);
        }
    }
    long add(long parent,String title,String body) {
        String n=name(title);get(parent);
        try { return insert(parent,n,body.trim().isEmpty()?"":body); }
        catch(SQLiteConstraintException ex){throw new IllegalArgumentException("同一级已有同名条目");}
    }

    List<ChartArchive.Item> exportItems(long[] ids) throws java.io.IOException {
        HashSet<Long> selected = new HashSet<Long>();
        for (long id : ids) selected.add(id);
        List<ChartArchive.Item> result = new ArrayList<ChartArchive.Item>();
        db.beginTransactionNonExclusive();
        try {
            ChartTree tree = new ChartTree();
            tree.replace(catalog());
            // Each original depth records how many selected ancestors survive at that level.
            List<ChartTree.Row> rows = tree.ordered(true);
            int[] depths = new int[rows.size() + 1];
            long characters = 0;
            for (ChartTree.Row row : rows) {
                int depth = depths[row.depth];
                if (selected.remove(row.node.id)) {
                    String text = body(row.node.id);
                    characters += (long)row.node.title.length() + text.length();
                    ChartArchive.checkSize(characters);
                    result.add(new ChartArchive.Item(depth, row.node.title, text));
                    depth++;
                }
                depths[row.depth + 1] = depth;
            }
            if (!selected.isEmpty()) throw new IllegalArgumentException("所选条目已变更，请重新选择");
            db.setTransactionSuccessful();
            return result;
        } finally { db.endTransaction(); }
    }

    long importItems(long destination, List<ChartArchive.Item> items, boolean[] selected) {
        if (items.size() != selected.length) throw new IllegalArgumentException("条目选择无效");
        long[] parents = new long[items.size() + 1];
        parents[0] = destination;
        long first = -1;
        HashMap<String,Integer> nextSuffix = new HashMap<String,Integer>();
        db.beginTransaction();
        try {
            get(destination);
            for (int i = 0; i < items.size(); i++) {
                ChartArchive.Item item = items.get(i);
                long parent = parents[item.depth];
                if (selected[i]) {
                    String title = name(item.title);
                    String candidate = title;
                    if (hasName(parent, candidate)) {
                        String key = parent + "\n" + title;
                        Integer next = nextSuffix.get(key);
                        int suffix = next == null ? 2 : next;
                        do { candidate = title + "（" + suffix++ + "）"; } while (hasName(parent, candidate));
                        nextSuffix.put(key, suffix);
                    }
                    parent = insert(parent, candidate, item.body);
                    if (first == -1) first = parent;
                }
                parents[item.depth + 1] = parent;
            }
            if (first == -1) throw new IllegalArgumentException("请至少选择一个条目");
            db.setTransactionSuccessful();
            return first;
        } finally { db.endTransaction(); }
    }

    private boolean hasName(long parent, String title) {
        try (Cursor cursor = db.rawQuery("SELECT 1 FROM nodes WHERE parent=? AND title=?",
                new String[]{String.valueOf(parent), title})) {
            return cursor.moveToFirst();
        }
    }
    void rename(long id,String title) {
        if(id==HOME)throw new IllegalArgumentException("不能修改根条目");
        ContentValues v=new ContentValues();v.put("title",name(title));
        try {
            if(db.update("nodes",v,"id=?",new String[]{String.valueOf(id)})!=1)
                throw new IllegalArgumentException("这个条目已不存在");
        } catch(SQLiteConstraintException ex){throw new IllegalArgumentException("同一级已有同名条目");}
    }
    void updateBody(long id,String body) {
        if(id==HOME)throw new IllegalArgumentException("不能修改根条目");
        ContentValues v=new ContentValues();v.put("body",body.trim().isEmpty()?"":body);
        if(db.update("nodes",v,"id=?",new String[]{String.valueOf(id)})!=1)
            throw new IllegalArgumentException("这个条目已不存在");
    }
    void update(long id,String title,String body){
        db.beginTransaction();
        try{
            rename(id,title);updateBody(id,body);db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }

    long move(long id,long anchor,Placement placement){
        if(id==HOME || id==anchor || (anchor==HOME && placement!=Placement.CHILD))
            throw new IllegalArgumentException("请选择其他位置");
        db.beginTransaction();
        try{
            Node source=get(id),target=get(anchor);
            long parent=placement==Placement.CHILD?anchor:target.parent;
            for(long ancestor=parent;ancestor!=HOME;ancestor=get(ancestor).parent){
                if(ancestor==id)throw new IllegalArgumentException("不能移动到自己的子项中");
            }
            ArrayList<Long> order=new ArrayList<>();
            for(Node n:children(parent))if(n.id!=id)order.add(n.id);
            int index=order.size();
            if(placement!=Placement.CHILD){
                index=order.indexOf(anchor);
                if(index<0)throw new IllegalArgumentException("目标位置已变更");
                if(placement==Placement.AFTER)index++;
            }
            order.add(index,id);
            if(source.parent!=parent){
                ContentValues values=new ContentValues();values.put("parent",parent);
                db.update("nodes",values,"id=?",new String[]{String.valueOf(id)});
            }
            try(SQLiteStatement rank=db.compileStatement("UPDATE nodes SET position=?1 WHERE id=?2 AND COALESCE(position,id)<>?1")){
                for(int i=0;i<order.size();i++){
                    rank.bindLong(1,i+1L);rank.bindLong(2,order.get(i));rank.executeUpdateDelete();
                }
            }
            db.setTransactionSuccessful();return parent;
        }catch(SQLiteConstraintException ex){throw new IllegalArgumentException("目标位置已有同名条目");}
        finally{db.endTransaction();}
    }
    void remove(long id) {
        if(id==HOME)throw new IllegalArgumentException("不能删除根目录");
        db.delete("nodes","id=?",new String[]{String.valueOf(id)});
    }
}
