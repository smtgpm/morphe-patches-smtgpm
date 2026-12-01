/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music;

import android.app.Activity;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Html;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.NoSuchProviderException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;

/**
 * Receives Spotify links (opened directly, or shared as text) and plays the same song or album
 * in YouTube Music.
 * <p>
 * 1. Short links (spotify.link, spotify.app.link) are followed to the open.spotify.com link.
 * 2. The title comes from Spotify's oEmbed endpoint and the artist from the page's og:description.
 * 3. YouTube Music's own search (InnerTube, filtered to songs or albums) gives the top match,
 *    which this app then opens.
 * 4. If the search fails, the app is asked to play "title artist" from search.
 * Nothing is sent anywhere but Spotify and YouTube Music.
 */
public final class SpotifyLinkActivity extends Activity {
    private static final String TAG = "smtgpm-spotify";
    private static final int TIMEOUT_MS = 8000;
    // Short links need a desktop browser: for a mobile one they redirect to an intent:// link.
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";
    // Spotify pages need a mobile browser: a desktop one gets the web player without meta tags.
    private static final String MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36";

    private static final String SEARCH_URL =
            "https://music.youtube.com/youtubei/v1/search?prettyPrint=false";
    private static final String CLIENT_NAME = "WEB_REMIX";
    private static final String CLIENT_VERSION = "1.20241127.01.00";
    // Search filters of the YouTube Music web app.
    private static final String FILTER_SONGS = "EgWKAQIIAWoMEA4QChADEAQQCRAF";
    private static final String FILTER_ALBUMS = "EgWKAQIYAWoMEA4QChADEAQQCRAF";

    /** An open.spotify.com track or album link, with an optional /intl-xx/ prefix. */
    private static final Pattern SPOTIFY_ITEM = Pattern.compile(
            "https?://open\\.spotify\\.com/(?:intl-[a-zA-Z-]+/)?(track|album)/([A-Za-z0-9]{22})");
    /** Any Spotify link, to find one inside shared text. */
    private static final Pattern SPOTIFY_ANY = Pattern.compile(
            "https?://(?:open\\.spotify\\.com|spotify\\.link|spotify\\.app\\.link)/[^\\s\"'<>]+");
    private static final Pattern OG_DESCRIPTION = Pattern.compile(
            "<meta[^>]+property=\"og:description\"[^>]+content=\"([^\"]*)\"");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String link = findLink(getIntent());
        if (link == null) {
            toast("No Spotify link found");
            finish();
            return;
        }

