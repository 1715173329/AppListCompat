import android.content.pm.IPackageManager;
import java.util.List;

public final class ArtProbe {
	public static void main(String[] args) throws Throwable {
		Object binder = Class.forName("android.os.ServiceManager")
				.getMethod("getService", String.class)
				.invoke(null, "package");
		IPackageManager pm =
			(IPackageManager) Class.forName("android.content.pm.IPackageManager$Stub")
				.getMethod("asInterface", Class.forName("android.os.IBinder"))
				.invoke(null, binder);
		if (pm == null)
			throw new AssertionError("No package service");
		try {
			pm.getInstalledPackages(0x1000L, 0);
			throw new AssertionError("Old descriptor resolved");
		} catch (NoSuchMethodError e) {
			if (!e.getMessage().contains("getInstalledPackages"))
				throw e;
			System.out.println("Old descriptor rejected on ART");
		}
		Class<?> info = Class.forName("android.content.pm.PackageInfo");
		for (long flags : new long[] {0x1000L, 0x1040L}) {
			List<?> items = PackageQuery.list(IPackageManager.class, pm,
				(f, u) -> { throw new AssertionError("Unexpected legacy path"); }, flags, 0);
			if (items.isEmpty())
				throw new AssertionError("Empty list");
			boolean permissions = false;
			boolean signatures = false;
			for (Object item : items) {
				if (!info.isInstance(item))
					throw new AssertionError("Wrong type");
				permissions |= info.getField("requestedPermissions").get(item) != null;
				signatures |= info.getField("signatures").get(item) != null;
			}
			if (!permissions || signatures != ((flags & 0x40) != 0)) {
				throw new AssertionError("Missing or unexpected metadata");
			}
			System.out.println("PackageInfo and metadata OK for flags " + flags);
		}
	}
}
