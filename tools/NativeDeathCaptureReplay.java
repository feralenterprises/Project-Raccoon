package gg.feral.burrow.deathkeep;

import gg.feral.burrow.core.WildernessDeathRisk;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Replays every COMPLETE native Items Kept on Death capture of one local account (at least eight).
 *
 * <p>Correctness gates: (1) with each capture held out, the model trained on the others never contradicts it
 * (outcome, protected set, fee or guide risk); items it has never seen stay unknown, which is reported as held-out
 * coverage, not as a failure; (2) with all captures known, each kit is answered exactly (the production exact-capture
 * path). TPT-FINAL-QUAL-002: the previous version demanded exactly eight files and a complete held-out prediction,
 * which no leave-one-out model can give for an item seen in only one capture; it also crashed once the account held
 * a ninth capture.
 */
public final class NativeDeathCaptureReplay {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Supply the account's death-captures directory");
        Path folder = Path.of(args[0]);
        String account = folder.getFileName().toString();
        if (!account.matches("[0-9a-f]{16}")) throw new IllegalArgumentException("Keep the opaque account folder name");
        List<Path> files;
        try (var listing = Files.list(folder)) {
            files = listing.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().endsWith(".json"))
                .sorted().collect(Collectors.toList());
        }
        if (files.size() < 8) throw new IllegalArgumentException("Expected at least eight audited COMPLETE captures, found " + files.size());
        List<DeathKeepObservation> snapshots = new ArrayList<>();
        for (Path file : files) {
            if (Files.size(file) > 512 * 1024) throw new IllegalArgumentException("Capture exceeds the production size cap");
            var observation = DeathKeepObservation.fromJson("capture-" + (snapshots.size() + 1), Files.readString(file), account);
            if (observation == null) throw new IllegalArgumentException("Invalid or cross-account capture " + (snapshots.size() + 1));
            snapshots.add(observation);
        }
        int contradictions = 0, heldOutComplete = 0, exact = 0, n = snapshots.size();
        WildernessDeathRisk all = WildernessDeathRisk.fromObservations(snapshots);
        for (int index = 0; index < n; index++) {
            List<DeathKeepObservation> training = new ArrayList<>(snapshots);
            var target = training.remove(index);
            WildernessDeathRisk model = WildernessDeathRisk.fromObservations(training);
            var prediction = DeathKeepModel.predict(model.table(), target.scenario(), model.ironman(), target.carried());
            List<String> wrong = DeathKeepModel.mismatches(prediction, target, false);
            contradictions += wrong.size();
            if (prediction.status() == DeathKeepModel.Status.COMPLETE) heldOutComplete++;
            var own = DeathKeepModel.predict(all.table(), target.scenario(), all.ironman(), target.carried());
            List<String> exactDiff = DeathKeepModel.mismatches(own, target, true);
            if (exactDiff.isEmpty()) exact++;
            System.out.println(target.id() + " held-out " + prediction.status() + (wrong.isEmpty() ? " no contradiction" : " CONTRADICTS " + String.join("; ", wrong))
                + " | exact " + (exactDiff.isEmpty() ? "PASS" : String.join("; ", exactDiff)));
        }
        System.out.println("Native death captures: " + n + " COMPLETE; held-out contradictions " + contradictions
            + "; held-out fully predicted " + heldOutComplete + "/" + n + " (coverage, items seen once stay unknown); exact-capture answers " + exact + "/" + n);
        if (contradictions != 0 || exact != n) throw new AssertionError("Native death-capture parity failed");
    }
}
