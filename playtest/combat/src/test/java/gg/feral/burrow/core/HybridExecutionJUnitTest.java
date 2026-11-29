package gg.feral.burrow.core;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HybridExecutionJUnitTest {
    @Test void slowerComplexSwitchCanLoseDespiteHigherRawDps(){
        var execution=new HybridExecution(600,4);
        double complex=execution.adjustedDps(7,500,10,2);
        double simple=execution.adjustedDps(6.8,500,2,2);
        assertTrue(simple>complex);assertEquals(12,execution.switchingSeconds(10,2));
        assertEquals(7,new HybridExecution(0,4).adjustedDps(7,500,10,2));
    }
    @Test void transitionFrequencyAndExecutionSpeedBothAffectTheEstimate(){
        assertTrue(new HybridExecution(600,8).adjustedDps(7,500,6,2)<new HybridExecution(600,4).adjustedDps(7,500,6,2));
        assertTrue(new HybridExecution(1200,4).adjustedDps(7,500,6,2)<new HybridExecution(600,4).adjustedDps(7,500,6,2));
        assertEquals(7,HybridExecution.DEFAULT.adjustedDps(7,500,0,0));
    }
    @Test void switchingAssumptionsSurviveOtherCombatSettingChanges(){
        var execution=new HybridExecution(900,6);
        var a=CombatAssumptions.DEFAULT.withHybridExecution(execution).withSettings(false,false,false)
            .withObserved(null,true,false).withBestGearSetupSettings(Map.of());
        assertEquals(execution,a.hybridExecution());assertNotEquals(CombatAssumptions.DEFAULT,a);
    }
}
