package in.imouto.applistcompat;

import android.app.Application;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.Chain;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Storage {
	private static final String TAG = "AppListCompat.SI";

	static void install(XposedInterface module, Application app) throws ReflectiveOperationException {
		ClassLoader loader = app.getClassLoader();
		Class<?> proxy = Class.forName(Names.SI + ".zd0$a$a", false, loader);
		Class<?> slice = Class.forName(Names.SI + ".fv0", false, loader);
		Field items = null;
		for (Field f : slice.getSuperclass().getDeclaredFields()) {
			if (f.getType() == List.class && !Modifier.isStatic(f.getModifiers()))
				items = f;
		}
		if (items == null)
			return;
		items.setAccessible(true);

		Constructor<?> wrap = slice.getDeclaredConstructor(List.class);
		wrap.setAccessible(true);

		for (Method list : proxy.getDeclaredMethods()) {
			if (list.getReturnType() != slice
				|| !Arrays.equals(list.getParameterTypes(), new Class<?>[] {int.class, int.class}))
				continue;

			String type;
			switch (list.getName()) {
				case "没收舌头":
					type = Names.SI + ".RedirectPackageInfo";
					break;
				case "没收感叹号":
					type = PackageInfo.class.getName();
					break;
				default:
					continue;
			}

			for (Method one : proxy.getDeclaredMethods()) {
				if (one.getReturnType().getName().equals(type)
					&& Arrays.equals(one.getParameterTypes(),
						new Class<?>[] {String.class, int.class, int.class})) {
					one.setAccessible(true);
					module.hook(list).intercept(new Fill(app, items, wrap, one));
					Log.i(TAG, "Ready " + one.getReturnType().getSimpleName());
				}
			}
		}
	}

	private static final class Fill implements XposedInterface.Hooker {
		final Application app;
		final Field items;
		final Method one;
		final Constructor<?> wrap;

		Fill(Application app, Field items, Constructor<?> wrap, Method one) {
			this.app = app;
			this.items = items;
			this.wrap = wrap;
			this.one = one;
		}

		@Override
		public Object intercept(Chain chain) throws Throwable {
			Object original = chain.proceed();
			String stage = "original";
			try {
				if (original != null) {
					List<?> existing = (List<?>) items.get(original);
					if (existing != null && !existing.isEmpty()) {
						Log.i(TAG, "Original size=" + existing.size());
						return original;
					}
				}

				int flags = (int) chain.getArg(0);
				int user = (int) chain.getArg(1);
				if (user < -1
					|| !Process.myUserHandle().equals(android.os.UserHandle.getUserHandleForUid(0)))
					return original;

				long start = SystemClock.elapsedRealtime();

				stage = "provider";

				String arg = (flags & PackageManager.MATCH_UNINSTALLED_PACKAGES) == 0
					? "installed"
					: "uninstalled";

				ContentResolver resolver = app.getContentResolver();
				Bundle request = new Bundle();
				request.putInt("user", user);
				Bundle data = resolver.call(Names.URI, "list", arg, request);

				if (resolver.getPersistedUriPermissions().stream().noneMatch(
						grant -> Names.URI.equals(grant.getUri()) && grant.isReadPermission())) {
					try {
						resolver.takePersistableUriPermission(
							Names.URI, Intent.FLAG_GRANT_READ_URI_PERMISSION);
					} catch (SecurityException e) {
						Log.w(TAG, "Temporary read access only");
					}
				}

				stage = "lookup";
				List<Object> results = new ArrayList<>();
				int count = 0;
				for (String key : data.keySet()) {
					int target = Integer.parseInt(key);
					if (target < 0 || (user >= 0 && user != target))
						continue;
					ArrayList<String> names = data.getStringArrayList(key);
					count += names.size();
					for (String name : names) {
						Object info = one.invoke(chain.getThisObject(), name, flags, target);
						if (info != null)
							results.add(info);
					}
				}

				stage = "wrap";
				Log.i(TAG,
					one.getReturnType().getSimpleName() + " flags=" + flags
						+ " count=" + results.size() + "/" + count
						+ " ms=" + (SystemClock.elapsedRealtime() - start));
				return results.isEmpty() ? original : wrap.newInstance(results);
			} catch (Throwable t) {
				Log.w(TAG, stage + " " + t.getClass().getSimpleName());
				return original;
			}
		}
	}
}
