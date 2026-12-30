import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

final class PackageQuery {
	interface Original {
		List<?> list(long flags, int userId) throws Throwable;
	}

	// Use the caller's existing proxy and the runtime interface's return type.
	static List<?> list(Class<?> api, Object proxy, Original original, long flags, int userId)
		throws Throwable {
		Method query = api.getMethod("getInstalledPackages", long.class, int.class);
		if (!query.getReturnType().getSimpleName().equals("PackageInfoList")) {
			return original.list(flags, userId);
		}

		Method unpack = query.getReturnType().getMethod("getList");
		try {
			return (List<?>) unpack.invoke(query.invoke(proxy, flags, userId));
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
