/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music.links;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

/**
 * Opens the music links that the patch adds to the manifest, and music links shared as text,
 * in YouTube Music. The activity has no layout and closes once the app opens.
 */
public final class OpenMusicLinksActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String link = MusicLinks.findLink(getIntent());
        if (link == null) {
            toast("No Spotify, Apple Music or Deezer link found");
            finish();
            return;
        }

        toast("Searching YouTube Music");
        new Thread(() -> {
            Intent target = null;
            try {
                target = MusicLinks.findInYouTubeMusic(link);
            } catch (Exception ex) {
                // Usually no network connection, nothing to report.
                Log.i(MusicLinks.TAG, "Could not find: " + link, ex);
            }

            Intent finalTarget = target;
            new Handler(Looper.getMainLooper()).post(() -> {
                // Closed during the search, such as with the back button.
                if (isFinishing()) return;
                open(finalTarget, link);
                finish();
            });
        }, "smtgpm-music-links").start();
    }

    private void open(Intent target, String link) {
        if (target != null) {
            target.setPackage(getPackageName());
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            Log.i(MusicLinks.TAG, "Opening " + link + " as " + target.getDataString());
            startActivity(target);
            return;
        }

        // The app of the service or a browser can still open the link. This activity is left
        // out of the chooser so the link does not come back here.
        toast("Not found on YouTube Music");
        Intent chooser = Intent.createChooser(new Intent(Intent.ACTION_VIEW, Uri.parse(link)), null);
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{getComponentName()});
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(chooser);
        } catch (ActivityNotFoundException ex) {
            Log.i(MusicLinks.TAG, "No other app opens: " + link, ex);
        }
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }
}
