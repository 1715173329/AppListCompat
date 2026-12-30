package in.imouto.applistcompat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import java.util.ArrayList;
import java.util.Map;

public final class Names extends ContentProvider {
	static final String AUTHORITY = "in.imouto.applistcompat.names";
	private static final byte[] CERT =
		android.util.Base64.decode("JotVkOho+wi65+CsQTVkzR/4j1zP90r529DckY4w2zA=", 0);
	static final String SI = "moe.shizuku.redirectstorage";
	static final Uri URI = Uri.parse("content://" + AUTHORITY);

	private long retryAfter;

	public static final class Setup extends Activity {
		@Override
		protected void onCreate(Bundle state) {
			super.onCreate(state);

			AlertDialog.Builder dialog = new AlertDialog.Builder(this)
				.setTitle("AppListCompat")
				.setOnDismissListener(d -> finish());

			if (getPackageManager().hasSigningCertificate(
					SI, CERT, PackageManager.CERT_INPUT_SHA256)) {
				dialog
					.setMessage("Allow Storage Isolation to read package names for the primary and "
						+ "unlocked secondary users? "
						+ "Use Sui or root if granted, otherwise use visible packages. You can "
						+ "revoke access here.")
					.setPositiveButton("Allow",
						(d, which)
							-> grantUriPermission(SI, URI,
								Intent.FLAG_GRANT_READ_URI_PERMISSION
									| Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION));
			} else {
				dialog.setMessage(
					"Storage Isolation is unavailable or its signature could not be verified.");
			}

			if (SuiPackages.needsPermission(getPackageName())) {
				dialog.setNegativeButton(
					"Authorize Sui", (d, which) -> SuiPackages.requestPermission());
			} else {
				dialog.setNegativeButton("Cancel", null);
			}

			dialog
				.setNeutralButton("Revoke",
					(d, which) -> revokeUriPermission(URI, Intent.FLAG_GRANT_READ_URI_PERMISSION))
				.show();
		}
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	@Override
	public Bundle call(String method, String arg, Bundle extras) {
		PackageManager pm = getContext().getPackageManager();

		// A client can retain a provider handle after its grant is revoked.
		if (!SI.equals(getCallingPackage())
			|| getContext().checkCallingUriPermission(URI, Intent.FLAG_GRANT_READ_URI_PERMISSION)
				!= PackageManager.PERMISSION_GRANTED
			|| !pm.hasSigningCertificate(SI, CERT, PackageManager.CERT_INPUT_SHA256)) {
			throw new SecurityException();
		}
		if (!"list".equals(method))
			throw new IllegalArgumentException();

		boolean uninstalled = "uninstalled".equals(arg);

		long start = SystemClock.elapsedRealtime();
		int target = extras == null ? 0 : extras.getInt("user", 0);
		if (target < -1)
			throw new IllegalArgumentException();

		Map<Integer, ArrayList<String>> groups =
			SuiPackages.query(getContext().getPackageName(), uninstalled, target);
		String source = "sui";
		if (groups == null) {
			source = "root";
			groups = tryRoot(uninstalled, target);
		}
		if (groups == null) {
			source = "app";
			// An ordinary query cannot stand in for a different user's packages.
			if (target > 0)
				return Bundle.EMPTY;
			int flags = uninstalled ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0;
			ArrayList<String> names = new ArrayList<>();
			for (android.content.pm.PackageInfo pkg : pm.getInstalledPackages(flags))
				names.add(pkg.packageName);
			groups = java.util.Collections.singletonMap(0, names);
		}

		Bundle result = new Bundle();
		int count = 0;
		for (Map.Entry<Integer, ArrayList<String>> group : groups.entrySet()) {
			result.putStringArrayList(group.getKey().toString(), group.getValue());
			count += group.getValue().size();
		}

		Log.i("AppListCompat.SI",
			"Names source=" + source + " users=" + groups.size() + " count=" + count
				+ " ms=" + (SystemClock.elapsedRealtime() - start));
		return result;
	}

	// Avoid repeated su prompts on every refresh after a denial.
	private synchronized Map<Integer, ArrayList<String>> tryRoot(boolean uninstalled, int target) {
		if (SystemClock.elapsedRealtime() < retryAfter)
			return null;
		Map<Integer, ArrayList<String>> names = RootPackages.query(uninstalled, target);
		if (names == null)
			retryAfter = SystemClock.elapsedRealtime() + 30000;
		return names;
	}

	@Override
	public int delete(Uri uri, String where, String[] args) {
		return 0;
	}

	@Override
	public String getType(Uri uri) {
		return null;
	}

	@Override
	public Uri insert(Uri uri, ContentValues values) {
		return null;
	}

	@Override
	public Cursor query(Uri uri, String[] cols, String where, String[] args, String order) {
		return null;
	}

	@Override
	public int update(Uri uri, ContentValues values, String where, String[] args) {
		return 0;
	}
}
