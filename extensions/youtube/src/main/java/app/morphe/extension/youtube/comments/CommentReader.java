/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import app.morphe.extension.shared.requests.Requester;
import app.morphe.extension.youtube.comments.CommentPage.Comment;
import app.morphe.extension.youtube.comments.CommentPage.Order;
import app.morphe.extension.youtube.patches.utils.YouTubeWebPage;

/**
 * Reads public comments only after a sort is tapped. The Android client does not have continuations
 * for these orders. Keep the web continuations separate from the signed-in native section list.
 */
final class CommentReader {
    private static final String ORIGIN = "https://www.youtube.com";
    private static final int TIMEOUT_MS = 15_000;
    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36";

    private final String id;
    private final boolean post;
    private final Order order;
    private final LinkedHashMap<String, Comment> loaded = new LinkedHashMap<>();
    private final Set<String> seen = new HashSet<>();
    private JSONObject context;
    @Nullable
    private String next;
    @Nullable
    private String newest;
    volatile boolean cancelled;

    CommentReader(String id, boolean post, Order order) {
        this.id = id;
        this.post = post;
        this.order = order;
    }

    List<Comment> results() {
        return CommentPage.sorted(loaded, order);
    }

    boolean hasMore() {
        return next != null;
    }

    void loadPage() throws IOException, JSONException {
        if (loaded.isEmpty()) {
            String html = request(ORIGIN + (post ? "/post/" : "/watch?v=") + id + (post ? "?" : "&") + "hl=en", null);
            JSONObject data = YouTubeWebPage.parseMarkedObject(html, YouTubeWebPage.INITIAL_DATA_MARKERS);
            String first = data == null ? null : CommentPage.firstToken(data, post);
            if (first == null) throw new IOException("No public comments section");

            context = YouTubeWebPage.parseYoutubeConfig(html).getJSONObject("INNERTUBE_CONTEXT");
            context.getJSONObject("client").put("hl", "en");
            CommentPage page = fetch(first);
            if (order == Order.POPULAR) {
                // Seed with Top for early results, then use Newest to include threads omitted by Top.
                append(page);
                newest = page.newest();
                if (next == null) switchToNewest();
                return;
            }
            next = page.newest();
            if (next == null) throw new IOException("No Newest order");
        }
        if (next != null) {
            append(fetch(next));
            // Include two Top pages before scanning Newest. The maps de-duplicate the overlap.
            if (newest != null) switchToNewest();
        }
    }

    private void switchToNewest() {
        next = newest;
        newest = null;
    }

    private void append(CommentPage page) throws IOException {
        if (page.comments().isEmpty() && loaded.isEmpty()) throw new IOException("No public comments");
        for (Comment comment : page.comments()) {
            loaded.putIfAbsent(comment.id(), comment);
        }
        next = page.next() != null && seen.add(page.next()) ? page.next() : null;
    }

    private CommentPage fetch(String token) throws IOException, JSONException {
        JSONObject body = new JSONObject().put("context", context).put("continuation", token);
        String json = request(ORIGIN + "/youtubei/v1/" + (post ? "browse" : "next") + "?prettyPrint=false", body);
        JSONObject response = new JSONObject(json);
        if (!response.has("onResponseReceivedEndpoints")) throw new IOException("Missing comments response");
        return CommentPage.parse(response);
    }

    private String request(String url, @Nullable JSONObject body) throws IOException, JSONException {
        if (cancelled) throw new IOException("Comments closed");
        HttpURLConnection connection = Requester.openConnection(url);
        try {
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            if (body != null) {
                JSONObject client = context.getJSONObject("client");
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Origin", ORIGIN);
                connection.setRequestProperty("X-Youtube-Client-Name", "1");
                connection.setRequestProperty("X-Youtube-Client-Version", client.getString("clientVersion"));
                connection.setRequestProperty("X-Goog-Visitor-Id", client.optString("visitorData"));
                Requester.writeBody(connection, body.toString().getBytes(StandardCharsets.UTF_8));
            }
            return Requester.parseString(connection);
        } finally {
            connection.disconnect();
        }
    }
}
