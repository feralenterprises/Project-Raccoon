package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.Gson;
import gg.feral.burrow.gearlab.TptOptimizerBridge;
import gg.feral.burrow.gearlab.calc.AttackReach;
import gg.feral.burrow.gearlab.data.CombatClass;
import gg.feral.burrow.gearlab.data.Monster;
import gg.feral.burrow.gearlab.data.WikiMonsters;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class KreeReachWaveJUnitTest {
    @Test void flyingBossAllowsHalberdAndSalamanderButNotWhip() throws Exception {
        Monster kree=WikiMonsters.get(new Gson()).monster("kree'arra (normal)");
        assertNotNull(kree);
        var halberd=TptOptimizerBridge.catalogItem(3204);
        var salamander=TptOptimizerBridge.catalogItem(10148);
        var whip=TptOptimizerBridge.catalogItem(4151);
        assertNotNull(halberd);assertNotNull(salamander);assertNotNull(whip);
        assertTrue(AttackReach.meleeAllowed(kree,halberd));
        assertTrue(AttackReach.meleeAllowed(kree,salamander));
        assertFalse(AttackReach.meleeAllowed(kree,whip));
        Monster aviansie=new Monster();aviansie.setName("Aviansie");aviansie.setId(3169);
        assertTrue(AttackReach.meleeAllowed(aviansie,halberd));
        assertTrue(AttackReach.meleeAllowed(aviansie,salamander));
        assertFalse(AttackReach.meleeAllowed(aviansie,whip));
    }
    @Test void onlyOwnedUsableMeleeWeaponsAreSelectedAgainstKree() {
        var request=new TptOptimizerBridge.Request();request.monster="kree'arra (normal)";
        request.combatClass=CombatClass.MELEE;
        request.attack=request.strength=request.defence=request.ranged=request.magic=request.prayer=request.hitpoints=99;
        request.holdings=Map.of(4151,1L);
        assertNull(TptOptimizerBridge.optimize(request).result,"whip cannot hit Kree");
        request.holdings=Map.of(4151,1L,3204,1L);
        var legal=TptOptimizerBridge.optimize(request);
        assertNotNull(legal.result,legal.failure);
        assertEquals(3204,legal.result.getLoadout().getWeapon().getId());
    }
}
