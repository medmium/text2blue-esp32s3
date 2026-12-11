package io.github.medmium.text2blue;

import android.content.ContextWrapper;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class ChartStoreCheck {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static int depth(ChartTree tree,long id){
        for(ChartTree.Row row:tree.visible())if(row.node.id==id)return row.depth;
        return -1;
    }
    private static void archiveChecks(ChartStore db,long a,long b,long child,long leaf) throws Exception {
        String body="  中文🙂\n第二行  ";
        db.updateBody(leaf,body);
        List<ChartArchive.Item> selected=db.exportItems(new long[]{leaf,b,a,child});
        byte[] file=ChartArchive.encode(selected);
        List<ChartArchive.Item> rows=ChartArchive.read(new ByteArrayInputStream(file));
        check(rows.size()==4 && rows.get(0).depth==0 && rows.get(1).depth==1
            && rows.get(2).depth==2 && rows.get(3).depth==0 && rows.get(2).body.equals(body));
        long copy=db.importItems(b,rows,new boolean[]{false,true,true,false});
        check(db.get(copy).parent==b && db.get(copy).title.equals(db.get(child).title));
        check(db.body(db.children(copy).get(0).id).equals(body));
        long other=db.importItems(b,rows,new boolean[]{false,true,true,false});
        check(db.get(other).title.equals(db.get(copy).title+"（2）") && db.get(copy).parent==b);
        long isolated=db.importItems(ChartStore.HOME,rows,new boolean[]{false,false,true,false});
        check(db.body(isolated).equals(body) && db.children(isolated).isEmpty());
        int before=db.children(b).size();
        try { db.importItems(b,Arrays.asList(new ChartArchive.Item(0,"临时",""),new ChartArchive.Item(0,"","")),
                new boolean[]{true,true});throw new AssertionError("partial import"); }
        catch(IllegalArgumentException expected){check(db.children(b).size()==before);}
        String json=new String(file,StandardCharsets.UTF_8);
        for(String broken:new String[]{json+" true",json.replace("templates.v1","templates.v2"),
                json.replaceFirst("\"depth\":0","\"depth\":2"),"{}"}){
            try{ChartArchive.read(new ByteArrayInputStream(broken.getBytes(StandardCharsets.UTF_8)));throw new AssertionError(broken);}
            catch(IOException expected){}
        }
        System.out.println("PASS selective export and import, promoted descendants, Unicode body, same-name copies, rejected invalid files and transactional rollback");
    }
    public static void main(String[] args) throws Exception {
        final File scratch=new File(args[0]);
        ContextWrapper ctx=new ContextWrapper(null){
            @Override public File getNoBackupFilesDir(){return scratch;}
        };
        ChartStore db=new ChartStore(ctx);
        long a=db.add(1,"甲","顶层正文"),b=db.add(1,"乙","");
        long x=db.add(a,"同名","甲下的正文"),y=db.add(b,"同名","乙下的正文");
        check(db.children(x).isEmpty() && db.children(y).isEmpty());
        long parent=x;ChartTree tree=new ChartTree();
        for(int i=0;i<12;i++){tree.open(parent);parent=db.add(parent,"层"+i,"第"+i+"层正文");}
        long leaf=db.add(parent,"末级","末级正文");tree.open(parent);tree.open(a);tree.open(b);
        tree.replace(db.catalog());check(depth(tree,leaf)==14 && depth(tree,y)==1);
        tree.toggle(a);check(depth(tree,leaf)==-1 && depth(tree,y)==1);
        tree.toggle(a);check(depth(tree,leaf)==14);
        try{db.add(a," 同名 ","");throw new AssertionError();}catch(IllegalArgumentException ok){}
        try{db.rename(b,"甲");throw new AssertionError();}catch(IllegalArgumentException ok){}
        db.rename(x,"新名");check(db.body(x).equals("甲下的正文") && db.get(leaf).parent==parent);
        db.updateBody(a,"");db.updateBody(b,"以前无正文\n现在有正文");db.close();db=new ChartStore(ctx);
        check(!db.get(a).hasBody && db.get(b).hasBody && db.body(b).equals("以前无正文\n现在有正文"));
        check(db.get(x).title.equals("新名") && db.body(y).equals("乙下的正文"));
        archiveChecks(db,a,b,x,leaf);
        db.remove(x);tree.replace(db.catalog());
        check(!tree.isOpen(x) && !tree.isOpen(a) && depth(tree,leaf)==-1 && depth(tree,y)==1);
        for(ChartStore.Node n:db.children(1))db.remove(n.id);
        db.close();db=new ChartStore(ctx);check(db.children(1).isEmpty());db.close();
        System.out.println("PASS: optional content at every level, any item can parent children, 14-level tree, independent branches, duplicate names, edits, reopen and cascading deletion");
    }
}
