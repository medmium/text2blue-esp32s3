package io.github.medmium.text2blue;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Local, transactional template library. The file is excluded from Android Auto Backup. */
final class ChartStore {
    // Existing v1 files require a kind value on INSERT. No application behavior reads it.
    private static final int LEGACY_KIND=4;
    static final long HOME=1;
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
            if (db.getVersion()==0) {
                db.beginTransaction();
                try {
                    db.execSQL("CREATE TABLE nodes (id INTEGER PRIMARY KEY AUTOINCREMENT,parent INTEGER REFERENCES nodes(id) ON DELETE CASCADE,kind INTEGER NOT NULL CHECK(kind BETWEEN 0 AND 4),title TEXT NOT NULL COLLATE NOCASE,body TEXT NOT NULL DEFAULT '',UNIQUE(parent,title))");
                    db.execSQL("INSERT INTO nodes(id,parent,kind,title) VALUES(1,NULL,0,'全部条目')");
                    seed("呼吸内科","肺炎");seed("心血管内科","高血压");
                    db.setVersion(1);db.setTransactionSuccessful();
                } finally {db.endTransaction();}
            } else if (db.getVersion()!=1) throw new SQLException("未知的模板库版本");
        } catch (RuntimeException ex) {db.close();throw ex;}
    }
    void close(){db.close();}
    private void seed(String dept,String disease) {
        long d=insert(HOME,dept,""),id=insert(d,disease,"");
        insert(id,ADMISSION,ADMISSION_BODY);insert(id,FIRST,FIRST_BODY);
    }
    private static String name(String input) {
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
        try(Cursor c=db.rawQuery("SELECT id,parent,(body<>''),title FROM nodes WHERE parent IS NOT NULL ORDER BY parent,id",null)) {
            while(c.moveToNext())out.add(node(c));
        }
        return out;
    }
    List<Node> children(long parent) {
        List<Node> out=new ArrayList<Node>();
        try(Cursor c=db.rawQuery("SELECT id,parent,(body<>''),title FROM nodes WHERE parent=? ORDER BY id",new String[]{String.valueOf(parent)})) {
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
    void remove(long id) {
        if(id==HOME)throw new IllegalArgumentException("不能删除根目录");
        db.delete("nodes","id=?",new String[]{String.valueOf(id)});
    }
}
