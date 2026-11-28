package com.feralenterprises.raccoon.research.ds1;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Command line entry for Feral Labs and reviewers.
 *   plan &lt;account.json&gt;            plan as JSON (pathfinder.ds1.plan/1)
 *   text &lt;account.json&gt;            plan as a readable walkthrough
 *   replay &lt;account.json&gt; [truth]  replay the journey with modelled effects
 *   catalog                          catalog version and SHA-256
 */
public final class Cli {
	private Cli() {}

	public static void main(String[] args) throws Exception {
		if (args.length == 0) { System.err.println("usage: plan|text|replay <account.json> [truth.json] | catalog"); System.exit(2); }
		Catalog c = Catalog.loadDefault();
		Planner p = new Planner(c);
		switch (args[0]) {
			case "catalog":
				System.out.println(c.version + " " + c.sha256);
				break;
			case "plan":
				System.out.print(Json.write(p.plan(read(args[1])).toJson()));
				break;
			case "text":
				System.out.print(p.plan(read(args[1])).render());
				break;
			case "replay": {
				Map<String, Object> truth = args.length > 2 ? Json.parseObject(Files.readString(Paths.get(args[2]), StandardCharsets.UTF_8)) : null;
				Replay.Result r = new Replay(p, 120).run(read(args[1]), truth);
				Map<String, Object> out = new LinkedHashMap<>();
				out.put("schema", "pathfinder.ds1.replay/1");
				out.put("catalogSha256", c.sha256);
				out.put("completed", r.completed);
				out.put("stopReason", r.stopReason);
				out.put("turns", (long) r.appliedStepIds.size());
				out.put("earnSteps", (long) r.earnSteps);
				out.put("appliedStepIds", new java.util.ArrayList<Object>(r.appliedStepIds));
				System.out.print(Json.write(out));
				break;
			}
			default:
				System.err.println("unknown command " + args[0]);
				System.exit(2);
		}
	}

	static Account read(String path) throws Exception {
		return Account.parse(Files.readString(Paths.get(path), StandardCharsets.UTF_8));
	}
}
