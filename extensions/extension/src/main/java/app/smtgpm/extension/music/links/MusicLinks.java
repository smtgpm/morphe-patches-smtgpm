/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music.links;

import android.app.SearchManager;
import android.content.Intent;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the YouTube Music song, album or artist of a Spotify, Apple Music or Deezer link.
 * <p>
 * Each service class reads what a link is (its type, title and artist). The title and artist
 * are then searched on YouTube Music, and the top result is the match.
 */
final class MusicLinks {

    static final String TAG = "smtgpm-music-links";

    /** Any link of a supported service, to find one in shared text. */
    private static final Pattern ANY_LINK = Pattern.compile(
            "https?://(?:open\\.spotify\\.com|spotify\\.link|spotify\\.app\\.link"
                    + "|(?:geo\\.)?music\\.apple\\.com|(?:www\\.)?deezer\\.com|link\\.deezer\\.com)"
                    + "/[^\\s\"'<>]+");

    /**
     * Short links need a desktop browser, for a mobile one they redirect to an intent:// link.
     */
    static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36";

    /**
     * Spotify pages need a mobile browser, a desktop one gets the web player without the description.
     */
    static final String MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36";

    private static final int MAX_REDIRECTS = 5;
    private static final int CONNECT_TIMEOUT_MILLISECONDS = 5_000;
    private static final int READ_TIMEOUT_MILLISECONDS = 8_000;
    /** Responses are read up to this size. Search results are about 100 KB. */
    private static final int MAX_RESPONSE_BYTES = 4 << 20;

    private static final String SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false";
    private static final String WEB_REMIX_CLIENT_NAME = "WEB_REMIX";
    private static final String WEB_REMIX_CLIENT_VERSION_MAJOR = "1";
    private static final String WEB_REMIX_CLIENT_VERSION = "1.20260914.01.00";
    private static final long DAY_MILLISECONDS = 86_400_000L;

    /**
     * Type of a link, and how to find it in YouTube Music.
     * The search filters are the base64 protobuf params of the YouTube Music website filter chips.
     */
    enum ItemType {
        TRACK("EgWKAQIIAWoKEAkQBRAKEAMQBA==", "playlistItemData", "videoId",
                "https://music.youtube.com/watch?v="),
        ALBUM("EgWKAQIYAWoKEAkQAxAEEAkQBQ==", "watchPlaylistEndpoint", "playlistId",
                "https://music.youtube.com/playlist?list="),
        ARTIST("EgWKAQIgAWoKEAkQAxAEEAkQBQ==", "browseEndpoint", "browseId",
                "https://music.youtube.com/channel/");

        /** Search filter of the YouTube Music tab with this type. */
        final String searchFilter;
        /** Object of a search result row that has the ID. */
        final String renderer;
        final String idKey;
        final String youTubeMusicUrl;

        ItemType(String searchFilter, String renderer, String idKey, String youTubeMusicUrl) {
            this.searchFilter = searchFilter;
            this.renderer = renderer;
            this.idKey = idKey;
            this.youTubeMusicUrl = youTubeMusicUrl;
        }
    }

    /**
     * What a link is: its type, and the text to search for it in YouTube Music.
     */
    record Item(ItemType type, String query) {
        /** An artist is searched by name only, the others by title and artist. */
        static Item of(ItemType type, String title, String artist) {
            return new Item(type, type == ItemType.ARTIST || artist == null || artist.isEmpty()
                    ? title
                    : title + " " + artist);
        }
    }

    private MusicLinks() {
    }

