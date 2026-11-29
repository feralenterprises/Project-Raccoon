package gg.feral.burrow.core;

import org.junit.jupiter.api.Test;
import java.util.*;
import gg.feral.burrow.bib.SlayerTask;
import static org.junit.jupiter.api.Assertions.*;

class C02AccessJUnitTest {
    private List<String> blocked=new ArrayList<>(),unknown=new ArrayList<>();
    private void review(String boss,String method,Map<String,Integer> levels,Map<String,String> quests,SlayerTask task) {
        blocked.clear();unknown.clear();EncounterAccess.review(boss,method,new AccountContext(levels,quests),task,blocked,unknown);
    }
    @Test void explicitUnknownQuestIsNotKnownUnfinished() {
        assertEquals(AccountContext.Check.UNKNOWN,new AccountContext(Map.of(),Map.of("Dragon Slayer II","UNKNOWN")).quest("Dragon Slayer II"));
        review("Vorkath","melee",Map.of(),Map.of("Dragon Slayer II","UNKNOWN"),SlayerTask.NONE);
        assertTrue(blocked.isEmpty());assertTrue(unknown.stream().anyMatch(x->x.contains("Dragon Slayer II")));
    }
    @Test void bossAccessIsSeparateFromWearLevels() {
        review("Kraken","Magic",Map.of("Magic",99,"Slayer",86),Map.of(),SlayerTask.of(20,"cave kraken"));
        assertTrue(blocked.stream().anyMatch(x->x.contains("Slayer 87")));
    }
    @Test void partialRegicideDoesNotRequireQuestCompletion() {
        review("Zulrah","Magic",Map.of(),Map.of("Regicide","IN_PROGRESS"),SlayerTask.NONE);
        assertTrue(blocked.isEmpty());assertTrue(unknown.stream().anyMatch(x->x.contains("Port Tyras")));
        assertTrue(unknown.stream().anyMatch(x->x.contains("permission")));
    }
    @Test void barrowsOnlyRequiresStartingHisFaithfulServants() {
        review("Barrows","Magic",Map.of(),Map.of("Priest in Peril","FINISHED","His Faithful Servants","IN_PROGRESS"),SlayerTask.NONE);
        assertTrue(blocked.isEmpty());assertTrue(unknown.isEmpty());
    }
    @Test void boostableGuildAccessDoesNotBlanketBlockHespori() {
        review("Hespori","Melee",Map.of("Farming",64),Map.of(),SlayerTask.NONE);
        assertTrue(blocked.isEmpty());assertTrue(unknown.stream().anyMatch(x->x.contains("boosts allowed")));
        assertTrue(unknown.stream().anyMatch(x->x.contains("fully grown")));
        review("Hespori","Melee",Map.of("Farming",59),Map.of(),SlayerTask.NONE);
        assertTrue(blocked.stream().anyMatch(x->x.contains("maximum +5")));
    }
    @Test void unobservedTaskStaysACheckAndWildernessAssignmentsCannotOpenShellbane() {
        var levels = Map.of("Slayer", 99);
        var quests = Map.of("Troubled Tortugans", "FINISHED");
        review("Shellbane gryphon", "Melee", levels, quests, SlayerTask.UNKNOWN);
        assertTrue(blocked.isEmpty());
        assertTrue(unknown.stream().anyMatch(s -> s.contains("task unobserved")));
        review("Shellbane gryphon", "Melee", levels, quests,
            SlayerTask.of(20, "gryphons", SlayerTask.MASTER_KRYSTILIA, null));
        assertFalse(blocked.isEmpty());
        review("Shellbane gryphon", "Melee", levels, quests, SlayerTask.of(20, "gryphons"));
        assertTrue(blocked.isEmpty());
        assertTrue(unknown.isEmpty());
    }

    @Test void knownWrongKonarAreaBlocksButUnmodelledAreaRemainsProvisional() {
        var levels = Map.of("Slayer", 99);
        review("Alchemical Hydra", "Melee", levels, Map.of(),
            SlayerTask.of(20, "hydras", SlayerTask.MASTER_KONAR, "Slayer Tower"));
        assertTrue(blocked.stream().anyMatch(x -> x.contains("Konar task area") && x.contains("does not cover")),
            "a known wrong Konar location is a blocker, not just a checklist item");

        review("Alchemical Hydra", "Melee", levels, Map.of(),
            SlayerTask.of(20, "hydras", SlayerTask.MASTER_KONAR, "Karuulm Slayer Dungeon"));
        assertTrue(blocked.stream().noneMatch(x -> x.contains("Konar task area")));
        assertTrue(unknown.stream().noneMatch(x -> x.contains("assigned task area")));

        review("Shellbane gryphon", "Melee", levels, Map.of("Troubled Tortugans", "FINISHED"),
            SlayerTask.of(20, "gryphons", SlayerTask.MASTER_KONAR, "The Great Conch"));
        assertTrue(blocked.stream().noneMatch(x -> x.contains("Konar task area")));
        assertTrue(unknown.stream().anyMatch(x -> x.contains("verify assigned task area")),
            "an unmapped Konar area must remain unknown instead of automatically permitting the boss");
    }

    @Test void taskFreeCanyonAndDiaryAlternativeRemainPossible() {
        review("Lizardman Shamans","Canyon",Map.of(),Map.of(),SlayerTask.NONE);assertTrue(blocked.isEmpty());
        review("Lizardman Shamans","Lizardman Caves",Map.of(),Map.of(),SlayerTask.NONE);assertFalse(blocked.isEmpty());
        review("Thermonuclear smoke devil","Melee",Map.of("Slayer",93),Map.of(),SlayerTask.NONE);
        assertTrue(blocked.isEmpty());assertTrue(unknown.stream().anyMatch(x->x.contains("Diary exception")));
    }
}