        toast("Finding it on YouTube Music…");
        new Thread(() -> {
            Intent target = resolve(link);
            runOnUiThread(() -> {
                open(target, link);
                finish();
            });
        }, "smtgpm-spotify-resolve").start();
    }

    private static String findLink(Intent intent) {
        if (intent == null) return null;
        String text = Intent.ACTION_SEND.equals(intent.getAction())
                ? intent.getStringExtra(Intent.EXTRA_TEXT)
                : intent.getDataString();
        if (text == null) return null;
        Matcher matcher = SPOTIFY_ANY.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    /** Returns the intent that plays the link in this app, or null to give the link back. */
    private static Intent resolve(String link) {
        try {
            Matcher item = expand(link);
            if (item == null) {
                Log.w(TAG, "Not a Spotify song or album: " + link);
                return null;
            }
            boolean album = item.group(1).equals("album");
            String spotifyUrl = "https://open.spotify.com/" + item.group(1) + "/" + item.group(2);

            String title = readTitle(spotifyUrl);
            if (title == null) return null;
            String artist = readArtist(spotifyUrl);
            String query = artist == null ? title : title + " " + artist;

            String youtubeMusicUrl = search(query, album);
            if (youtubeMusicUrl != null) {
                return new Intent(Intent.ACTION_VIEW, Uri.parse(youtubeMusicUrl));
            }

            Intent search = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
            search.putExtra(SearchManager.QUERY, query);
            return search;
        } catch (Exception e) {
            Log.e(TAG, "Could not resolve " + link, e);
            return null;
        }
    }

    /** Follows short links to an open.spotify.com song or album link. */
    private static Matcher expand(String link) throws IOException {
        Matcher direct = SPOTIFY_ITEM.matcher(link);
        if (direct.find()) return direct;

        String url = link;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection connection = connect(url, DESKTOP_USER_AGENT);
            connection.setInstanceFollowRedirects(false);
            try {
                int code = connection.getResponseCode();
                String location = connection.getHeaderField("Location");
                if (code >= 300 && code < 400 && location != null) {
                    if (!location.startsWith("http") && !location.startsWith("/")) return null;
                    url = new URL(new URL(url), location).toString();
                    Matcher matcher = SPOTIFY_ITEM.matcher(url);
                    if (matcher.find()) return matcher;
                    continue;
                }
                // Some short links answer with a page that redirects in JavaScript.
                Matcher matcher = SPOTIFY_ITEM.matcher(read(connection));
                return matcher.find() ? matcher : null;
            } finally {
                connection.disconnect();
            }
        }
        return null;
    }

    /** The song or album title, from Spotify's oEmbed endpoint. */
    private static String readTitle(String spotifyUrl) {
        try {
            HttpURLConnection connection = connect("https://open.spotify.com/oembed?url="
                    + URLEncoder.encode(spotifyUrl, "UTF-8"), MOBILE_USER_AGENT);
            try {
                String title = new JSONObject(read(connection)).optString("title", "").trim();
                return title.isEmpty() ? null : title;
            } finally {
                connection.disconnect();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read the title", e);
            return null;
        }
    }

    /**
     * The artist, from the page's og:description: "Queen · A Night At The Opera · Song · 1975"
     * for a song, "Queen · album · 1975 · 12 songs" for an album.
     */
    private static String readArtist(String spotifyUrl) {
        try {
            HttpURLConnection connection = connect(spotifyUrl, MOBILE_USER_AGENT);
            try {
                Matcher description = OG_DESCRIPTION.matcher(read(connection));
                if (!description.find()) return null;
                String artist = Html.fromHtml(description.group(1), Html.FROM_HTML_MODE_LEGACY)
                        .toString().split(" · ")[0].trim();
                return artist.isEmpty() ? null : artist;
            } finally {
                connection.disconnect();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read the artist", e);
            return null;
        }
    }

    /** Returns the YouTube Music link of the top song or album result, or null. */
    private static String search(String query, boolean album) {
        try {
            JSONObject client = new JSONObject()
                    .put("clientName", CLIENT_NAME)
                    .put("clientVersion", CLIENT_VERSION)
                    .put("hl", Locale.getDefault().getLanguage());
            JSONObject body = new JSONObject()
                    .put("context", new JSONObject().put("client", client))
                    .put("query", query)
                    .put("params", album ? FILTER_ALBUMS : FILTER_SONGS);

            HttpURLConnection connection = connect(SEARCH_URL, DESKTOP_USER_AGENT);
            try {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Origin", "https://music.youtube.com");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                if (connection.getResponseCode() != 200) {
                    Log.w(TAG, "Search answered " + connection.getResponseCode());
                    return null;
                }

                Object shelf = find(new JSONObject(read(connection)), "musicShelfRenderer");
                JSONArray results = shelf instanceof JSONObject
                        ? ((JSONObject) shelf).optJSONArray("contents") : null;
                if (results == null || results.length() == 0) return null;
                Object top = results.get(0);

                if (album) {
                    Object endpoint = find(top, "watchPlaylistEndpoint");
                    String playlistId = endpoint instanceof JSONObject
                            ? ((JSONObject) endpoint).optString("playlistId", null) : null;
                    return playlistId == null ? null
                            : "https://music.youtube.com/playlist?list=" + playlistId;
                }
                Object data = find(top, "playlistItemData");
                String videoId = data instanceof JSONObject
                        ? ((JSONObject) data).optString("videoId", null) : null;
                return videoId == null ? null : "https://music.youtube.com/watch?v=" + videoId;
            } finally {
                connection.disconnect();
            }
        } catch (Exception e) {
            Log.w(TAG, "Search failed", e);
            return null;
        }
    }

    /** The first value of a key, depth first. */
    private static Object find(Object node, String key) {
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            if (object.has(key)) return object.opt(key);
            JSONArray names = object.names();
            if (names == null) return null;
            for (int i = 0; i < names.length(); i++) {
                Object found = find(object.opt(names.optString(i)), key);
                if (found != null) return found;
            }
        } else if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) {
                Object found = find(array.opt(i), key);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void open(Intent target, String link) {
        if (target != null) {
            target.setPackage(getPackageName());
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            Log.i(TAG, link + " -> " + (target.getData() != null
                    ? target.getDataString() : "search: " + target.getStringExtra(SearchManager.QUERY)));
            try {
                startActivity(target);
                return;
            } catch (ActivityNotFoundException e) {
                Log.e(TAG, "YouTube Music cannot open " + target, e);
            }
        }

        // Nothing found: let the user open the link somewhere else (Spotify, a browser).
        toast("Not found on YouTube Music");
        Intent chooser = Intent.createChooser(new Intent(Intent.ACTION_VIEW, Uri.parse(link)), null);
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{getComponentName()});
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(chooser);
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private static SSLSocketFactory socketFactory;

    /**
     * YouTube Music replaces the default TLS socket factory with one that throws
     * "Blocked unpatched use of SSL stack" until Google Play services sets up its own provider,
     * which never happens without them. The platform provider is used directly instead.
     */
    private static synchronized SSLSocketFactory socketFactory() throws IOException {
        if (socketFactory == null) {
            try {
                SSLContext context;
                try {
                    context = SSLContext.getInstance("TLS", "AndroidOpenSSL");
                } catch (NoSuchProviderException e) {
                    context = SSLContext.getInstance("TLS");
                }
                context.init(null, null, null);
                socketFactory = context.getSocketFactory();
            } catch (GeneralSecurityException e) {
                throw new IOException("No TLS provider", e);
            }
        }
        return socketFactory;
    }

    private static HttpURLConnection connect(String url, String userAgent) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        if (connection instanceof HttpsURLConnection) {
            ((HttpsURLConnection) connection).setSSLSocketFactory(socketFactory());
        }
        connection.setConnectTimeout(TIMEOUT_MS);
        connection.setReadTimeout(TIMEOUT_MS);
        connection.setRequestProperty("User-Agent", userAgent);
        return connection;
    }

    private static String read(HttpURLConnection connection) throws IOException {
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            // Read up to 4 MB: search answers are about 1 MB, the page's meta tags are at the top.
            while ((n = in.read(buffer)) != -1 && out.size() < 4 << 20) {
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }
}
