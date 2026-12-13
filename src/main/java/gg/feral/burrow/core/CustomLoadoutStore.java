package gg.feral.burrow.core;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;

/**
 * TPT-CUSTOM-LOADOUT-R01: per-account saved custom loadouts, stored through the host's existing local ConfigManager
 * group (the same read/write seam {@link GearSwapPreferences} uses). One key per authenticated account hash, so one
 * account can never read or overwrite another account's loadouts.
 *
 * <p>Fail closed: if the stored value exists but cannot be fully parsed, {@link #read} reports it unreadable and every
 * write is refused, so unknown data is never overwritten. Item IDs and quantities only; no bank contents.
 */
public final class CustomLoadoutStore {
    public static final int MAX_LOADOUTS = 30;
    static final String HEADER = "tpt-custom-loadouts-v1";
    private final Function<String,String> read;
    private final BiConsumer<String,String> write;

    public CustomLoadoutStore(Function<String,String> read, BiConsumer<String,String> write) {
        this.read=Objects.requireNonNull(read);this.write=Objects.requireNonNull(write);
    }

    public static String key(long account) {
        if(account==-1L)throw new IllegalArgumentException("Authenticated account required");
        return "custom_loadouts_"+Long.toUnsignedString(account,16);
    }

    /** {@code readable=false}: a value exists but is not understood; the list is empty and writes are refused. */
    public static final class Snapshot {
	private final List<CustomLoadout> loadouts;
	private final boolean readable;
	public List<CustomLoadout> loadouts() { return loadouts; }
	public boolean readable() { return readable; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Snapshot)) return false;
		Snapshot o = (Snapshot) other;
		return java.util.Objects.equals(loadouts, o.loadouts) && readable == o.readable;
	}
	@Override public int hashCode() { return java.util.Objects.hash(loadouts, readable); }
	@Override public String toString() { return "Snapshot[" + "loadouts=" + loadouts + ", " + "readable=" + readable + "]"; }

        public Snapshot(List<CustomLoadout> loadouts, boolean readable) { loadouts=List.copyOf(loadouts);
		this.loadouts = loadouts;
		this.readable = readable;
	}
        public Optional<CustomLoadout> find(String id) {
            return loadouts.stream().filter(l->l.id().equals(id)).findFirst();
        }
    }
    public static final class Outcome {
	private final boolean saved;
	private final String message;
	private final Snapshot snapshot;
	public Outcome(boolean saved, String message, Snapshot snapshot) {
		this.saved = saved;
		this.message = message;
		this.snapshot = snapshot;
	}
	public boolean saved() { return saved; }
	public String message() { return message; }
	public Snapshot snapshot() { return snapshot; }
	@Override public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Outcome)) return false;
		Outcome o = (Outcome) other;
		return saved == o.saved && java.util.Objects.equals(message, o.message) && java.util.Objects.equals(snapshot, o.snapshot);
	}
	@Override public int hashCode() { return java.util.Objects.hash(saved, message, snapshot); }
	@Override public String toString() { return "Outcome[" + "saved=" + saved + ", " + "message=" + message + ", " + "snapshot=" + snapshot + "]"; }
}

    public Snapshot read(long account) {
        if(account==-1L)return new Snapshot(List.of(),false);
        String raw=read.apply(key(account));
        if(raw==null || raw.isBlank())return new Snapshot(List.of(),true);
        try { return new Snapshot(decode(raw),true); }
        catch(RuntimeException unreadable) { return new Snapshot(List.of(),false); }
    }

    /** Adds a new loadout, or replaces the one with the same id. */
    public Outcome save(long account, CustomLoadout loadout) {
        Objects.requireNonNull(loadout);
        var current=read(account);
        if(!current.readable())return refused(current);
        List<CustomLoadout> next=new ArrayList<>(current.loadouts());
        int existing=indexOf(next,loadout.id());
        if(duplicateName(next,loadout.name(),loadout.id()))
            return new Outcome(false,"A custom loadout named \""+loadout.name()+"\" already exists.",current);
        if(existing>=0)next.set(existing,loadout);
        else {
            if(next.size()>=MAX_LOADOUTS)
                return new Outcome(false,"Custom loadout limit reached ("+MAX_LOADOUTS+"). Delete one first.",current);
            next.add(loadout);
        }
        return persist(account,next,"Saved \""+loadout.name()+"\".");
    }
    /** Updates the confirmed record in place, refusing a stale or deleted target. */
    public Outcome overwrite(long account, CustomLoadout expected,
                             List<CustomLoadout.Slot> equipment, List<CustomLoadout.Slot> inventory) {
        return overwrite(account, expected, equipment, inventory, RunePouchEvidence.UNKNOWN);
    }

    public Outcome overwrite(long account, CustomLoadout expected, List<CustomLoadout.Slot> equipment,
                             List<CustomLoadout.Slot> inventory, RunePouchEvidence pouch) {
        var current=read(account);
        if(!current.readable())return refused(current);
        int index=indexOf(current.loadouts(),expected.id());
        if(index<0)return new Outcome(false,"That custom loadout no longer exists.",current);
        var original=current.loadouts().get(index);
        if(!original.equals(expected))
            return new Outcome(false,"That custom loadout changed. Reopen it and try again.",current);
        CustomLoadout replacement;
        try {
            replacement=new CustomLoadout(original.id(),original.name(),original.boss(),original.method(),
                original.createdAtMillis(),equipment,inventory,pouch);
        } catch(IllegalArgumentException invalid) {
            return new Outcome(false,"Overwrite requires a complete gear and inventory snapshot.",current);
        }
        if(replacement.isEmpty())return new Outcome(false,"Nothing is worn or carried. Loadout kept.",current);
        List<CustomLoadout> next=new ArrayList<>(current.loadouts());
        next.set(index,replacement);
        return persist(account,next,"Overwrote \""+original.name()+"\" · "+replacement.itemCount()+" items.");
    }
    public Outcome duplicate(long account, CustomLoadout expected, String id, String name, long now) {
        var current = read(account);
        if (!current.readable()) return refused(current);
        if (!current.find(expected.id()).filter(expected::equals).isPresent() || current.find(id).isPresent())
            return new Outcome(false, "The saved loadout changed. Reopen it and try again.", current);
        return save(account, new CustomLoadout(id, name, expected.boss(), expected.method(), now,
            expected.equipment(), expected.inventory(), expected.runePouch()));
    }

    public Outcome rename(long account, String id, String newName) {
        var current=read(account);
        if(!current.readable())return refused(current);
        var name=CustomLoadout.cleanName(newName);
        if(name.isEmpty())return new Outcome(false,"Enter a loadout name.",current);
        List<CustomLoadout> next=new ArrayList<>(current.loadouts());
        int index=indexOf(next,id);
        if(index<0)return new Outcome(false,"That custom loadout no longer exists.",current);
        if(duplicateName(next,name.get(),id))
            return new Outcome(false,"A custom loadout named \""+name.get()+"\" already exists.",current);
        next.set(index,next.get(index).renamed(name.get()));
        return persist(account,next,"Renamed to \""+name.get()+"\".");
    }
    /** Assign a legacy preset with no reliable destination only after an explicit owner choice. */
    public Outcome assignUnassigned(long account, String id, String destinationId) {
        var current=read(account);
        if(!current.readable())return refused(current);
        List<CustomLoadout> next=new ArrayList<>(current.loadouts());
        int index=indexOf(next,id);
        if(index<0)return new Outcome(false,"That custom loadout no longer exists.",current);
        CustomLoadout original=next.get(index);
        if(!original.unassigned())
            return new Outcome(false,"This setup already belongs to "+original.association()+".",current);
        CustomLoadout assigned;
        try { assigned=original.assignedTo(destinationId); }
        catch(IllegalArgumentException invalid) {
            return new Outcome(false,"Select a known destination before assigning the setup.",current);
        }
        next.set(index,assigned);
        return persist(account,next,"Assigned \""+original.name()+"\" to "+assigned.association()+".");
    }
    public Outcome delete(long account, String id) {
        var current=read(account);
        if(!current.readable())return refused(current);
        List<CustomLoadout> next=new ArrayList<>(current.loadouts());
        int index=indexOf(next,id);
        if(index<0)return new Outcome(false,"That custom loadout no longer exists.",current);
        String name=next.remove(index).name();
        return persist(account,next,"Deleted \""+name+"\".");
    }

    private Outcome persist(long account, List<CustomLoadout> next, String message) {
        String encoded=encode(next);
        write.accept(key(account),encoded);
        // Read back: a host that silently drops the value must not look saved.
        var after=read(account);
        if(!after.readable() || !after.loadouts().equals(next))
            return new Outcome(false,"Custom loadouts could not be saved; nothing was changed.",after);
        return new Outcome(true,message,after);
    }
    private static Outcome refused(Snapshot current) {
        return new Outcome(false,"Saved custom loadouts are unreadable; nothing was overwritten.",current);
    }
    private static int indexOf(List<CustomLoadout> list, String id) {
        for(int i=0;i<list.size();i++)if(list.get(i).id().equals(id))return i;
        return -1;
    }
    private static boolean duplicateName(List<CustomLoadout> list, String name, String exceptId) {
        return list.stream().anyMatch(l->!l.id().equals(exceptId) && l.name().equalsIgnoreCase(name));
    }

    // ---- v1 text format: header line, then one tab-separated line per loadout. Text fields are Base64URL. ----
    static String encode(List<CustomLoadout> loadouts) {
        StringBuilder out=new StringBuilder(HEADER);
        for(var l:loadouts) {
            out.append('\n').append(l.id()).append('\t').append(b64(l.name())).append('\t')
               .append(b64(l.boss()==null?"":l.boss())).append('\t').append(b64(l.method()==null?"":l.method()))
               .append('\t').append(l.createdAtMillis()).append('\t').append(slots(l.equipment()))
               .append('\t').append(slots(l.inventory()));
            if (l.runePouch().itemId() != 0) {
                out.append('\t').append(l.runePouch().itemId());
                new TreeMap<>(l.runePouch().runes()).forEach((id, count) ->
                    out.append(',').append(id).append(':').append(count));
            }
        }
        return out.toString();
    }
    static List<CustomLoadout> decode(String raw) {
        String[] lines=raw.split("\n",-1);
        if(!lines[0].equals(HEADER))throw new IllegalArgumentException("unknown custom loadout format");
        List<CustomLoadout> out=new ArrayList<>();
        Set<String> ids=new HashSet<>();
        for(int i=1;i<lines.length;i++) {
            if(lines[i].isEmpty())continue;
            String[] f=lines[i].split("\t",-1);
            if(f.length!=7 && f.length!=8)throw new IllegalArgumentException("custom loadout field count");
            if(!ids.add(f[0]))throw new IllegalArgumentException("duplicate custom loadout id");
            out.add(new CustomLoadout(f[0],unb64(f[1]),unb64(f[2]),unb64(f[3]),Long.parseLong(f[4]),
                parseSlots(f[5],CustomLoadout.EQUIPMENT_SLOTS),parseSlots(f[6],CustomLoadout.INVENTORY_SLOTS),
                f.length==8 ? parsePouch(f[7]) : RunePouchEvidence.UNKNOWN));
        }
        if(out.size()>MAX_LOADOUTS)throw new IllegalArgumentException("too many custom loadouts");
        return out;
    }
    private static RunePouchEvidence parsePouch(String raw) {
        String[] parts = raw.split(",", -1);
        Map<Integer, Integer> runes = new HashMap<>();
        for (int i = 1; i < parts.length; i++) {
            String[] pair = parts[i].split(":", -1);
            if (pair.length != 2 || runes.putIfAbsent(Integer.parseInt(pair[0]), Integer.parseInt(pair[1])) != null)
                throw new IllegalArgumentException("Invalid captured rune pouch");
        }
        return new RunePouchEvidence(Integer.parseInt(parts[0]), runes);
    }

    private static String slots(List<CustomLoadout.Slot> slots) {
        StringJoiner joined=new StringJoiner(",");
        for(int i=0;i<slots.size();i++) {
            var s=slots.get(i);if(s==null)continue;
            joined.add(i+":"+s.itemId()+":"+s.quantity()+":"+s.bankItemId()+":"+b64(s.name()));
        }
        return joined.toString();
    }
    private static List<CustomLoadout.Slot> parseSlots(String field, int size) {
        List<CustomLoadout.Slot> out=new ArrayList<>(Collections.nCopies(size,null));
        if(field.isEmpty())return out;
        for(String part:field.split(",",-1)) {
            String[] p=part.split(":",-1);
            if(p.length!=5)throw new IllegalArgumentException("slot fields");
            int index=Integer.parseInt(p[0]);
            if(index<0 || index>=size || out.get(index)!=null)throw new IllegalArgumentException("slot index");
            out.set(index,new CustomLoadout.Slot(Integer.parseInt(p[1]),Integer.parseInt(p[2]),Integer.parseInt(p[3]),unb64(p[4])));
        }
        return out;
    }
    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
    private static String unb64(String s) {
        return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8);
    }
}
