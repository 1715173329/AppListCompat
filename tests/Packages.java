import java.util.List;

// Fictional host API. The test recompiles only this file with a new return type.
public interface Packages {
	ParceledListSlice getInstalledPackages(long flags, int userId);

	class ParceledListSlice {
		private final List<?> items;

		public ParceledListSlice(List<?> items) {
			this.items = items;
		}

		public List<?> getList() {
			return items;
		}
	}

	final class PackageInfoList extends ParceledListSlice {
		public PackageInfoList(List<?> items) {
			super(items);
		}
	}
}
