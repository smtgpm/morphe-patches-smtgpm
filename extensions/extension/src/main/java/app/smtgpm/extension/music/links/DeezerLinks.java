/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music.links;

import org.json.JSONObject;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.smtgpm.extension.music.links.MusicLinks.Item;
import app.smtgpm.extension.music.links.MusicLinks.ItemType;

/**
 * Deezer links. Short links are followed to the deezer.com link. The title and artist come from
 * the public Deezer API.
 */
final class DeezerLinks {

    /** Short links, which lead to a deezer.com link. */
    private static final Pattern SHORT_LINK = Pattern.compile("https?://link\\.deezer\\.com/.*");

    /** A song, album or artist link, with an optional "/fr/" language prefix. */
    private static final Pattern ITEM_LINK = Pattern.compile(
            "https?://(?:www\\.)?deezer\\.com/(?:[a-z]{2}(?:-[a-z]{2})?/)?(track|album|artist)/(\\d+)");

    /** Any deezer.com link. */
    private static final Pattern DEEZER_LINK = Pattern.compile("https?://(?:www\\.)?deezer\\.com/.*");

    /** Same types as the link: track, album and artist. */
    private static final String API_URL = "https://api.deezer.com/";

    private DeezerLinks() {
    }

    /**
     * @return What the link is. Null if it is not a Deezer song, album or artist link.
     */
    static Item read(String link) throws Exception {
        if (!DEEZER_LINK.matcher(link).matches() && !SHORT_LINK.matcher(link).matches()) return null;

        Matcher match = MusicLinks.followToItem(link, ITEM_LINK, DEEZER_LINK);
        if (match == null) return null;

        ItemType type = switch (match.group(1)) {
            case "album" -> ItemType.ALBUM;
            case "artist" -> ItemType.ARTIST;
            default -> ItemType.TRACK;
        };

        // Errors are also answered with status 200, as {"error": {...}}.
        JSONObject result = MusicLinks.readJson(API_URL + match.group(1) + "/" + match.group(2),
                MusicLinks.DESKTOP_USER_AGENT);
        String title = result.optString(type == ItemType.ARTIST ? "name" : "title");
        if (title.isEmpty()) throw new IOException("No title for: " + link + " " + result.optJSONObject("error"));

        JSONObject artist = result.optJSONObject("artist");
        return Item.of(type, title, artist == null ? null : artist.optString("name"));
    }
}
