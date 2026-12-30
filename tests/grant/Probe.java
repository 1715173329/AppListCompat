package in.imouto.applistcompat.granttest;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

public final class Probe extends Instrumentation {
	private String action;

	@Override
	public void onCreate(Bundle args) {
		action = args.getString("action");
		start();
	}

	@Override
	public void onStart() {
		Bundle result = new Bundle();
		try {
			String target = getTargetContext().getPackageName();
			Activity activity = startActivitySync(new Intent()
					.setClassName(target, target + ".Names$Setup")
					.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
			waitForIdleSync();
			runOnMainSync(() -> {
				for (View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
					if (root.getRootView() == activity.getWindow().getDecorView())
						continue;
					int id = "Allow".equals(action) ? android.R.id.button1 : android.R.id.button3;
					Button button = root.findViewById(id);
					if (button != null && action.equals(button.getText().toString())) {
						button.performClick();
						result.putString("clicked", action);
						return;
					}
				}
			});
			waitForIdleSync();
			// Instrumentation teardown stops the provider, dropping temporary grants.
			// Wait for SI to persist its read grant before ending the Allow test.
			if ("Allow".equals(action) && result.containsKey("clicked")) {
				long end = android.os.SystemClock.elapsedRealtime() + 15000;
				while (getTargetContext()
						.getContentResolver()
						.getOutgoingPersistedUriPermissions()
						.stream()
						.noneMatch(g
							-> g.isReadPermission()
								&& (target + ".names").equals(g.getUri().getAuthority()))) {
					if (android.os.SystemClock.elapsedRealtime() >= end)
						throw new AssertionError();
					android.os.SystemClock.sleep(100);
				}
			}
			finish(result.containsKey("clicked") ? -1 : 0, result);
		} catch (Throwable error) {
			result.putString("error", error.getClass().getName());
			finish(0, result);
		}
	}
}
