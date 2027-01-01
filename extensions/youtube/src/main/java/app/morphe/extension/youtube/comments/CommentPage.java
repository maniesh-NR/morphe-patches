/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import static app.morphe.extension.shared.utils.JsonUtils.findArray;
import static app.morphe.extension.shared.utils.JsonUtils.findObject;
import static app.morphe.extension.shared.utils.JsonUtils.findString;
import static app.morphe.extension.shared.utils.JsonUtils.objects;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only top-level threads. Reply lists have their own continuations nested inside a thread. */
record CommentPage(List<Comment> comments, @Nullable String next, @Nullable String newest) {
    enum Order { TOP, NEWEST, POPULAR, OLDEST }

    record Comment(String id, String author, String text, String published, String likes, boolean pinned) {
    }

    private static final Pattern COUNT = Pattern.compile("([0-9][0-9,]*(?:[.][0-9]+)?)\\s*([KMB]?)");
    private static final Pattern AGE = Pattern.compile("(\\d+) (second|minute|hour|day|week|month|year)");

    // The web client requests English. Use the full accessibility count when available.
    static long count(String text) {
        Matcher matcher = COUNT.matcher(text);
        if (!matcher.find()) return 0;
        final long scale = switch (matcher.group(2)) {
            case "K" -> 1_000;
            case "M" -> 1_000_000;
            case "B" -> 1_000_000_000;
            default -> 1;
        };
        return Math.round(Double.parseDouble(matcher.group(1).replace(",", "")) * scale);
    }

    private static long age(Comment comment) {
        Matcher matcher = AGE.matcher(comment.published);
        if (!matcher.find()) return 0;
        return Long.parseLong(matcher.group(1)) * switch (matcher.group(2)) {
            case "minute" -> 60L;
            case "hour" -> 3600L;
            case "day" -> 86400L;
            case "week" -> 604800L;
            case "month" -> 2629800L;
            case "year" -> 31557600L;
            default -> 1L;
        };
    }

    static List<Comment> sorted(LinkedHashMap<String, Comment> loaded, Order order) {
        List<Comment> result = new ArrayList<>(loaded.values());
        if (order == Order.POPULAR) {
            result.sort(Comparator.comparingLong((Comment c) -> count(c.likes)).reversed());
        } else if (order == Order.OLDEST) {
            // Reverse the server's Newest order across pages, even for comments with identical
            // displayed ages. Only a pinned thread is out of sequence and needs its displayed age.
            Collections.reverse(result);
            for (int i = result.size() - 1; i >= 0; i--) {
                Comment pinned = result.get(i);
                if (!pinned.pinned) continue;
                final long age = age(pinned);
                int position = i;
                while (position > 0 && age(result.get(position - 1)) < age) position--;
                result.add(position, result.remove(i));
                break;
            }
        }
        return result;
    }

    @Nullable
    static String firstToken(JSONObject data, boolean post) {
        if (!post) {
            return sectionToken(findArray(data, "contents", "twoColumnWatchNextResults",
                    "results", "results", "contents"));
        }
        for (JSONObject tab : objects(findArray(data, "contents", "twoColumnBrowseResultsRenderer", "tabs"))) {
            String token = sectionToken(findArray(tab, "tabRenderer", "content", "sectionListRenderer", "contents"));
            if (token != null) return token;
        }
        return null;
    }

    @Nullable
    private static String sectionToken(@Nullable JSONArray contents) {
        for (JSONObject item : objects(contents)) {
            JSONObject section = item.optJSONObject("itemSectionRenderer");
            if (section != null && "comment-item-section".equals(section.optString("sectionIdentifier"))) {
                for (JSONObject child : objects(section.optJSONArray("contents"))) {
                    String token = token(child);
                    if (token != null) return token;
                }
            }
        }
        return null;
    }

    @Nullable
    private static String token(JSONObject item) {
        return findString(item, "continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token");
    }

    static CommentPage parse(JSONObject response) {
        Map<String, JSONObject> entities = new HashMap<>();
        for (JSONObject mutation : objects(findArray(response, "frameworkUpdates", "entityBatchUpdate", "mutations"))) {
            JSONObject entity = findObject(mutation, "payload", "commentEntityPayload");
            String id = findString(entity, "properties", "commentId");
            if (id != null && entity.optJSONObject("properties").optInt("replyLevel") == 0) {
                entities.put(id, entity);
            }
        }

        List<Comment> comments = new ArrayList<>();
        String next = null;
        String newest = null;
        for (JSONObject endpoint : objects(response.optJSONArray("onResponseReceivedEndpoints"))) {
            JSONArray items = findArray(endpoint, "reloadContinuationItemsCommand", "continuationItems");
            if (items == null) items = findArray(endpoint, "appendContinuationItemsAction", "continuationItems");
            for (JSONObject item : objects(items)) {
                JSONArray sorts = findArray(item, "commentsHeaderRenderer", "sortMenu",
                        "sortFilterSubMenuRenderer", "subMenuItems");
                newest = sorts == null ? newest : findString(sorts.optJSONObject(1),
                        "serviceEndpoint", "continuationCommand", "token");
                if (item.has("continuationItemRenderer")) next = token(item);
                JSONObject thread = findObject(item, "commentThreadRenderer", "commentViewModel", "commentViewModel");
                if (thread == null) continue;
                String id = thread.optString("commentId");
                JSONObject entity = entities.get(id);
                if (entity == null) continue;
                String likes = findString(entity, "toolbar", "likeCountA11y");
                if (likes == null) likes = findString(entity, "toolbar", "likeCountNotliked");
                String text = findString(entity, "properties", "content", "content");
                String author = findString(entity, "author", "displayName");
                String published = findString(entity, "properties", "publishedTime");
                comments.add(new Comment(id, author == null ? "" : author, text == null ? "" : text,
                        published == null ? "" : published, likes == null ? "0" : likes.split(" ")[0],
                        thread.has("pinnedText")));
            }
        }
        return new CommentPage(comments, next, newest);
    }
}