    /**
     * @return The music link of an intent that opens one or shares text with one.
     */
    static String findLink(Intent intent) {
        if (intent == null) return null;

        // Shared text can be styled text instead of a String.
        CharSequence text = Intent.ACTION_SEND.equals(intent.getAction())
                ? intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                : intent.getDataString();
        if (text == null) return null;

        Matcher matcher = ANY_LINK.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    /**
     * @return Intent that opens the matching song, album or artist in YouTube Music, or that plays
     *         the top search result if the search finds nothing. Null if the link is not a song,
     *         an album or an artist.
     */
    static Intent findInYouTubeMusic(String link) throws Exception {
        Item item = SpotifyLinks.read(link);
        if (item == null) item = AppleMusicLinks.read(link);
        if (item == null) item = DeezerLinks.read(link);
        if (item == null) return null;

        String youTubeMusicUrl = search(item);
        if (youTubeMusicUrl != null) {
            return new Intent(Intent.ACTION_VIEW, Uri.parse(youTubeMusicUrl));
        }

        // The app plays the top result of its own search.
        Intent playFromSearch = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
        playFromSearch.putExtra(SearchManager.QUERY, item.query());
        return playFromSearch;
    }

    /**
     * @return YouTube Music link of the top result, or null if there is none.
     */
    private static String search(Item item) {
        try {
            JSONObject results = requestWebRemix(new JSONObject()
                    .put("query", item.query())
                    .put("params", item.type().searchFilter));
            List<JSONObject> rows = new ArrayList<>();
            collectRenderers(results, "musicResponsiveListItemRenderer", rows);
            if (rows.isEmpty()) return null;

            List<JSONObject> found = new ArrayList<>();
            collectRenderers(rows.get(0), item.type().renderer, found);
            String id = found.isEmpty() ? "" : found.get(0).optString(item.type().idKey);
            return id.isEmpty() ? null : item.type().youTubeMusicUrl + id;
        } catch (Exception ex) {
            Log.i(TAG, "Search failed: " + item.query(), ex);
            return null;
        }
    }

    /**
     * Follows the redirects of a short link.
     *
     * @param item Pattern of a song, album or artist link of the service.
     * @param site Pattern of any page of the service. Such a page that is not an item, such as a
     *             playlist, is not loaded, as the tracks listed on it are not what the link is for.
     * @return Match of {@code item}, or null if the link leads elsewhere.
     */
    static Matcher followToItem(String link, Pattern item, Pattern site) throws IOException {
        String url = link;
        // The first pass checks the link itself, each later pass a redirect target.
        for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
            Matcher matcher = item.matcher(url);
            if (matcher.find()) return matcher;
            if (site.matcher(url).matches()) return null;

            HttpURLConnection connection = openConnection(url, DESKTOP_USER_AGENT);
            try {
                connection.setInstanceFollowRedirects(false);
                final int status = connection.getResponseCode();
                String location = connection.getHeaderField("Location");
                if (status < HttpURLConnection.HTTP_MULT_CHOICE || status >= HttpURLConnection.HTTP_BAD_REQUEST
                        || location == null) {
                    // Some short links answer with a page that redirects with JavaScript.
                    matcher = item.matcher(readString(connection));
                    return matcher.find() ? matcher : null;
                }
                url = new URL(new URL(url), location).toString();
            } finally {
                connection.disconnect();
            }
        }
        return null;
    }

    /**
     * @return Client version from yesterday, old ones can get refused at any time.
     */
    private static String currentWebClientVersion() {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return WEB_REMIX_CLIENT_VERSION_MAJOR + "."
                + format.format(new Date(System.currentTimeMillis() - DAY_MILLISECONDS)) + ".01.00";
    }

    private static JSONObject requestWebRemix(JSONObject body) throws Exception {
        String country = Locale.getDefault().getCountry();
        int status = 0;
        // Fixed version is for devices with a wrong date, those get rejected.
        for (String version : new String[]{currentWebClientVersion(), WEB_REMIX_CLIENT_VERSION}) {
            byte[] payload = body
                    .put("context", new JSONObject()
                            .put("client", new JSONObject()
                                    .put("clientName", WEB_REMIX_CLIENT_NAME)
                                    .put("clientVersion", version)
                                    .put("hl", "en")
                                    .put("gl", country.isEmpty() ? "US" : country)))
                    .toString()
                    .getBytes(StandardCharsets.UTF_8);

            HttpURLConnection connection = openConnection(SEARCH_URL, "Mozilla/5.0");
            try {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(payload);
                }

                status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK) return new JSONObject(readString(connection));
                if (status != HttpURLConnection.HTTP_BAD_REQUEST) break;
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Request failed with status: " + status);
    }

    /**
     * Adds every object named {@code name} in a response to {@code out}, depth first.
     */
    private static void collectRenderers(Object node, String name, List<JSONObject> out) {
        if (node instanceof JSONObject object) {
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Object value = object.opt(key);
                if (name.equals(key) && value instanceof JSONObject renderer) out.add(renderer);
                collectRenderers(value, name, out);
            }
        } else if (node instanceof JSONArray array) {
            for (int i = 0; i < array.length(); i++) {
                collectRenderers(array.opt(i), name, out);
            }
        }
    }

    static HttpURLConnection openConnection(String url, String userAgent) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLISECONDS);
        connection.setReadTimeout(READ_TIMEOUT_MILLISECONDS);
        connection.setRequestProperty("User-Agent", userAgent);
        return connection;
    }

    /**
     * @return JSON object at {@code url}.
     */
    static JSONObject readJson(String url, String userAgent) throws Exception {
        HttpURLConnection connection = openConnection(url, userAgent);
        try {
            return new JSONObject(readString(connection));
        } finally {
            connection.disconnect();
        }
    }

    static String readString(HttpURLConnection connection) throws IOException {
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1 && output.size() < MAX_RESPONSE_BYTES) {
                output.write(buffer, 0, read);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
