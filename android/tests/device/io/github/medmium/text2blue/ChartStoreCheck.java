package io.github.medmium.text2blue;

import android.content.ContextWrapper;
import java.io.File;

public final class ChartStoreCheck {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static long child(ChartStore db,long parent,String title){
        for(ChartStore.Node n:db.children(parent))if(n.title.equals(title))return n.id;
        throw new AssertionError("Missing fixture: "+title);
    }
    public static void main(String[] args){
        final File scratch=new File(args[0]);
        ContextWrapper ctx=new ContextWrapper(null){
            @Override public File getNoBackupFilesDir(){return scratch;}
        };
        ChartStore db=new ChartStore(ctx);
        long a=db.add(1,ChartStore.DEPT,"测试科室","");
        long x=db.add(a,ChartStore.DISEASE,"病种甲",""),y=db.add(a,ChartStore.DISEASE,"病种乙","");
        check(db.children(x).size()==2 && db.children(y).size()==2);
        long d1=child(db,x,ChartStore.ADMISSION),d2=child(db,y,ChartStore.ADMISSION);
        db.rename(d1,"专用入院记录");check(db.body(d1).equals(ChartStore.ADMISSION_BODY));
        db.updateBody(d1,"第一段\n第二段");check(db.get(d1).title.equals("专用入院记录"));
        check(db.body(d2).equals(ChartStore.ADMISSION_BODY));
        check(db.body(child(db,x,ChartStore.FIRST)).equals(ChartStore.FIRST_BODY));
        long dir=x;
        for(int i=0;i<12;i++)dir=db.add(dir,ChartStore.FOLDER,"层"+i,"");
        String body="【记录】\n体征：    \n\n待填写";
        long doc=db.add(dir,ChartStore.DOC,"自定义",body);
        try{db.add(a,ChartStore.DISEASE," 病种甲 ","");throw new AssertionError();}catch(IllegalArgumentException ok){}
        try{db.add(dir,ChartStore.DOC,"空正文","  ");throw new AssertionError();}catch(IllegalArgumentException ok){}
        try{db.add(doc,ChartStore.FOLDER,"无效","");throw new AssertionError();}catch(IllegalArgumentException ok){}
        try{db.rename(x,"病种乙");throw new AssertionError();}catch(IllegalArgumentException ok){}
        check(db.children(a).size()==2);
        db.close();db=new ChartStore(ctx);
        check(db.body(doc).equals(body) && db.body(d1).equals("第一段\n第二段"));
        db.remove(x);
        try{db.get(doc);throw new AssertionError();}catch(IllegalArgumentException ok){}
        check(db.get(y).title.equals("病种乙") && db.body(d2).equals(ChartStore.ADMISSION_BODY));
        db.remove(a);
        // Deleting all seeded entries is a user choice; opening the DB never reseeds them.
        for(ChartStore.Node n:db.children(1))db.remove(n.id);
        db.close();db=new ChartStore(ctx);check(db.children(1).isEmpty());db.close();
        System.out.println("PASS: disease defaults, nesting, uniqueness, independent edits, reopen, cascading delete");
    }
}
