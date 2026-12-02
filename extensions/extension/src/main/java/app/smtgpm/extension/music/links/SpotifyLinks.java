/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music.links;

import android.text.Html;
import android.util.Log;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.smtgpm.extension.music.links.MusicLinks.Item;
import app.smtgpm.extension.music.links.MusicLinks.ItemType;

/**
 * Spotify links. Short links are followed to the open.spotify.com link. The title comes from the
 * oEmbed endpoint of Spotify and the artist from the description of the Spotify page.
 */
final class SpotifyLinks {

    /** Short links, which lead to an open.spotify.com link. */
    private static final Pattern SHORT_LINK = Pattern.compile(
            "https?://(?:spotify\\.link|spotify\\.app\\.link)/.*");

    /**
     * An open.spotify.com song, album or artist link, with an optional "/intl-fr/" language prefix.
     * Spotify IDs are 22 letters and digits.
     */
    private static final Pattern ITEM_LINK = Pattern.compile(
            "https?://open\\.spotify\\.com/(?:intl-[a-zA-Z-]+/)?(track|album|artist)/([A-Za-z0-9]{22})");

    /** Any open.spotify.com link. */
    private static final Pattern OPEN_SPOTIFY_LINK = Pattern.compile("https?://open\\.spotify\\.com/.*");

    /**
     * "Queen · A Night At The Opera · Song · 1975" for a song,
     * "Queen · album · 1975 · 12 songs" for an album. The artist comes first.
     */
    private static final Pattern PAGE_DESCRIPTION = Pattern.compile(
            "<meta[^>]+property=\"og:description\"[^>]+content=\"([^\"]*)\"");
    private static final String DESCRIPTION_SEPARATOR = " \u00b7 ";

    private static final String OEMBED_URL = "https://open.spotify.com/oembed?url=";

    private SpotifyLinks() {
    }

    /**
     * @return What the link is. Null if it is not a Spotify song, album or artist link.
     */
    static Item read(String link) throws Exception {
        if (!OPEN_SPOTIFY_LINK.matcher(link).matches() && !SHORT_LINK.matcher(link).matches()) return null;

        Matcher match = MusicLinks.followToItem(link, ITEM_LINK, OPEN_SPOTIFY_LINK);
        if (match == null) return null;

        ItemType type = switch (match.group(1)) {
            case "album" -> ItemType.ALBUM;
            case "artist" -> ItemType.ARTIST;
            default -> ItemType.TRACK;
        };
        String spotifyUrl = "https://open.spotify.com/" + match.group(1) + "/" + match.group(2);

        String title = MusicLinks.readJson(OEMBED_URL + URLEncoder.encode(spotifyUrl, StandardCharsets.UTF_8.name()),
                MusicLinks.MOBILE_USER_AGENT).getString("title").trim();
        if (title.isEmpty()) throw new IOException("No title for: " + spotifyUrl);

        // The title of an artist page is already the artist.
        return Item.of(type, title, type == ItemType.ARTIST ? null : readArtist(spotifyUrl));
    }

    /**
     * @return Artist from the page description. Null if the page has none, then the search uses
     *         only the title.
     */
    private static String readArtist(String spotifyUrl) throws IOException {
        HttpURLConnection connection = MusicLinks.openConnection(spotifyUrl, MusicLinks.MOBILE_USER_AGENT);
        Matcher description;
        try {
            description = PAGE_DESCRIPTION.matcher(MusicLinks.readString(connection));
        } finally {
            connection.disconnect();
        }
        if (!description.find()) {
            Log.i(MusicLinks.TAG, "No description on: " + spotifyUrl);
            return null;
        }

        return Html.fromHtml(description.group(1), Html.FROM_HTML_MODE_LEGACY).toString()
                .split(DESCRIPTION_SEPARATOR)[0].trim();
    }
}
