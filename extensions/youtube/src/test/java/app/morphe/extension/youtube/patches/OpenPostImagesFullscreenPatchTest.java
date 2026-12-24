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

    private static byte[] memberPost(byte[] image, byte[] comments) throws IOException {
        return ProtoNode.encodeMessage(1, ProtoNode.concat(ProtoNode.encodeMessage(2, image), comments));
    }

    @Test
    public void nestedShelfKeepsMemberPhotosSeparateAndPreservesNavigation() throws IOException {
        byte[] command = tap("FEcommunity_page");
        byte[] header = ProtoNode.encodeMessage(2, ProtoNode.concat(
                ProtoNode.encodeString(1, "Channel community"), command));
        byte[] first = ProtoNode.encodeString(1, "https://lh3.googleusercontent.com/first");
        byte[] second = ProtoNode.encodeString(1, "https://yt3.ggpht.com/second");
        byte[] firstComments = ProtoNode.encodeMessage(7, tap("comments-first"));
        byte[] secondComments = ProtoNode.encodeMessage(7, tap("comments-second"));
        byte[] other = memberPost(ProtoNode.concat(first, tap("FEother")), firstComments);

        byte[] shelf = ProtoNode.concat(header, ProtoNode.encodeMessage(36905, ProtoNode.concat(
                memberPost(ProtoNode.concat(first, command), firstComments),
                other,
                memberPost(ProtoNode.concat(second, command), secondComments))));
        byte[] expected = ProtoNode.concat(header, ProtoNode.encodeMessage(36905, ProtoNode.concat(
                memberPost(first, firstComments), other, memberPost(second, secondComments))));

        byte[] result = OpenPostImagesFullscreenPatch.rewriteImageCommands(shelf);
        assertArrayEquals(expected, result);
        assertSame(result, OpenPostImagesFullscreenPatch.rewriteImageCommands(result));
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
    public void nestedCommunityShelfPhotoOpensFullscreenWithoutRemovingHeader() throws IOException {
        byte[] browse = ProtoNode.encodeMessage(48687626, ProtoNode.encodeString(2, "FEcommunity_page"));
        byte[] command = ProtoNode.encodeMessage(7, ProtoNode.encodeMessage(169495254, browse));
        byte[] photo = ProtoNode.encodeMessage(15, ProtoNode.encodeMessage(1,
                ProtoNode.encodeMessage(2, ProtoNode.encodeString(1,
                        "https://lh3.googleusercontent.com/member-photo"))));
        byte[] member = ProtoNode.encodeMessage(15, ProtoNode.concat(command, photo));
        byte[] header = ProtoNode.encodeMessage(3, tap("FEcommunity_page"));
        byte[] input = ProtoNode.concat(header, member);
        byte[] expected = ProtoNode.concat(header, ProtoNode.encodeMessage(15, photo));
        assertArrayEquals(expected, OpenPostImagesFullscreenPatch.rewriteImageCommands(input));
    }

    @Test
    public void nestedCommunityNavigationWithoutSiblingPhotoIsPreserved() throws IOException {
        byte[] command = ProtoNode.encodeMessage(7, tap("FEcommunity_page"));
        byte[] member = ProtoNode.encodeMessage(15, command);
        byte[] unrelatedPhoto = ProtoNode.encodeString(1, "https://lh3.googleusercontent.com/elsewhere");
        byte[] input = ProtoNode.concat(member, ProtoNode.encodeMessage(99, unrelatedPhoto));
        assertSame(input, OpenPostImagesFullscreenPatch.rewriteImageCommands(input));
    }

    @Test
    public void ignoresNonImageAndPartialMatches() throws IOException {
        byte[] post = ProtoNode.concat(ProtoNode.encodeMessage(7, tap("FEcommunity_page")),
                ProtoNode.encodeMessage(2, tap("FEcommunity_page_other")));
        assertSame(post, OpenPostImagesFullscreenPatch.rewriteImageCommands(post));

        byte[] photo = ProtoNode.encodeString(1, "https://yt3.ggpht.com/photo");
        byte[] partial = ProtoNode.encodeMessage(2, ProtoNode.concat(photo, tap("FEcommunity_page_other")));
        assertSame(partial, OpenPostImagesFullscreenPatch.rewriteImageCommands(partial));

        // An image URL in navigation metadata is not the source of a post image.
        byte[] browse = ProtoNode.encodeMessage(48687626, ProtoNode.encodeString(2, "FEcommunity_page"));
        byte[] command = ProtoNode.encodeMessage(30, ProtoNode.concat(
                ProtoNode.encodeMessage(169495254, browse), ProtoNode.encodeMessage(7, photo)));
        byte[] header = ProtoNode.encodeMessage(2, ProtoNode.concat(
                ProtoNode.encodeString(1, "Channel community"), command));
        assertSame(header, OpenPostImagesFullscreenPatch.rewriteImageCommands(header));
    }
}
