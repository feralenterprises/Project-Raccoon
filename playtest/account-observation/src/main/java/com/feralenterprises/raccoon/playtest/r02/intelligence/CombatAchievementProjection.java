package com.feralenterprises.raccoon.playtest.r02.intelligence;

import java.util.*;
import com.feralenterprises.raccoon.playtest.r02.fixture.*;

final class CombatAchievementProjection {
    static boolean project(AccountObservationLedger ledger, FixtureSnapshot.Builder builder) {
        if(!ledger.scope().equals(builder.scope()) || !builder.scope().live())return false;
        Map<String,Evidence<?>> rows=ledger.rows(AccountObservation.Source.COMBAT_ACHIEVEMENTS);
        Evidence<Boolean> complete = QuestDiaryProjection.typed(rows.get("complete"), Boolean.class);
        if (complete.hasValue()) {
            CaptureState state = complete.value() ? CaptureState.VERIFIED : CaptureState.PARTIAL;
            builder.capture("combat-achievements", complete.status() == EvidenceStatus.STALE
                ? Evidence.stale(state, complete.observedAt(), complete.source())
                : Evidence.verified(state, complete.observedAt(), complete.source()));
        }
        for(Map.Entry<String,Evidence<?>> entry:rows.entrySet()) {
            String k=entry.getKey();
            if(!k.matches("task:[0-9]{1,4}:name"))continue;
            int id=Integer.parseInt(k.substring(5,k.length()-5));
            String prefix="task:"+id+":";
            Evidence<String> name=QuestDiaryProjection.typed(entry.getValue(),String.class);
            Evidence<String> boss=QuestDiaryProjection.typed(rows.get(prefix+"boss"),String.class);
            Evidence<Integer> tier=QuestDiaryProjection.typed(rows.get(prefix+"tier"),Integer.class);
            Evidence<Boolean> done=QuestDiaryProjection.typed(rows.get(prefix+"done"),Boolean.class);
            if(!name.hasValue()||!boss.hasValue()||!tier.hasValue()||tier.value()<1||tier.value()>6)continue;
            builder.combatAchievement(new FixtureSnapshot.CombatAchievement(id,name.value(),boss.value(),tier.value(),done));
        }
        return true;
    }
}
