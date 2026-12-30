package in.imouto.applistcompat.querytest;

import android.app.Instrumentation;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

public final class Probe extends Instrumentation {
	@Override
	public void onCreate(Bundle args) {
		start();
	}

	@Override
	public void onStart() {
		Bundle result = new Bundle();

		String stage = "interface";
		try {
			if (Process.myUid() < 10000)
				throw new AssertionError();

			Class<?> api = Class.forName("android.content.pm.IPackageManager");

			stage = "getInstalledPackages";
			Method query = api.getMethod(stage, long.class, int.class);
			result.putString("return", query.getReturnType().getName());

			stage = "getList";
			query.getReturnType().getMethod(stage);

			stage = "package service";
			Object binder = Class.forName("android.os.ServiceManager")
				.getMethod("getService", String.class)
				.invoke(null, "package");
			Method asInterface = Class.forName("android.content.pm.IPackageManager$Stub")
				.getMethod("asInterface", IBinder.class);
			Object direct = asInterface.invoke(null, binder);
			int[] transactions = {0};
			IBinder relay = (IBinder) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] {IBinder.class}, (self, method, params) -> {
					if (method.getName().equals("transact"))
						transactions[0]++;
					return method.invoke(binder, params);
				});
			Object forwarded = asInterface.invoke(null, relay);
			for (int flags : new int[] {0x1000, 0x1040}) {
				stage = "query " + flags;
				List<?> expected = (List<?>) query.getReturnType().getMethod("getList").invoke(
					query.invoke(direct, (long) flags, 0));
				transactions[0] = 0;
				List<?> actual = PackageQuery.list(
					api, forwarded, (f, u) -> { throw new AssertionError(); }, flags, 0);
				if (transactions[0] != 1 || actual.isEmpty() || actual.size() != expected.size()) {
					throw new AssertionError();
				}
				for (int i = 0; i < actual.size(); i++) {
					PackageInfo a = (PackageInfo) actual.get(i);
					PackageInfo b = (PackageInfo) expected.get(i);
					if (!a.packageName.equals(b.packageName)
						|| !Arrays.equals(a.requestedPermissions, b.requestedPermissions)
						|| !Arrays.equals(a.signatures, b.signatures))
						throw new AssertionError();
				}
				result.putString(stage, "matched");
			}
			finish(-1, result);
		} catch (Throwable e) {
			result.putString("failure", stage + " " + e.getClass().getName());
			finish(0, result);
		}
	}
}
