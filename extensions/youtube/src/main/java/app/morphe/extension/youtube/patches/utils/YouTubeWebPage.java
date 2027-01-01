/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/4080
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 *
 * Niconico-style live/replay comments implementation is adapted from
 * https://github.com/david419kr/niconico-yt-morphe-patches (GPLv3)
 * Feature design is based on david419kr/niconico-yt (MIT License)
 */

package app.morphe.extension.youtube.patches.utils;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

import app.morphe.extension.shared.Logger;

/** Embedded JSON shared by the live chat and comment readers. */
public final class YouTubeWebPage {
    private YouTubeWebPage() {
    }

    /**
     * The watch page sets ytInitialData in a script, or puts it in a JSON script element.
     */
    public static final String[] INITIAL_DATA_MARKERS = {
            "var ytInitialData =",
            "ytInitialData =",
            "window[\"ytInitialData\"] =",
            "id=\"yt-initial-data\""
    };

    public static JSONObject parseYoutubeConfig(String html) throws JSONException {
        JSONObject result = new JSONObject();
        int searchIndex = 0;
        while (searchIndex < html.length()) {
            int markerIndex = html.indexOf("ytcfg.set(", searchIndex);
            if (markerIndex < 0) {
                break;
            }
            JSONObject value = parseObjectAt(html, markerIndex + "ytcfg.set(".length());
            if (value != null) {
                Iterator<String> keys = value.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    result.put(key, value.opt(key));
                }
            }
            searchIndex = markerIndex + "ytcfg.set(".length();
        }
        return result;
    }

    @Nullable
    public static JSONObject parseMarkedObject(String text, String... markers) {
        for (String marker : markers) {
            int markerIndex = text.indexOf(marker);
            if (markerIndex >= 0) {
                JSONObject value = parseObjectAt(text, markerIndex + marker.length());
                if (value != null) {
                    return value;
                }
            }
        }
        return null;
    }

    @Nullable
    private static JSONObject parseObjectAt(String text, int startIndex) {
        int start = text.indexOf('{', startIndex);
        if (start < 0) {
            return null;
        }

        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int index = start; index < text.length(); index++) {
            char value = text.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (value == '\\') {
                    escaped = true;
                } else if (value == '"') {
                    inString = false;
                }
                continue;
            }

            if (value == '"') {
                inString = true;
            } else if (value == '{') {
                depth++;
            } else if (value == '}') {
                depth--;
                if (depth == 0) {
                    try {
                        return new JSONObject(text.substring(start, index + 1));
                    } catch (JSONException ex) {
                        Logger.printInfo(() -> "Could not parse embedded JSON", ex);
                        return null;
                    }
                }
            }
        }
        return null;
    }
}
