package gg.feral.burrow.deathkeep;

import gg.feral.burrow.core.WildernessDeathRisk;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Runs a held-out replay on eight COMPLETE captures exported from a single local account. */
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
        if (files.size() != 8) throw new IllegalArgumentException("Expected exactly eight audited COMPLETE captures");
        List<DeathKeepObservation> snapshots = new ArrayList<>();
        for (Path file : files) {
            if (Files.size(file) > 512 * 1024) throw new IllegalArgumentException("Capture exceeds the production size cap");
            var observation = DeathKeepObservation.fromJson("capture-" + (snapshots.size() + 1), Files.readString(file), account);
            if (observation == null) throw new IllegalArgumentException("Invalid or cross-account capture " + (snapshots.size() + 1));
            snapshots.add(observation);
        }
        int verified = 0;
        for (int index = 0; index < snapshots.size(); index++) {
            List<DeathKeepObservation> training = new ArrayList<>(snapshots);
            var target = training.remove(index);
            WildernessDeathRisk model = WildernessDeathRisk.fromObservations(training);
            var prediction = DeathKeepModel.predict(model.table(), target.scenario(), model.ironman(), target.carried());
            List<String> differences = DeathKeepModel.mismatches(prediction, target, true);
            if (differences.isEmpty()) verified++;
            System.out.println(target.id() + " " + prediction.status() + " "
                + (differences.isEmpty() ? "PASS" : String.join("; ", differences)));
        }
        System.out.println("Native death captures verified on held-out evidence: " + verified + "/8");
        if (verified != 8) throw new AssertionError("Native parity remains unverified");
    }
}
