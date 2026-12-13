package gg.feral.burrow.pathfinder;

import java.util.*;
import static gg.feral.burrow.pathfinder.SuggestionEngine.*;

/** C02: first-action recipes, not purchases, travel, future yields or sustained supplies.
 * OSRS Wiki orb pages and Cooking table, checked 2026-11-05; see docs/C02-SOURCES.md. */
public final class ProductionRecipes {
    private ProductionRecipes() {}
    /** Exact batch semantics shared by quantity planners. XP uses tenths, never binary floats. */
    public static final class Material {
	private final int itemId;
	private final String name;
	public int itemId() { return itemId; }
	public String name() { return name; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Material)) return false;
		Material o = (Material) other;
		return itemId == o.itemId && java.util.Objects.equals(name, o.name);
	}
	@Override public int hashCode() { return java.util.Objects.hash(itemId, name); }
	@Override public String toString() { return "Material[" + "itemId=" + itemId + ", " + "name=" + name + "]"; }

        public Material(int itemId, String name) {
            if(itemId<=0 || name==null || name.isBlank())throw new IllegalArgumentException("material");
		this.itemId = itemId;
		this.name = name;
	}
    }
    public static final class ActionRecipe {
	private final String id;
	private final String title;
	private final String skill;
	private final long xpTenths;
	private final Map<Material,Long> consumed;
	private final Map<Material,Long> produced;
	private final List<Material> tools;
	private final Map<String,Integer> levels;
	private final Set<String> quests;
	private final boolean members;
	private final String source;
	public String id() { return id; }
	public String title() { return title; }
	public String skill() { return skill; }
	public long xpTenths() { return xpTenths; }
	public Map<Material,Long> consumed() { return consumed; }
	public Map<Material,Long> produced() { return produced; }
	public List<Material> tools() { return tools; }
	public Map<String,Integer> levels() { return levels; }
	public Set<String> quests() { return quests; }
	public boolean members() { return members; }
	public String source() { return source; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof ActionRecipe)) return false;
		ActionRecipe o = (ActionRecipe) other;
		return java.util.Objects.equals(id, o.id) && java.util.Objects.equals(title, o.title) && java.util.Objects.equals(skill, o.skill) && xpTenths == o.xpTenths && java.util.Objects.equals(consumed, o.consumed) && java.util.Objects.equals(produced, o.produced) && java.util.Objects.equals(tools, o.tools) && java.util.Objects.equals(levels, o.levels) && java.util.Objects.equals(quests, o.quests) && members == o.members && java.util.Objects.equals(source, o.source);
	}
	@Override public int hashCode() { return java.util.Objects.hash(id, title, skill, xpTenths, consumed, produced, tools, levels, quests, members, source); }
	@Override public String toString() { return "ActionRecipe[" + "id=" + id + ", " + "title=" + title + ", " + "skill=" + skill + ", " + "xpTenths=" + xpTenths + ", " + "consumed=" + consumed + ", " + "produced=" + produced + ", " + "tools=" + tools + ", " + "levels=" + levels + ", " + "quests=" + quests + ", " + "members=" + members + ", " + "source=" + source + "]"; }

        public ActionRecipe(String id, String title, String skill, long xpTenths, Map<Material,Long> consumed, Map<Material,Long> produced, List<Material> tools, Map<String,Integer> levels, Set<String> quests, boolean members, String source) {
            if(id==null || id.isBlank() || title==null || title.isBlank() || skill==null ||
               xpTenths<0 || source==null || source.isBlank())throw new IllegalArgumentException("recipe");
            consumed=Collections.unmodifiableMap(new LinkedHashMap<>(consumed));
            produced=Collections.unmodifiableMap(new LinkedHashMap<>(produced));
            tools=List.copyOf(tools);levels=Map.copyOf(levels);quests=Set.copyOf(quests);
            if((produced.isEmpty() && xpTenths==0) ||
               consumed.values().stream().anyMatch(q->q==null || q<=0) ||
               produced.values().stream().anyMatch(q->q==null || q<=0) ||
               levels.values().stream().anyMatch(l->l==null || l<1 || l>99))
                throw new IllegalArgumentException("recipe quantities/requirements");
		this.id = id;
		this.title = title;
		this.skill = skill;
		this.xpTenths = xpTenths;
		this.consumed = consumed;
		this.produced = produced;
		this.tools = tools;
		this.levels = levels;
		this.quests = quests;
		this.members = members;
		this.source = source;
	}
    }
    // Construction pilot: base XP, plain tools, no outfits/boosts/vouchers. Reviewed 2026-11-12.
    public static final Material TEAK_PLANK=new Material(8780,"Teak planks");
    public static final Material STEEL_NAILS=new Material(1539,"Steel nails");
    public static final Material SWAMP_PASTE=new Material(1941,"Swamp paste");
    public static final Material TEAK_KIT=new Material(31970,"Teak repair kits");
    public static final Material TEAK_LOG=new Material(6333,"Teak logs");
    public static final Material STEEL_BAR=new Material(2353,"Steel bars");
    public static final Material IRON_ORE=new Material(440,"Iron ore");
    public static final Material COAL=new Material(453,"Coal");
    public static final Material BRONZE_PICKAXE=new Material(1265,"Bronze pickaxe");
    public static final Material COINS=new Material(995,"Coins");
    public static final Material HAMMER=new Material(2347,"Hammer");
    public static final Material SAW=new Material(8794,"Saw");
    public static final Material BRONZE_AXE=new Material(1351,"Bronze axe");
    public static final ActionRecipe TEAK_REPAIR_KITS=new ActionRecipe("teak-kits","Teak repair kits",
        "Construction",1350,Map.of(TEAK_PLANK,2L,STEEL_NAILS,10L,SWAMP_PASTE,5L),
        Map.of(TEAK_KIT,2L),List.of(HAMMER,SAW),Map.of("Construction",30),Set.of("Pandemonium"),true,
        "https://oldschool.runescape.wiki/w/Teak_repair_kit");
    public static final ActionRecipe SAWMILL_TEAK=new ActionRecipe("sawmill-teak","Lumber Yard sawmill",
        "Construction",0,Map.of(TEAK_LOG,1L,COINS,500L),Map.of(TEAK_PLANK,1L),List.of(),Map.of(),Set.of(),true,
        "https://oldschool.runescape.wiki/w/Teak_plank");
    public static final ActionRecipe SMITH_STEEL_NAILS=new ActionRecipe("smith-steel-nails","Smith steel nails",
        "Smithing",375,Map.of(STEEL_BAR,1L),Map.of(STEEL_NAILS,15L),List.of(HAMMER),
        Map.of("Smithing",34),Set.of(),false,"https://oldschool.runescape.wiki/w/Steel_nails");
    // Ordinary furnace only: Blast Furnace uses a different coal ratio and access/fee model.
    public static final ActionRecipe SMELT_STEEL=new ActionRecipe("smelt-steel","Smelt steel at a normal furnace",
        "Smithing",175,Map.of(IRON_ORE,1L,COAL,2L),Map.of(STEEL_BAR,1L),List.of(),
        Map.of("Smithing",30),Set.of(),false,"https://oldschool.runescape.wiki/w/Steel_bar");
    // Existing Construction ore sources, now usable as terminal acquisition recipes.
    public static final ActionRecipe MINE_IRON=new ActionRecipe("mine-iron","Mine iron ore at south-east Varrock",
        "Mining",350,Map.of(),Map.of(IRON_ORE,1L),List.of(BRONZE_PICKAXE),Map.of("Mining",15),Set.of(),
        false,"https://oldschool.runescape.wiki/w/South-east_Varrock_mine");
    public static final ActionRecipe MINE_COAL=new ActionRecipe("mine-coal","Mine coal at Barbarian Village",
        "Mining",500,Map.of(),Map.of(COAL,1L),List.of(BRONZE_PICKAXE),Map.of("Mining",30),Set.of(),
        false,"https://oldschool.runescape.wiki/w/Barbarian_Village_mine");
    public static final class Check {
	private final State state;
	private final String detail;
	private final String next;
	public Check(State state, String detail, String next) {
		this.state = state;
		this.detail = detail;
		this.next = next;
	}
	public State state() { return state; }
	public String detail() { return detail; }
	public String next() { return next; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Check)) return false;
		Check o = (Check) other;
		return java.util.Objects.equals(state, o.state) && java.util.Objects.equals(detail, o.detail) && java.util.Objects.equals(next, o.next);
	}
	@Override public int hashCode() { return java.util.Objects.hash(state, detail, next); }
	@Override public String toString() { return "Check[" + "state=" + state + ", " + "detail=" + detail + ", " + "next=" + next + "]"; }
}
    private static final class Recipe {
	private final int item;
	private final String name;
	private final int level;
	private final boolean members;
	public Recipe(int item, String name, int level, boolean members) {
		this.item = item;
		this.name = name;
		this.level = level;
		this.members = members;
	}
	public int item() { return item; }
	public String name() { return name; }
	public int level() { return level; }
	public boolean members() { return members; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Recipe)) return false;
		Recipe o = (Recipe) other;
		return item == o.item && java.util.Objects.equals(name, o.name) && level == o.level && members == o.members;
	}
	@Override public int hashCode() { return java.util.Objects.hash(item, name, level, members); }
	@Override public String toString() { return "Recipe[" + "item=" + item + ", " + "name=" + name + ", " + "level=" + level + ", " + "members=" + members + "]"; }
}
    private static final List<Recipe> ORBS=List.of(new Recipe(571,"water orb",54,true),
        new Recipe(575,"earth orb",58,true),new Recipe(569,"fire orb",62,true),new Recipe(573,"air orb",66,true));
    // Ordinary single-ingredient fish/meat only. Special lesson/quest recipes are deliberately excluded.
    private static final List<Recipe> FOOD=List.of(new Recipe(317,"raw shrimps",1,false),
        new Recipe(321,"raw anchovies",1,false),new Recipe(2132,"raw beef",1,false),
        new Recipe(2134,"raw rat meat",1,false),new Recipe(2136,"raw bear meat",1,false),
        new Recipe(2138,"raw chicken",1,false),new Recipe(327,"raw sardine",1,false),
        new Recipe(345,"raw herring",5,false),new Recipe(353,"raw mackerel",10,true),
        new Recipe(335,"raw trout",15,false),new Recipe(341,"raw cod",18,true),
        new Recipe(331,"raw salmon",25,false),new Recipe(349,"raw pike",20,false),
        new Recipe(359,"raw tuna",30,false),new Recipe(377,"raw lobster",40,false),
        new Recipe(363,"raw bass",43,true),new Recipe(371,"raw swordfish",45,false),
        new Recipe(383,"raw shark",80,true));

    public static Check check(String id,Snapshot s) {
        boolean staff=id.equals("afk_battlestaves")||id.equals("gp_battlestaff_crafting");
        if(!staff&&!id.equals("afk_cooking"))return null;
        String verify=staff?"Verify fresh same-account battlestaff and orb quantities, then choose an orb within your Crafting level.":
            "Refresh ingredient quantities and verify your Cooking level and a usable fire or range; inspect the recipe before cooking.";
        var res=s.resources();
        if(s.bankStatus()!=BankStatus.VERIFIED_SAME_ACCOUNT || res==null || !res.reliable())
            return new Check(State.UNKNOWN,"Ingredient quantities or freshness unverified",verify);
        boolean unknown=false;
        if(staff) {
            Integer base=res.quantity(1391);
            if(base==null)unknown=true;
            else if(base<=0)return new Check(State.UNMET,"No battlestaff observed for the reviewed recipe",verify);
        }
        String skill=staff?"Crafting":"Cooking";
        List<String> tooHigh=new ArrayList<>();
        for(var recipe:staff?ORBS:FOOD) {
            Integer qty=res.quantity(recipe.item());
            if(qty==null){unknown=true;continue;}
            if(qty<=0)continue;
            State level=s.level(skill,recipe.level());
            if(level==State.UNKNOWN){unknown=true;continue;}
            if(level==State.UNMET){tooHigh.add(recipe.name()+" needs "+recipe.level()+" "+skill);continue;}
            if(recipe.members() && s.worldAccess()!=WorldAccess.MEMBERS) {
                if(s.worldAccess()==WorldAccess.UNKNOWN)unknown=true;
                continue;
            }
            if(staff && res.quantity(1391)==null){unknown=true;continue;}
            return new Check(State.MET,recipe.name()+" observed; "+recipe.level()+" "+skill+" requirement met",
                staff?"Attach the observed "+recipe.name()+" to a battlestaff; alching requires a separate spell and rune check.":
                    "Use the observed "+recipe.name()+" on an accessible fire or range; verify the cooking location first.");
        }
        if(unknown)return new Check(State.UNKNOWN,"A usable recipe is unverified in partial ingredient/level/access evidence",verify);
        String detail=tooHigh.isEmpty()?"No ingredients for a reviewed "+(staff?"battlestaff":"fish/meat")+" recipe observed":String.join("; ",tooHigh);
        String gather=verify;
        if(!staff && s.level("Fishing",1)==State.MET && res.quantity(303)!=null && res.quantity(303)>0)
            gather="Take the observed small fishing net to an accessible net fishing spot and gather raw shrimps; verify the route, then cook the catch at a fire or range.";
        return new Check(State.UNMET,detail,gather);
    }
}


