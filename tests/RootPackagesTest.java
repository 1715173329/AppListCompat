package in.imouto.applistcompat;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class RootPackagesTest {
	private static Process run(String cmd) throws Exception {
		return new ProcessBuilder("/bin/sh", "-c", cmd).start();
	}

	public static void main(String[] args) throws Exception {
		String both = "printf '0\\nuser:0\\npackage:a\\npackage:b\\nuser:11\\npackage:a\\n'";
		var groups = RootPackages.read(run(both), -1);
		assert groups.size() == 2;
		assert groups.get(0).equals(Arrays.asList("a", "b"));
		assert groups.get(11).equals(List.of("a"));
		assert RootPackages.read(run(both), 0) == null;
		assert RootPackages.read(run(both), 11) == null;

		String secondary = "printf '0\\nuser:11\\npackage:b\\n'";
		assert RootPackages.read(run(secondary), 11).get(11).equals(List.of("b"));
		assert RootPackages.read(run(secondary), -1) == null;
		assert RootPackages.read(run("echo 0"), 11).isEmpty();

		for (String failure : List.of(
			"exit 1",
			"echo 0",
			"printf '2000\\nuser:0\\npackage:a\\n'",
			both + "; exit 1",
			both + "; echo error",
			both + "; echo user:0",
			both + "; echo user:12",
			both + "; echo user:-2",
			both + "; echo user:bad",
			both + "; echo package:",
			"printf '0\\npackage:a\\n'")) {
			assert RootPackages.read(run(failure), -1) == null;
		}

		Process stalled = run("exec sleep 10");
		assert RootPackages.read(stalled, 0) == null;
		assert stalled.waitFor(2, TimeUnit.SECONDS);

		String large =
			"awk 'BEGIN {print 0;print \"user:0\";for(i=0;i<8000;i++)print \"package:test.\" i}'";
		assert RootPackages.read(run(large), 0).get(0).size() == 8000;

		System.out.println("Root user isolation, failures, timeout and large output passed");
	}
}
