/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;

import app.morphe.extension.shared.innertube.utils.ProtoWriter;
import app.morphe.extension.youtube.comments.CommentPage.Comment;
import app.morphe.extension.youtube.comments.CommentPage.Order;

public class CommentSortingTest {
    private static final String WATCH = "comment-item-section";
    private static final String VIDEO = "abcdefghijk";
    private static final String CARD = "0123456789_";

    @Test
    public void settingsAreIndependentAndRepliesAreNeverSorted() {
        assertNull(CommentTarget.resolve(WATCH, VIDEO, null, false, false));
        assertNull(CommentTarget.resolve(WATCH, VIDEO, CARD, true, false));
        assertNull(CommentTarget.resolve(WATCH, VIDEO, "", true, true));
        assertNull(CommentTarget.resolve(WATCH, VIDEO, null, false, true));
        assertNull(CommentTarget.resolve("post-comments-Ug123", VIDEO, null, true, false));
        assertNull(CommentTarget.resolve("shorts-comments-panel", VIDEO, null, true, true));
        assertNull(CommentTarget.resolve("FEcomment_watch_replies_panel", VIDEO, null, true, true));
        assertNull(CommentTarget.resolve(WATCH, "", null, true, true));
        assertEquals(new CommentTarget(VIDEO, false, false),
                CommentTarget.resolve("engagement-panel-comments-section", VIDEO, null, true, false));
        assertEquals(new CommentTarget("Ug123", true, true),
                CommentTarget.resolve("post-comments-Ug123", VIDEO, null, false, true));
        assertEquals(new CommentTarget(CARD, false, true),
                CommentTarget.resolve(WATCH, VIDEO, CARD, false, true));
    }

    @Test
    public void cardCommandCarriesItsOwnVideoEvenWithAnotherPlayer() throws IOException {
        byte[] bytes = new ProtoWriter().writeMessage(2, new ProtoWriter().writeString(2, CARD))
                .writeVarint(3, 6).toByteArray();
        String token = Base64.getUrlEncoder().encodeToString(bytes).replace("=", "%3D");
        ProtoWriter panel = new ProtoWriter().writeString(1, token);
        for (int field : new int[] { 60487319, 2, 49399797, 3, 138681066 }) {
            panel = new ProtoWriter().writeMessage(field, panel);
        }
        ProtoWriter show = new ProtoWriter().writeString(1, WATCH).writeMessage(2, panel);
        assertNull(CommentTarget.cardVideo(new ProtoWriter().writeMessage(138681778, show).toByteArray()));
        show.writeMessage(10, new ProtoWriter().writeVarint(1, 4));
        assertEquals(CARD, CommentTarget.cardVideo(new ProtoWriter().writeMessage(138681778, show).toByteArray()));
        assertNull(CommentTarget.cardVideo(new ProtoWriter().writeString(1, "unrelated").toByteArray()));
        ProtoWriter missing = new ProtoWriter().writeString(1, WATCH)
                .writeMessage(10, new ProtoWriter().writeVarint(1, 4));
        assertEquals("", CommentTarget.cardVideo(new ProtoWriter().writeMessage(138681778, missing).toByteArray()));

        ProtoWriter renderer = new ProtoWriter().writeString(1, WATCH)
                .writeMessage(18, new ProtoWriter().writeVarint(1, 4));
        ProtoWriter continuation = new ProtoWriter().writeString(1, token);
        for (int field : new int[] { 60487319, 2, 49399797 }) {
            continuation = new ProtoWriter().writeMessage(field, continuation);
        }
        renderer.writeMessage(3, continuation);
        assertEquals(CARD, CommentTarget.cardRenderer(renderer.toByteArray()));
        assertNull(CommentTarget.cardRenderer(new ProtoWriter().writeString(1, WATCH).toByteArray()));
    }

