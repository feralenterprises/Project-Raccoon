package gg.feral.burrow.core;

import java.util.List;
import java.util.Map;

/** BIB-003.3 red scaffold: the standalone shelf's API, not yet recovered (always empty). */
public final class PrePotShelf {
    private PrePotShelf() {}
    public static final int COLUMNS=8;
    public static final List<String> LABELS=List.of();
    public static final class Section {
        public final int group; public final String label; public final int firstItemPosition, itemId;
        Section(int group,String label,int firstItemPosition,int itemId){this.group=group;this.label=label;this.firstItemPosition=firstItemPosition;this.itemId=itemId;}
    }
    public static final class Prepared {
        private final int[] ids; public final List<Section> sections; public final List<Integer> rows;
        Prepared(int[] ids,List<Section> sections,List<Integer> rows){this.ids=ids;this.sections=sections;this.rows=rows;}
        public int[] ids(){return ids.clone();}
        public boolean empty(){return sections.isEmpty();}
    }
    public static int[] shelf(Map<Integer,? extends Number> bank){return null;}
    public static Prepared prepare(Map<Integer,? extends Number> bank,Prepared previous){int[] ids=new int[56];java.util.Arrays.fill(ids,-1);return new Prepared(ids,List.of(),List.of());}
    public static List<String> unresolvedNames(){return List.of();}
}
