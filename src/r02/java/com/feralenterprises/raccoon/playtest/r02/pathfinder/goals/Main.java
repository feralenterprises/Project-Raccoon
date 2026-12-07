package com.feralenterprises.raccoon.playtest.r02.pathfinder.goals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CLI: {@code Main <knowledge dir|--bundled> <goal id[,goal id...]|--list> <account.json> [--spicy-stew] [--facts <dir>] [--subgoals]} prints
 * the plan as JSON. {@code --facts} adds fact sheets (reference maps) read from a directory; they are never bundled.
 * {@code --subgoals} prints {@code {"root": id, "plans": {id: plan}}} for the goal and every quest in its tree, each planned
 * as its own destination: any dependency can become the goal.
 */
public final class Main {
	public static void main(String[] args) throws Exception {
		if (args.length < 3) {
			System.err.println("usage: Main <knowledge dir> <goal id|--list> <account.json> [--spicy-stew]");
			System.exit(2);
		}
		System.setOut(new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8"));
		Knowledge k = args[0].equals("--bundled") ? Knowledge.bundled() : Knowledge.load(Paths.get(args[0]));
		boolean stew = false, subgoals = false;
		for (int i = 3; i < args.length; i++) {
			if (args[i].equals("--spicy-stew")) stew = true;
			else if (args[i].equals("--subgoals")) subgoals = true;
			else if (args[i].equals("--facts") && i + 1 < args.length) k = k.withFacts(Paths.get(args[++i]));
		}
		GoalPlanner p = new GoalPlanner(k);
		if (args[1].equals("--list")) {
			System.out.println(Json.write(p.goals()));
			return;
		}
		Account a = Account.parse(Files.readString(Path.of(args[2]), StandardCharsets.UTF_8));
		// A comma-separated goal list plans those objectives together as one network (saved or hypothetical alike).
		Map<String, Object> root = args[1].contains(",")
			? p.planObjectives(java.util.Arrays.asList(args[1].split(",")), a, stew) : p.plan(args[1], a, stew);
		if (!subgoals) {
			System.out.println(Json.write(root));
			return;
		}
		Map<String, Object> plans = new LinkedHashMap<>();
		plans.put(args[1], root);
		for (Object o : (List<?>) root.get("nodes")) {
			@SuppressWarnings("unchecked") Map<String, Object> n = (Map<String, Object>) o;
			Object kind = n.get("kind");
			if (!"QUEST".equals(kind) && !"MINIQUEST".equals(kind)) continue;
			@SuppressWarnings("unchecked") String q = (String) ((Map<String, Object>) n.get("detail")).get("questId");
			if (!plans.containsKey(q)) plans.put(q, p.plan(q, a, stew));
		}
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("root", args[1]);
		out.put("plans", plans);
		System.out.println(Json.write(out));
	}
}
