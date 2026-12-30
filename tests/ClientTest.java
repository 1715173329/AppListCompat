import java.lang.reflect.Proxy;
import java.util.List;

public final class ClientTest {
	public static void main(String[] args) throws Throwable {
		boolean changed = args[0].equals("new");
		long flags = (1L << 40) | 0x1040;
		int userId = 10;
		List<?> items = List.of("example.one", "example.two");
		int[] calls = {0};
		SecurityException denied = new SecurityException();
		Packages service = (Packages) Proxy.newProxyInstance(Packages.class.getClassLoader(),
			new Class<?>[] {Packages.class}, (proxy, method, params) -> {
				calls[0]++;
				assert (long) params[0] == flags;
				if ((int) params[1] == 11)
					throw denied;
				assert (int) params[1] == userId;
				return method.getReturnType().getConstructor(List.class).newInstance(items);
			});

		try {
			List<?> original = service.getInstalledPackages(flags, userId).getList();
			assert !changed && original == items && calls[0] == 1;
		} catch (NoSuchMethodError e) {
			assert changed && e.getMessage().contains("getInstalledPackages") && calls[0] == 0;
			System.out.println("Old call failed before reaching the proxy");
		}

		calls[0] = 0;
		PackageQuery.Original legacy = (f, u) -> service.getInstalledPackages(f, u).getList();
		assert PackageQuery.list(Packages.class, service, legacy, flags, userId) == items;
		assert calls[0] == 1;
		try {
			PackageQuery.list(Packages.class, service, legacy, flags, 11);
			throw new AssertionError("Missing denial");
		} catch (SecurityException e) {
			assert e == denied && calls[0] == 2;
		}
		System.out.println("Selected query preserved flags, user, list and denial");
	}
}
