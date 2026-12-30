package android.content.pm;

// Compile-only descriptor for the old client. Exclude both types from the dex.
public interface IPackageManager {
	ParceledListSlice getInstalledPackages(long flags, int userId);
}

class ParceledListSlice {}
