/*
 * Copyright 2026 smtgpm.
 * https://github.com/smtgpm/morphe-patches-smtgpm
 *
 * See the included NOTICE file for GPLv3 Section 7 terms.
 */

package app.smtgpm.extension.music.links;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.smtgpm.extension.music.links.MusicLinks.Item;
import app.smtgpm.extension.music.links.MusicLinks.ItemType;

/**
 * Apple Music links. The title and artist come from the public iTunes lookup endpoint.
 */
final class AppleMusicLinks {

    /**
     * A song, album or artist link, such as music.apple.com/fr/song/bohemian-rhapsody/6781024437.
     * The name in the path is optional. A song of an album is the album link with the song ID in
     * the "i" parameter: music.apple.com/fr/album/a-night-at-the-opera/6781024026?i=6781024437
     */
    private static final Pattern ITEM_LINK = Pattern.compile(
            "https?://(?:geo\\.)?music\\.apple\\.com/([a-z]{2})/(song|album|artist)/(?:[^/?#]+/)?(\\d+)"
                    + "(?:\\?(?:[^#]*&)?i=(\\d+))?");

    /** Group of the country in {@link #ITEM_LINK}. The lookup only finds items sold in it. */
    private static final int COUNTRY_GROUP = 1;
    private static final int TYPE_GROUP = 2;
    private static final int ID_GROUP = 3;
    private static final int SONG_OF_ALBUM_ID_GROUP = 4;

    private static final String LOOKUP_URL = "https://itunes.apple.com/lookup?id=";

    private AppleMusicLinks() {
    }

    /**
     * @return What the link is. Null if it is not an Apple Music song, album or artist link.
     */
    static Item read(String link) throws Exception {
        Matcher match = ITEM_LINK.matcher(link);
        if (!match.lookingAt()) return null;

        String songOfAlbumId = match.group(SONG_OF_ALBUM_ID_GROUP);
        ItemType type;
        String id;
        if (songOfAlbumId != null) {
            type = ItemType.TRACK;
            id = songOfAlbumId;
        } else {
            type = switch (match.group(TYPE_GROUP)) {
                case "album" -> ItemType.ALBUM;
                case "artist" -> ItemType.ARTIST;
                default -> ItemType.TRACK;
            };
            id = match.group(ID_GROUP);
        }

        JSONArray results = MusicLinks.readJson(LOOKUP_URL + id + "&country=" + match.group(COUNTRY_GROUP),
                MusicLinks.DESKTOP_USER_AGENT).getJSONArray("results");
        if (results.length() == 0) throw new IOException("Nothing found for: " + link);
        JSONObject result = results.getJSONObject(0);

        String artist = result.optString("artistName");
        String title = switch (type) {
            case ALBUM -> result.optString("collectionName");
            case ARTIST -> artist;
            default -> result.optString("trackName");
        };
        if (title.isEmpty()) throw new IOException("No title for: " + link);
        return Item.of(type, title, artist);
    }
}
