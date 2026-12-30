package in.imouto.applistcompat;

import android.app.Application;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.IInterface;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class AppOps {
	static final String APP = "rikka.appops";
	private static final String TAG = "AppListCompat.AppOps";

	static void install(XposedInterface module, Application app) throws ReflectiveOperationException {
		ClassLoader loader = app.getClassLoader();
		Class<?> client = Class.forName(APP + ".s4", false, loader);
		for (Method m : client.getDeclaredMethods()) {
			if (m.getReturnType() == List.class
				&& Arrays.equals(
					m.getParameterTypes(), new Class<?>[] {int.class, int.class, boolean.class})) {
				module.hook(m).intercept(chain -> intercept(chain, loader));
				Log.i(TAG, "List adapter ready");
				return;
			}
		}
	}

	private static Object intercept(Chain chain, ClassLoader loader) throws Throwable {
		NoSuchMethodError error;
		try {
			return chain.proceed();
		} catch (NoSuchMethodError e) {
			if (e.getMessage() == null || !e.getMessage().contains(
				"getInstalledPackages(JI)Landroid/content/pm/ParceledListSlice;"))
				throw e;
			error = e;
		}

		try {
			Class<?> api = Class.forName("android.content.pm.IPackageManager");
			Object service = packageService(loader, api);

			boolean hideFramework = (boolean) chain.getArg(2);
			long flags = (int) chain.getArg(0);
			if (hideFramework)
				flags |= PackageManager.GET_SIGNATURES;

			List<?> result = PackageQuery.list(
				api, service, (f, u) -> { throw error; }, flags, (int) chain.getArg(1));

			List<PackageInfo> visible = filter(result, hideFramework);
			Log.i(TAG, visible.isEmpty() ? "Empty list" : "List restored");
			return visible;
		} catch (Throwable failure) {
			// Keep the original error. Never retry under a different identity.
			Log.w(TAG, "Adapter unavailable " + failure.getClass().getName());
			throw error;
		}
	}

	private static List<PackageInfo> filter(List<?> packages, boolean hideFramework)
		throws Exception {
		Field overlay = PackageInfo.class.getField("overlayTarget");
		ArrayList<PackageInfo> visible = new ArrayList<>();
		PackageInfo framework = null;
		for (Object item : packages) {
			PackageInfo info = (PackageInfo) item;
			if (overlay.get(info) != null)
				continue;
			visible.add(info);
			if ("android".equals(info.packageName))
				framework = info;
		}

		if (hideFramework && framework != null && framework.signatures != null) {
			PackageInfo platform = framework;
			visible.removeIf(info -> Arrays.equals(info.signatures, platform.signatures));
		}
		return visible;
	}

	// The service holder in build 1708 refreshes its proxy after Binder death.
	private static Object packageService(ClassLoader loader, Class<?> api) throws Exception {
		Class<?> holder = Class.forName(APP + ".ku0", false, loader);
		Field field = holder.getDeclaredField("右舷鱼雷接近");
		field.setAccessible(true);
		for (Method m : field.getType().getDeclaredMethods()) {
			if (m.getParameterCount() == 0 && m.getReturnType() == IInterface.class) {
				m.setAccessible(true);
				return api.cast(m.invoke(field.get(null)));
			}
		}
		throw new NoSuchMethodException();
	}
}