    @Test
    public void popularUsesNumericLikesAndStableTiesAcrossPages() {
        var loaded = new LinkedHashMap<String, Comment>();
        for (String count : List.of("1.2K", "20", "4.9M", "1,200", "0", "999")) {
            loaded.put(count, new Comment(count, "", "", "", count, false));
        }
        assertEquals(List.of("4.9M", "1.2K", "1,200", "999", "20", "0"),
                CommentPage.sorted(loaded, Order.POPULAR).stream().map(Comment::id).toList());
        assertEquals("1.2K", loaded.values().iterator().next().id());
    }

    @Test
    public void oldestReversesNewestAcrossPagesAndPlacesThePinnedCommentByAge() {
        var loaded = new LinkedHashMap<String, Comment>();
        loaded.put("pin", new Comment("pin", "", "", "1 year ago (edited)", "1", true));
        loaded.put("a", new Comment("a", "", "", "3 days ago", "1", false));
        loaded.put("b", new Comment("b", "", "", "3 days ago", "1", false));
        loaded.put("c", new Comment("c", "", "", "2 years ago", "1", false));
        assertEquals(List.of("c", "pin", "b", "a"),
                CommentPage.sorted(loaded, Order.OLDEST).stream().map(Comment::id).toList());
        assertEquals(List.of("pin", "a", "b", "c"),
                CommentPage.sorted(loaded, Order.NEWEST).stream().map(Comment::id).toList());
    }

    @Test
    public void initialSectionsUseDifferentPathsForPostsAndVideos() throws Exception {
        String sections = """
                {"contents":[{"itemSectionRenderer":{"sectionIdentifier":"comment-item-section","contents":[
                  {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"first"}}}}
                ]}}]}
                """;
        JSONObject watch = new JSONObject("{contents:{twoColumnWatchNextResults:{results:{results:" + sections + "}}}}");
        JSONObject post = new JSONObject("{contents:{twoColumnBrowseResultsRenderer:{tabs:["
                + "{tabRenderer:{content:{sectionListRenderer:" + sections + "}}}]}}}");
        assertEquals("first", CommentPage.firstToken(watch, false));
        assertEquals("first", CommentPage.firstToken(post, true));
        assertNull(CommentPage.firstToken(post, false));
    }

    @Test
    public void threadOrderAndContinuationComeFromTheOuterListOnly() throws Exception {
        JSONObject json = new JSONObject("""
                {
                  "onResponseReceivedEndpoints":[
                    {"reloadContinuationItemsCommand":{"continuationItems":[
                      {"commentsHeaderRenderer":{"sortMenu":{"sortFilterSubMenuRenderer":{"subMenuItems":[{},
                        {"serviceEndpoint":{"continuationCommand":{"token":"newest"}}}]}}}}
                    ]}},
                    {"appendContinuationItemsAction":{"continuationItems":[
                      {"commentThreadRenderer":{"commentViewModel":{"commentViewModel":{"commentId":"b","pinnedText":"Pinned"}},
                        "replies":{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"reply"}}}}}},
                      {"commentThreadRenderer":{"commentViewModel":{"commentViewModel":{"commentId":"a"}}}},
                      {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"page2"}}}}
                    ]}}
                  ],
                  "frameworkUpdates":{"entityBatchUpdate":{"mutations":[
                    {"payload":{"commentEntityPayload":{"properties":{"commentId":"a"},"toolbar":{"likeCountNotliked":" "}}}},
                    {"payload":{"commentEntityPayload":{"properties":{"commentId":"c","replyLevel":1}}}},
                    {"payload":{"commentEntityPayload":{"properties":{"commentId":"b","content":{"content":"hello"}},
                      "toolbar":{"likeCountA11y":"1,203 likes","likeCountNotliked":"1.2K"}}}}
                  ]}}
                }
                """);
        CommentPage page = CommentPage.parse(json);
        assertEquals("newest", page.newest());
        assertEquals("page2", page.next());
        assertEquals(List.of(new Comment("b", "", "hello", "", "1,203", true),
                new Comment("a", "", "", "", "0", false)), page.comments());
    }
}
