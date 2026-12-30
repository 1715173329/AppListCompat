package in.imouto.applistcompat;

import android.app.Application;
import android.app.Instrumentation;
import android.content.pm.PackageManager.NameNotFoundException;
import android.os.Build;
import android.util.Log;
import io.github.libxposed.api.XposedModule;

public final class Module extends XposedModule {
	@Override
	public void onPackageReady(PackageReadyParam param) {
		String pkg = param.getPackageName();
		if (Build.VERSION.SDK_INT != 37 || !param.isFirstPackage()
			|| !pkg.equals(Application.getProcessName())
			|| (!AppOps.APP.equals(pkg) && !Names.SI.equals(pkg)))
			return;

		// The package class loader is ready before the Application exists.
		try {
			var start = Instrumentation.class.getMethod(
				"callApplicationOnCreate", Application.class);
			hook(start).intercept(chain -> {
				Application app = (Application) chain.getArg(0);
				if (pkg.equals(app.getPackageName()))
					install(app, pkg);
				return chain.proceed();
			});
		} catch (NoSuchMethodException e) {
			Log.w("AppListCompat", "Application callback unavailable", e);
		}
	}

	private void install(Application app, String pkg) {
		try {
			long version = app.getPackageManager().getPackageInfo(pkg, 0).getLongVersionCode();
			if (AppOps.APP.equals(pkg) && version == 1708)
				AppOps.install(this, app);
			else if (Names.SI.equals(pkg) && version == 36842)
				Storage.install(this, app);
		} catch (ReflectiveOperationException | NameNotFoundException | RuntimeException | LinkageError e) {
			Log.w("AppListCompat", "Adapter unavailable", e);
		}
	}
}
