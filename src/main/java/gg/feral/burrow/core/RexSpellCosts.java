package gg.feral.burrow.core;

import java.util.*;
import java.util.regex.*;

/** Combat spell rune costs for one cast, from Best Gear Setup d7ef409 SpellRunes (BSD-2-Clause).
 * This is not a trip budget. Pouch contents, charges and combination runes are not witnessed here.
 */
final class RexSpellCosts {
    private RexSpellCosts() {}
    private static final Map<String,Map<Integer,Integer>> SPELLS=Map.ofEntries(
        Map.entry("wind strike", Map.of(556,1,558,1)),
        Map.entry("water strike", Map.of(556,1,555,1,558,1)),
        Map.entry("earth strike", Map.of(556,1,557,2,558,1)),
        Map.entry("fire strike", Map.of(556,2,554,3,558,1)),
        Map.entry("wind bolt", Map.of(556,2,562,1)),
        Map.entry("water bolt", Map.of(556,2,555,2,562,1)),
        Map.entry("earth bolt", Map.of(556,2,557,3,562,1)),
        Map.entry("fire bolt", Map.of(556,3,554,4,562,1)),
        Map.entry("wind blast", Map.of(556,3,560,1)),
        Map.entry("water blast", Map.of(556,3,555,3,560,1)),
        Map.entry("earth blast", Map.of(556,3,557,4,560,1)),
        Map.entry("fire blast", Map.of(556,4,554,5,560,1)),
        Map.entry("wind wave", Map.of(556,5,565,1)),
        Map.entry("water wave", Map.of(556,5,555,7,565,1)),
        Map.entry("earth wave", Map.of(556,5,557,7,565,1)),
        Map.entry("fire wave", Map.of(556,5,554,7,565,1)),
        Map.entry("wind surge", Map.of(556,7,21880,1)),
        Map.entry("water surge", Map.of(556,7,555,10,21880,1)),
        Map.entry("earth surge", Map.of(556,7,557,10,21880,1)),
        Map.entry("fire surge", Map.of(556,7,554,10,21880,1)),
        Map.entry("crumble undead", Map.of(556,2,557,2,562,1)),
        Map.entry("iban blast", Map.of(554,5,560,1)),
        Map.entry("magic dart", Map.of(558,4,560,1)),
        Map.entry("saradomin strike", Map.of(556,4,554,2,565,2)),
        Map.entry("claws of guthix", Map.of(556,4,554,1,565,2)),
        Map.entry("flames of zamorak", Map.of(556,1,554,4,565,2)),
        Map.entry("smoke rush", Map.of(556,1,554,1,562,2,560,2)),
        Map.entry("shadow rush", Map.of(556,1,562,2,560,2,566,1)),
        Map.entry("blood rush", Map.of(562,2,560,2,565,1)),
        Map.entry("ice rush", Map.of(555,2,562,2,560,2)),
        Map.entry("smoke burst", Map.of(556,2,554,2,562,4,560,2)),
        Map.entry("shadow burst", Map.of(556,1,562,4,560,2,566,2)),
        Map.entry("blood burst", Map.of(562,4,560,2,565,2)),
        Map.entry("ice burst", Map.of(555,4,562,4,560,2)),
        Map.entry("smoke blitz", Map.of(556,2,554,2,560,2,565,2)),
        Map.entry("shadow blitz", Map.of(556,2,560,2,565,2,566,2)),
        Map.entry("blood blitz", Map.of(560,2,565,4)),
        Map.entry("ice blitz", Map.of(555,3,560,2,565,2)),
        Map.entry("smoke barrage", Map.of(556,4,554,4,560,4,565,2)),
        Map.entry("shadow barrage", Map.of(556,4,560,4,565,2,566,3)),
        Map.entry("blood barrage", Map.of(560,4,565,4,566,1)),
        Map.entry("ice barrage", Map.of(555,6,560,4,565,2)),
        Map.entry("ghostly grasp", Map.of(556,4,562,1)),
        Map.entry("skeletal grasp", Map.of(557,8,560,1)),
        Map.entry("undead grasp", Map.of(554,12,565,1)),
        Map.entry("inferior demonbane", Map.of(554,3,562,1)),
        Map.entry("superior demonbane", Map.of(554,5,566,1)),
        Map.entry("dark demonbane", Map.of(554,7,566,2))
    );
    private static final Map<String,Set<Integer>> ELEMENTS=Map.of(
        "air",Set.of(556),"water",Set.of(555),"earth",Set.of(557),"fire",Set.of(554),
        "mist",Set.of(556,555),"dust",Set.of(556,557),"smoke",Set.of(556,554),
        "mud",Set.of(555,557),"steam",Set.of(555,554),"lava",Set.of(557,554));
    private static final Pattern BASIC=Pattern.compile("staff of (\\w+)");
    private static final Pattern ELEMENTAL=Pattern.compile("(?:mystic )?(\\w+) (?:battle)?staff\\b.*");
    private static final Pattern TOME=Pattern.compile("tome of (\\w+)");
    /** Full per-cast cost before any staff or tome supplies an element, or null for a spell this table does not know. */
    static Map<Integer,Integer> baseCost(String spell) {
        return SPELLS.get(spell==null?"":spell.toLowerCase(Locale.ROOT));
    }
    static Map<Integer,Integer> required(String spell,String weapon,String shield) {
        Map<Integer,Integer> base=SPELLS.get(spell==null?"":spell.toLowerCase(Locale.ROOT));
        if(base==null)return null;
        Map<Integer,Integer> result=new TreeMap<>(base);
        String w=weapon==null?"":weapon.toLowerCase(Locale.ROOT);
        if(w.startsWith("kodai wand"))result.remove(555);
        else if(w.startsWith("twinflame staff")){result.remove(555);result.remove(554);}
        else {removeElements(result,BASIC.matcher(w));removeElements(result,ELEMENTAL.matcher(w));}
        String s=shield==null?"":shield.toLowerCase(Locale.ROOT);
        // Only the active tome name is accepted; empty / uncharged states never provide runes.
        if(!s.contains("empty")&&!s.contains("uncharged")) removeElements(result,TOME.matcher(s));
        return result;
    }
    private static void removeElements(Map<Integer,Integer> costs,Matcher matcher) {
        if(matcher.matches()) for(int id:ELEMENTS.getOrDefault(matcher.group(1),Set.of())) costs.remove(id);
    }
    static String name(int id) {
        return gg.feral.burrow.Java11Compat.on(id, __sel39 -> { switch (__sel39) {
case 556: return "Air rune";
case 555: return "Water rune";
case 557: return "Earth rune";
case 554: return "Fire rune";
case 558: return "Mind rune";
case 562: return "Chaos rune";
case 560: return "Death rune";
case 565: return "Blood rune";
case 566: return "Soul rune";
case 563: return "Law rune";
case 9075: return "Astral rune";
case 21880: return "Wrath rune";
case 564: return "Cosmic rune";
case 4694: return "Steam rune";
case 4695: return "Mist rune";
case 4696: return "Dust rune";
case 4697: return "Smoke rune";
case 4698: return "Mud rune";
case 4699: return "Lava rune";
default: return "Rune";
} });
    }
}

