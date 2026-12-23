package dev.aperture.ui;

import android.annotation.TargetApi;
import android.app.Activity;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** Keeps the newer Android back API isolated from older devices. */
@TargetApi(33)
public final class BackApi33 {
    private BackApi33() {}

    public static Object register(Activity activity, final Runnable action) {
        OnBackInvokedCallback callback = new OnBackInvokedCallback() {
            public void onBackInvoked() { action.run(); }
        };
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        return callback;
    }

    public static void unregister(Activity activity, Object callback) {
        activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                (OnBackInvokedCallback) callback);
    }
}
