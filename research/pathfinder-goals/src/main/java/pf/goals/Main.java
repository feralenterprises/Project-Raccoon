package pf.goals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** CLI: {@code java pf.goals.Main <knowledge dir> <goal id> <account.json> [--spicy-stew]} prints the plan as JSON. */
public final class Main {
	public static void main(String[] args) throws Exception {
		if (args.length < 3) {
			System.err.println("usage: pf.goals.Main <knowledge dir> <goal id|--list> <account.json> [--spicy-stew]");
			System.exit(2);
		}
		System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
		Knowledge k = Knowledge.load(Paths.get(args[0]));
		GoalPlanner p = new GoalPlanner(k);
		if (args[1].equals("--list")) {
			System.out.println(Json.write(p.goals()));
			return;
		}
		Account a = Account.parse(Files.readString(Path.of(args[2]), StandardCharsets.UTF_8));
		boolean stew = args.length > 3 && args[3].equals("--spicy-stew");
		System.out.println(Json.write(p.plan(args[1], a, stew)));
	}
}
