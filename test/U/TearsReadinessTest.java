package com.feralenterprises.raccoon.playtest.r02.intelligence;

import com.feralenterprises.raccoon.playtest.r02.fixture.AccountMaintenance;
import com.feralenterprises.raccoon.playtest.r02.fixture.AccountScope;
import com.feralenterprises.raccoon.playtest.r02.fixture.Evidence;
import com.feralenterprises.raccoon.playtest.r02.host.LiveObservation;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

public final class TearsReadinessTest {
    private static final long ACCOUNT = 170020;
    private static final Instant AT = Instant.parse("2026-12-15T00:00:00Z");
    private static final AccountMaintenance.Benefit TEARS = AccountMaintenance.Benefit.TEARS_OF_GUTHIX;

    private static Widget text(String value) {
        return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(), new Class<?>[] {Widget.class}, (o, method, args) -> {
            switch (method.getName()) {
                case "isHidden": return false;
                case "getText": return value;
                default: throw new AssertionError(method.getName());
            }
        });
    }

    private static void check(boolean result, String name) {
        if (!result) throw new AssertionError(name);
    }

    public static void main(String[] args) throws Exception {
        long[] account = {ACCOUNT};
        String[] title = {"Tears of Guthix"};
        String[] journal = {"<col=0000ff>I have had enough adventures to tell Juna more stories, and<br>"
            + "a week has passed since I last collected the Tears. I can visit Juna again now.</col>"};
        var client = (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
            (object, method, arguments) -> {
                switch (method.getName()) {
                    case "isClientThread": return true;
                    case "getGameState": return GameState.LOGGED_IN;
                    case "getAccountHash": return account[0];
                    case "getWorldType": return EnumSet.of(WorldType.MEMBERS);
                    case "getServerVarpValue": return 0;
                    case "getServerVarbitValue":
                        return ((int) arguments[0] == VarbitID.VARROCK_DIARY_EASY_COMPLETE) ? 1 : 0;
                    case "getWidget":
                        if (arguments[0].equals(InterfaceID.Questjournal.TITLE)) return text(title[0]);
                        if (arguments[0].equals(InterfaceID.Questjournal.QJ1)) return text(journal[0]);
                        return null;
                    default: throw new AssertionError(method.getName());
                }
            });
        var observer = new MaintenanceObservations(client);
        observer.tick(AT); observer.tick(AT); observer.tick(AT);
        var claim = observer.forAccount(ACCOUNT, AT).claim(TEARS);
        check(claim != null && claim.status == AccountMaintenance.Status.AVAILABLE, "Native ready text ignored");
        check(observer.forAccount(ACCOUNT, AT).claim(AccountMaintenance.Benefit.BATTLESTAVES).status
            == AccountMaintenance.Status.AVAILABLE, "Daily claims regressed");
        check(observer.forAccount(ACCOUNT + 1, AT).claim(TEARS) == null, "Leaked upkeep across accounts");
        var ready = observer.tearsReading(ACCOUNT);
        var scope = AccountScope.of(LiveObservation.accountKey(ACCOUNT), 1);
        var old = new AccountObservationLedger(scope, ACCOUNT);
        old.apply(new AccountObservation(scope, ACCOUNT, AccountObservation.Source.TEARS_READINESS,
            AccountObservation.State.VERIFIED, 1, AT, Map.of("journal", ready), Set.of()));
        var restarted = new AccountObservationLedger(AccountScope.of(scope.account(), 2), ACCOUNT);
        var stored = AccountHistory.decode(AccountHistory.capture(old).encode(), scope.account());
        check(stored.restore(restarted, ACCOUNT), "Persistence declined");
        Evidence<?> receipt = restarted.rows(AccountObservation.Source.TEARS_READINESS).get("journal");
        observer.reset();
        var prior = observer.forAccount(ACCOUNT, AT.plusSeconds(60), receipt).claim(TEARS);
        check(prior != null && prior.confidence == AccountMaintenance.Confidence.SAVED, "Restart promoted saved availability");
        check(observer.forAccount(ACCOUNT, AT.plusSeconds(8 * 86400L), receipt).claim(TEARS) == null, "Expired history shown as ready");

        observer.tick(AT); observer.tick(AT); observer.tick(AT);
        observer.varChanged(-1, VarbitID.TOG_MINIGAME_COLLECTING);
        observer.tick(AT.plusSeconds(1));
        check(observer.forAccount(ACCOUNT, AT.plusSeconds(1)).claim(TEARS) == null
                && "changed".equals(observer.tearsReading(ACCOUNT).value()),
            "A native activity change left a prior ready reading active");
        journal[0] = "I have had enough adventures to tell Juna more stories, but a week has not yet passed since I last collected the Tears.";
        observer.tick(AT.plusSeconds(2));
        check(observer.forAccount(ACCOUNT, AT.plusSeconds(2)).claim(TEARS).status == AccountMaintenance.Status.COOLDOWN,
            "Cooldown confused with adventure requirement");
        journal[0] = "I have not had enough adventures, but a week has passed since I last collected the Tears.";
        observer.tick(AT.plusSeconds(3));
        check(observer.forAccount(ACCOUNT, AT.plusSeconds(3)).claim(TEARS).status == AccountMaintenance.Status.INELIGIBLE,
            "Adventure requirement confused with cooldown");
        observer.reset();
        title[0] = "Another quest";
        observer.tick(AT); observer.tick(AT); observer.tick(AT);
        check(observer.forAccount(ACCOUNT, AT).claim(TEARS) == null, "Read foreign quest journal");
        System.out.println("Tears native journal, independent eligibility factors, cooldown invalidation and saved scope passed");
    }
}
