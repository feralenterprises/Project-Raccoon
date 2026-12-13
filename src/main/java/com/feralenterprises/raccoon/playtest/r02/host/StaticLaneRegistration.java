package com.feralenterprises.raccoon.playtest.r02.host;

import com.feralenterprises.raccoon.playtest.r02.assembly.FrozenPackageAssets;
import com.feralenterprises.raccoon.playtest.r02.assembly.LaneInputsArchive;
import com.feralenterprises.raccoon.playtest.r02.fixture.FixtureDispatcher;
import com.feralenterprises.raccoon.playtest.r02.panel.home.AdventurePanels;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.OutfitPanels;
import com.feralenterprises.raccoon.playtest.r02.panel.outfit.CombatCatalog;
import com.feralenterprises.raccoon.playtest.r02.panel.bank.AccountPanels;
import com.feralenterprises.raccoon.playtest.r02.panel.pathfinder.ProgressionPanels;
import com.feralenterprises.raccoon.playtest.r02.panel.friends.CollectionPanels;
import com.feralenterprises.raccoon.playtest.r02.shared.Lane;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteId;
import com.feralenterprises.raccoon.playtest.r02.shared.RouteRegistration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.swing.SwingUtilities;

/** Explicit route wiring for the complete native runtime. No reflective discovery or fallback for missing lanes. */
public final class StaticLaneRegistration {
    private StaticLaneRegistration() { }

    /** Transitional dev-input adapter; resource staging is a separate release gate. */
    public static List<RouteRegistration> load(Path laneInputs, Path frozenReview, FixtureDispatcher dispatcher)
        throws IOException {
        if (SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("load off the EDT");
        if (laneInputs == null) return List.of(); // preserve the existing no-input development preview
        if (!Files.isRegularFile(laneInputs)) throw new IOException("lane inputs ZIP not found");
        if (!LaneInputsArchive.ACCEPTED_SHA256.equals(FrozenPackageAssets.sha256(Files.readAllBytes(laneInputs))))
            throw new IOException("lane inputs ZIP is not the accepted one");
        return complete(List.of(
            AdventurePanels.registrations(laneInputs, frozenReview),
            OutfitPanels.registrations(laneInputs, frozenReview),
            AccountPanels.registrations(laneInputs, frozenReview),
            ProgressionPanels.registrations(laneInputs, frozenReview),
            CollectionPanels.registrations(laneInputs, frozenReview, dispatcher)));
    }

    /** Reads packaged static catalogs from the plugin classpath. Call off the EDT before mounting the routes. */
    public static List<RouteRegistration> bundled(FixtureDispatcher dispatcher) throws IOException {
        if (SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("load off the EDT");
        return bundled(dispatcher, CombatCatalog.bundled(), null);
    }

    public static List<RouteRegistration> bundled(FixtureDispatcher dispatcher, CombatCatalog combat, java.awt.image.BufferedImage activityHero) throws IOException {
        if (SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("load off the EDT");
        return complete(List.of(AdventurePanels.bundled(activityHero), OutfitPanels.registrations(combat), AccountPanels.bundled(),
            ProgressionPanels.bundled(), CollectionPanels.bundled(dispatcher)));
    }

    static List<RouteRegistration> complete(List<List<RouteRegistration>> lanes) {
        Lane[] owners = {Lane.ADVENTURE, Lane.COMBAT, Lane.ACCOUNT, Lane.PROGRESSION, Lane.COLLECTION};
        if (lanes.size() != owners.length) throw new IllegalStateException("incomplete lane set");
        EnumSet<RouteId> seen = EnumSet.noneOf(RouteId.class);
        List<RouteRegistration> out = new ArrayList<>();
        for (int i = 0; i < owners.length; i++) {
            for (RouteRegistration route : lanes.get(i)) {
                if (!owners[i].routes().contains(route.route()) || !owners[i].name().equals(route.owner()))
                    throw new IllegalStateException("foreign route: " + route.route());
                if (!seen.add(route.route())) throw new IllegalStateException("duplicate route: " + route.route());
                out.add(route);
            }
        }
        if (!seen.equals(EnumSet.allOf(RouteId.class))) throw new IllegalStateException("incomplete route set");
        return List.copyOf(out);
    }
}
