package io.github.medmium.text2blue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Only expanded ancestors expose their descendants. Expansion belongs to a directory ID. */
final class ChartTree {
    static final class Row {
        final ChartStore.Node node;
        final int depth;
        Row(ChartStore.Node node,int depth){this.node=node;this.depth=depth;}
    }
    private final HashMap<Long,List<ChartStore.Node>> children=new HashMap<Long,List<ChartStore.Node>>();
    private final HashSet<Long> expanded=new HashSet<Long>();
    void replace(List<ChartStore.Node> catalog){
        children.clear();
        for(ChartStore.Node n:catalog){
            List<ChartStore.Node> siblings=children.get(n.parent);
            if(siblings==null){siblings=new ArrayList<ChartStore.Node>();children.put(n.parent,siblings);}
            siblings.add(n);
        }
        expanded.retainAll(children.keySet());
    }
    boolean hasChildren(long id){return children.containsKey(id);}
    boolean isOpen(long id){return expanded.contains(id);}
    void open(long id){if(id!=ChartStore.HOME)expanded.add(id);}
    void toggle(long id){if(!expanded.remove(id))open(id);}
    private void pushChildren(ArrayDeque<Row> stack,long id,int depth){
        List<ChartStore.Node> list=children.get(id);
        if(list!=null)for(int i=list.size()-1;i>=0;i--)stack.push(new Row(list.get(i),depth));
    }
    List<Row> visible(){
        return ordered(false);
    }
    List<Row> ordered(boolean includeCollapsed){
        ArrayList<Row> result=new ArrayList<Row>();ArrayDeque<Row> stack=new ArrayDeque<Row>();
        pushChildren(stack,ChartStore.HOME,0);
        while(!stack.isEmpty()){
            Row r=stack.pop();result.add(r);
            if(includeCollapsed || isOpen(r.node.id))pushChildren(stack,r.node.id,r.depth+1);
        }
        return result;
    }
}
