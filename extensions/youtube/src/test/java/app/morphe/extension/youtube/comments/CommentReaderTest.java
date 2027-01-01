/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.shared.requests.FakeHttpConnection;
import app.morphe.extension.shared.requests.Requester;
import app.morphe.extension.youtube.comments.CommentPage.Comment;
import app.morphe.extension.youtube.comments.CommentPage.Order;

public class CommentReaderTest {
    private static final String WATCH = """
            ytcfg.set({"INNERTUBE_CONTEXT":{"client":{"clientVersion":"test","clientName":"WEB"}}});
            var ytInitialData = {"contents":{"twoColumnWatchNextResults":{"results":{"results":{"contents":[
                {"itemSectionRenderer":{"sectionIdentifier":"comment-item-section","contents":[
                    {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"first"}}}}
                ]}}
            ]}}}}};
            """;

    private static String page(String id, int likes, String next) {
        return """
                {"onResponseReceivedEndpoints":[{"reloadContinuationItemsCommand":{"continuationItems":[
                    {"commentsHeaderRenderer":{"sortMenu":{"sortFilterSubMenuRenderer":{"subMenuItems":[{},
                      {"serviceEndpoint":{"continuationCommand":{"token":"recent"}}}]}}}},
                    {"commentThreadRenderer":{"commentViewModel":{"commentViewModel":{"commentId":"%1$s"}}}},
                    {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"%2$s"}}}}
                ]}}],"frameworkUpdates":{"entityBatchUpdate":{"mutations":[
                    {"payload":{"commentEntityPayload":{"properties":{"commentId":"%1$s"},
                        "toolbar":{"likeCountNotliked":"%3$s"}}}}
                ]}}}
                """.formatted(id, next, likes);
    }

    @After
    public void reset() {
        Requester.setConnectionProvider(null);
    }

    @Test
    public void popularIncludesNewestWithoutDuplicatesAndStopsOnRepeatedTokens() throws Exception {
        var requests = new ArrayList<FakeHttpConnection>();
        var responses = List.of(WATCH, page("a", 3, "top2"), page("b", 20, "top3"),
                page("a", 3, "recent2"), page("c", 10, "recent2"));
        Requester.setConnectionProvider(url -> {
            FakeHttpConnection connection = new FakeHttpConnection(url, 200, responses.get(requests.size()));
            requests.add(connection);
            return connection;
        });
        var reader = new CommentReader("abcdefghijk", false, Order.POPULAR);
        for (int i = 0; i < 4; i++) reader.loadPage();
        assertFalse(reader.hasMore());
        assertEquals(List.of("b", "c", "a"), reader.results().stream().map(Comment::id).toList());
        assertEquals("first", new JSONObject(requests.get(1).getSentBody()).getString("continuation"));
        assertEquals("top2", new JSONObject(requests.get(2).getSentBody()).getString("continuation"));
        assertEquals("recent", new JSONObject(requests.get(3).getSentBody()).getString("continuation"));
        for (FakeHttpConnection request : requests) {
            assertNull(request.getRequestProperty("Authorization"));
            assertTrue(request.isDisconnected());
        }
    }

    @Test
    public void oldestUsesNewestAndCancellingPreventsFurtherRequests() throws Exception {
        var responses = new java.util.ArrayDeque<>(List.of(WATCH, page("top", 5, "top2"), page("a", 1, "b")));
        Requester.setConnectionProvider(url -> new FakeHttpConnection(url, 200, responses.remove()));
        var reader = new CommentReader("abcdefghijk", false, Order.OLDEST);
        reader.loadPage();
        assertEquals("a", reader.results().get(0).id());
        assertTrue(reader.hasMore());
        reader.cancelled = true;
        assertThrows(IOException.class, reader::loadPage);
    }
}
