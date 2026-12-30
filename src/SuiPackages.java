package in.imouto.applistcompat;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.util.Log;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;
import rikka.sui.Sui;

final class SuiPackages {
	static boolean needsPermission(String pkg) {
		return Boolean.TRUE.equals(SuiWorker.call(
			() -> connected(pkg)
				&& Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED));
	}

	static void requestPermission() {
		try {
			Shizuku.requestPermission(1);
		} catch (RuntimeException | LinkageError e) {
			Log.w("AppListCompat.SI", "Sui permission request unavailable");
		}
	}

	static Map<Integer, ArrayList<String>> query(String pkg, boolean uninstalled, int target) {
		return SuiWorker.call(() -> read(pkg, uninstalled, target));
	}

	private static boolean connected(String pkg) {
		return Shizuku.pingBinder() || (Sui.init(pkg) && Shizuku.pingBinder());
	}

	private static Object proxy(Class<?> api, String name) throws ReflectiveOperationException {
		IBinder service = SystemServiceHelper.getSystemService(name);
		return Class.forName(api.getName() + "$Stub")
			.getMethod("asInterface", IBinder.class)
			.invoke(null, new ShizukuBinderWrapper(service));
	}

	private static Map<Integer, ArrayList<String>> read(
		String pkg, boolean uninstalled, int target) {
		String stage = "permission";
		try {
			if (!connected(pkg)
				|| Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED)
				return null;

			stage = "users";
			Class<?> activity = Class.forName("android.app.IActivityManager");
			Class<?> users = Class.forName("android.os.IUserManager");
			Object um = proxy(users, "user");
			int[] ids =
				(int[]) activity.getMethod("getRunningUserIds").invoke(proxy(activity, "activity"));
			Method type = users.getMethod("isUserOfType", int.class, String.class);
			Method unlocked = users.getMethod("isUserUnlocked", int.class);

			stage = "packages";
			Class<?> packages = Class.forName("android.content.pm.IPackageManager");
			Object pm = proxy(packages, "package");
			Method get = packages.getMethod("getInstalledPackages", long.class, int.class);
			Method list = get.getReturnType().getMethod("getList");

			Map<Integer, ArrayList<String>> result = new LinkedHashMap<>();
			for (int id : ids) {
				if (target >= 0 && id != target)
					continue;
				if (id != 0 && !(boolean) type.invoke(um, id, "android.os.usertype.full.SECONDARY"))
					continue;
				if (!(boolean) unlocked.invoke(um, id))
					continue;
				long flags = uninstalled ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0;

				List<?> entries = (List<?>) list.invoke(get.invoke(pm, flags, id));
				if (entries.isEmpty())
					return null;
				ArrayList<String> names = new ArrayList<>(entries.size());
				for (Object entry : entries)
					names.add(((PackageInfo) entry).packageName);
				result.put(id, names);
			}
			return result;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			Log.w("AppListCompat.SI",
				"Sui " + stage + " unavailable " + e.getClass().getSimpleName());
			return null;
		}
	}
}
