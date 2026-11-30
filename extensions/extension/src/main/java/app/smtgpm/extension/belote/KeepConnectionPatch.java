/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.belote;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Called from com.unity3d.player.UnityPlayer.onPause/onResume ("Keep the game connection" patch).
 *
 * Android pauses the Unity engine as soon as another app comes to the front, and freezes the
 * whole process a few seconds later. The game then sends nothing, the server drops the table
 * connection and the game kicks the player when it comes back. Instead, the engine keeps running
 * for a while in the background (as Unity already does in multi-window mode), with a foreground
 * service so that Android does not freeze it, and is only paused if the player stays away longer.
 */
@SuppressWarnings("unused")
public final class KeepConnectionPatch {
    private static final String TAG = "KeepConnection";

    /** How long the game keeps running in the background before Unity pauses it as usual. */
    private static final long GRACE_MILLIS = 5 * 60 * 1000L;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());

    /** Pause scheduled for the end of the grace period, or null. */
    private static Runnable pendingPause;

    /** True while the engine runs in the background because its pause was deferred. */
    private static boolean deferred;

    /** Application context, for the foreground service. */
    private static Context context;

    private KeepConnectionPatch() {
    }

    /**
     * Start of UnityPlayer.onPause.
     *
     * @return true to skip the pause (deferred), false to let Unity pause now.
     */
    public static boolean deferPause(final Object player, Activity activity) {
        if (activity == null || activity.isFinishing()) return false;
        context = activity.getApplicationContext();
        cancelPendingPause();
        pendingPause = new Runnable() {
            @Override
            public void run() {
                pendingPause = null;
                deferred = false;
                KeepConnectionService.stop(context);
                Log.i(TAG, "Still in the background: pausing the game");
                try {
                    player.getClass().getMethod("pause").invoke(player);
                } catch (Exception e) {
                    Log.e(TAG, "Cannot pause the game", e);
                }
            }
        };
        deferred = true;
        HANDLER.postDelayed(pendingPause, GRACE_MILLIS);
        KeepConnectionService.start(context);
        Log.i(TAG, "In the background: the game keeps running for " + GRACE_MILLIS / 1000 + " s");
        return true;
    }

    /**
     * Start of UnityPlayer.onResume.
     *
     * @return true to skip the resume, because the engine was never paused.
     */
    public static boolean skipResume() {
        cancelPendingPause();
        if (context != null) KeepConnectionService.stop(context);
        boolean wasRunning = deferred;
        deferred = false;
        return wasRunning;
    }

    private static void cancelPendingPause() {
        if (pendingPause != null) {
            HANDLER.removeCallbacks(pendingPause);
            pendingPause = null;
        }
    }
}
