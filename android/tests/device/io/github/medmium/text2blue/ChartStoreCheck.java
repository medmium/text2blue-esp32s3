package io.github.medmium.text2blue;

import android.content.ContextWrapper;
import java.io.File;

public final class ChartStoreCheck {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static int depth(ChartTree tree,long id){
        for(ChartTree.Row row:tree.visible())if(row.node.id==id)return row.depth;
        return -1;
    }
    public static void main(String[] args){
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
        db.remove(x);tree.replace(db.catalog());
        check(!tree.isOpen(x) && !tree.isOpen(a) && depth(tree,leaf)==-1 && depth(tree,y)==1);
        for(ChartStore.Node n:db.children(1))db.remove(n.id);
        db.close();db=new ChartStore(ctx);check(db.children(1).isEmpty());db.close();
        System.out.println("PASS: optional content at every level, any item can parent children, 14-level tree, independent branches, duplicate names, edits, reopen and cascading deletion");
    }
}
