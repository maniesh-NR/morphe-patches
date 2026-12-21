/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to Morphe contributions.
 */

package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.io.IOException;

import app.morphe.extension.youtube.patches.utils.ProtoNode;

public class OpenPostImagesFullscreenPatchTest {
    private static byte[] tap(String destination) throws IOException {
        byte[] browse = ProtoNode.encodeMessage(48687626, ProtoNode.encodeString(2, destination));
        return ProtoNode.encodeMessage(30, ProtoNode.encodeMessage(169495254, browse));
    }

    @Test
    public void communityImageKeepsHeaderAndImageData() throws IOException {
        byte[] command = tap("FEcommunity_page");
        byte[] header = ProtoNode.encodeMessage(7, command);
        byte[] image = ProtoNode.encodeString(1, "https://yt3.ggpht.com/photo");
        byte[] post = ProtoNode.concat(header, ProtoNode.encodeMessage(2, ProtoNode.concat(image, command)));
        assertArrayEquals(ProtoNode.concat(header, ProtoNode.encodeMessage(2, image)),
                OpenPostImagesFullscreenPatch.rewriteImageCommands(post));
    }

    @Test
    public void nestedShelfKeepsOtherCardsAndCommunityHeader() throws IOException {
        byte[] command = tap("FEcommunity_page");
        byte[] header = ProtoNode.encodeMessage(2, ProtoNode.concat(
                ProtoNode.encodeString(1, "Channel community"), command));
        byte[] photo = ProtoNode.encodeString(1, "https://lh3.googleusercontent.com/photo");
        byte[] item = ProtoNode.encodeMessage(1, ProtoNode.encodeMessage(2, ProtoNode.concat(photo, command)));
        byte[] sibling = ProtoNode.encodeMessage(1, ProtoNode.encodeMessage(2,
                ProtoNode.concat(photo, tap("FEother"))));
        byte[] shelf = ProtoNode.concat(header, ProtoNode.encodeMessage(36905, ProtoNode.concat(item, sibling)));
        byte[] expected = ProtoNode.encodeMessage(1, ProtoNode.encodeMessage(2, photo));
        assertArrayEquals(ProtoNode.concat(header, ProtoNode.encodeMessage(36905, ProtoNode.concat(expected, sibling))),
                OpenPostImagesFullscreenPatch.rewriteImageCommands(shelf));
    }

    @Test
    public void carouselOnlyRemovesPostDestinations() throws IOException {
        byte[] image = ProtoNode.encodeString(1, "https://yt3.ggpht.com/photo");
        byte[] first = ProtoNode.encodeMessage(1, ProtoNode.concat(image, tap("FEcommunity_page")));
        byte[] second = ProtoNode.encodeMessage(1, ProtoNode.concat(image, tap("FEpost_home")));
        byte[] other = ProtoNode.encodeMessage(1, ProtoNode.concat(image, tap("FEother")));
        byte[] item = ProtoNode.encodeMessage(1, image);
        assertArrayEquals(ProtoNode.encodeMessage(9, ProtoNode.concat(item, item, other)),
                OpenPostImagesFullscreenPatch.rewriteImageCommands(
                        ProtoNode.encodeMessage(9, ProtoNode.concat(first, second, other))));
    }

    @Test
    public void ignoresNonImageAndPartialMatches() throws IOException {
        byte[] post = ProtoNode.concat(ProtoNode.encodeMessage(7, tap("FEcommunity_page")),
                ProtoNode.encodeMessage(2, tap("FEcommunity_page_other")));
        assertSame(post, OpenPostImagesFullscreenPatch.rewriteImageCommands(post));
    }
}
