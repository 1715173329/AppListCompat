package in.imouto.applistcompat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class RootPackages {
	// Only numeric IDs from the user service reach the package command.
	static String command(boolean uninstalled, int target) {
		String query =
			"/system/bin/cmd package list packages " + (uninstalled ? "-u " : "") + "--user ";
		String owner = target <= 0 ? "echo user:0; " + query + "0 || exit 1; " : "";
		String start = "/system/bin/id -u && ";

		if (target == 0)
			return start + "echo user:0 && exec " + query + "0";

		return start + "{ " + owner + "/system/bin/cmd user list -v | /system/bin/sed -nE "
			+ "'s/^[0-9]+: id=([1-9][0-9]*), name=.*, "
			+ "type=full[.]SECONDARY, flags=[^,]*[(]running[)].*$/\\1/p'"
			+ " | while read -r u; do "
			+ (target > 0 ? "[ \"$u\" = " + target + " ] || continue; " : "")
			+ "[ \"$(/system/bin/cmd activity get-started-user-state \"$u\" 2>/dev/null)\" "
			+ "= RUNNING_UNLOCKED ] || continue; "
			+ "echo user:$u; " + query + "\"$u\" || exit 1; done; }";
	}

	static Map<Integer, ArrayList<String>> query(boolean uninstalled, int target) {
		try {
			return read(new ProcessBuilder("su", "-c", command(uninstalled, target))
				.redirectErrorStream(true)
				.start(),
				target);
		} catch (IOException | SecurityException e) {
			return null;
		}
	}

	static Map<Integer, ArrayList<String>> read(Process process, int target) {
		// Drain the pipe concurrently so large lists cannot block process exit.
		FutureTask<Map<Integer, ArrayList<String>>> task = new FutureTask<>(() -> {
			try (BufferedReader in = new BufferedReader(
					new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				if (!"0".equals(in.readLine()))
					return null;

				Map<Integer, ArrayList<String>> groups = new LinkedHashMap<>();
				ArrayList<String> names = null;
				String line;
				while ((line = in.readLine()) != null) {
					if (line.startsWith("user:")) {
						int user = Integer.parseInt(line.substring(5));
						if (user < 0 || (target >= 0 && user != target) || groups.containsKey(user))
							return null;
						names = new ArrayList<>();
						groups.put(user, names);
						continue;
					}
					if (names == null || !line.startsWith("package:") || line.length() == 8)
						return null;
					names.add(line.substring(8));
				}

				if (process.waitFor() != 0 || (target <= 0 && !groups.containsKey(0)))
					return null;
				if (groups.values().stream().anyMatch(ArrayList::isEmpty))
					return null;
				return groups;
			}
		});

		new Thread(task, "AppListCompat-Packages").start();
		try {
			return task.get(750, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		} catch (ExecutionException | TimeoutException e) {
			return null;
		} finally {
			task.cancel(true);
			if (process.isAlive())
				process.destroyForcibly();
		}
	}
}
