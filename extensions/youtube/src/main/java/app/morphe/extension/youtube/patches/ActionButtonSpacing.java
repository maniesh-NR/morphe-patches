/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.view.View;
import android.view.ViewGroup;

import com.google.protobuf.InvalidProtocolBufferException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.patches.ElementHostsPatch;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.shared.ui.ViewDirection;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.Element;
import app.morphe.extension.youtube.innertube.FeedCardLayoutOuterClass.VideoActionBarItem;
import app.morphe.extension.youtube.patches.utils.FeedVideoCardsPatch;
import app.morphe.extension.youtube.shared.PlayerType;

/** Classic rows use template margins instead of VideoActionBarSize. Move only the empty gaps. */
final class ActionButtonSpacing {
    private static final int TAG = ResourceUtils.getIdentifier(ResourceType.ID, "elements_accessibility_view_tag_id");
    private static final int MIN_WIDTH = Dim.dp(24);
    private static final int GAP = Dim.dp(2);
    private static final int MAX_GAP = Dim.dp(32);
    private static final int MAX_HEIGHT = Dim.dp(96);
    private static final int MAX_DEPTH = 4;

    // Main thread only. RenderNext can move a node without laying it out again.
    private static final Map<View, Float> shifts = new WeakHashMap<>();
    private static final Map<byte[], List<VideoActionBarItem>> rows = new WeakHashMap<>();

    private static void restore(View child) {
        Float shift = shifts.remove(child);
        if (shift != null && child.getTranslationX() == shift) child.setTranslationX(0);
    }

    static void onLayout(ViewGroup host, boolean compact, boolean iconsOnly) throws InvalidProtocolBufferException {
        if (ElementHostsPatch.isLithoHost(host)) {
            if (!compact || TAG == 0) return;
            restore(host);
            if (host.getChildCount() < 2 || host.getHeight() > MAX_HEIGHT
                    || PlayerType.getCurrent() != PlayerType.WATCH_WHILE_MAXIMIZED) return;
            // A segmented rating control can contain two tagged views. Move the enclosing
            // item as a unit, and include buttons without an id (such as Download) in this row.
            int anchors = 0;
            for (int i = 0; i < host.getChildCount(); i++) {
                if (isVideoButton(host.getChildAt(i), 0)) anchors++;
            }
            if (anchors < 2) return;
            List<View> buttons = new ArrayList<>();
            for (int i = 0; i < host.getChildCount(); i++) {
                View child = host.getChildAt(i);
                if (ElementHostsPatch.isLithoHost(child) && child.getVisibility() == View.VISIBLE
                        && child.getWidth() >= MIN_WIDTH) buttons.add(child);
            }
            if (buttons.size() >= 2) closeGaps(buttons, ViewDirection.isRightToLeft(host));
            return;
        }

        restore(host);
        if (ElementHostsPatch.getRootView(host) != host) return;
        byte[] bytes = ElementHostsPatch.getRootViewElement(host);
        if (bytes == null || host.getHeight() > MAX_HEIGHT) return;
        List<VideoActionBarItem> actions = rows.get(bytes);
        if (actions == null) {
            if (!FeedVideoCardsPatch.getElementText(bytes).contains("video_action_bar.e")) return;
            var model = Element.parseFrom(bytes).getType().getComponentType().getModel();
            actions = model.hasVideoActionBarModel()
                    ? model.getVideoActionBarModel().getVideoActionBarData().getActionsList()
                    : model.getLockupModel().getViewModel().getVideoActionBarViewModel().getActionsList();
            rows.put(bytes, actions);
        }
        if (!actions.isEmpty()) updateNodes(host, actions, compact, iconsOnly, 0);
    }

    private static boolean isVideoButton(View view, int depth) {
        Object id = view.getTag(TAG);
        if (id != null) {
            String tag = id.toString();
            if (tag.startsWith("id.video.") && !tag.startsWith("id.video.subscribe")) return true;
        }
        if (depth < 2 && view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (isVideoButton(group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static void updateNodes(ViewGroup group, List<VideoActionBarItem> actions,
                                    boolean compact, boolean iconsOnly, int depth) {
        List<View> buttons = new ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            if (!(group.getChildAt(i) instanceof ViewGroup child)) continue;
            restore(child);
            final int index = ActionButtonGeometry.indexOf(ElementHostsPatch.getElementKeyPath(child));
            if (index < 0 || index >= actions.size()) {
                if (depth < MAX_DEPTH) updateNodes(child, actions, compact, iconsOnly, depth + 1);
                continue;
            }
            var item = actions.get(index).getContent();
            if (item.hasSubscribeButton()) continue;
            if (compact) buttons.add(child);
            if (iconsOnly && (item.hasDownloadButton() || item.hasClipButton() || item.hasSaveButton()
                    || item.hasOverflow() || (item.hasButton() && !item.getButton().getIconName().isEmpty()))) {
                hideExternalLabel(child, 0);
            }
        }
        if (compact && buttons.isEmpty() && group.getChildCount() == actions.size()
                && actions.size() >= 2 && group.getHeight() <= Dim.dp(64)) {
            // Some versions omit the node key paths. Only accept a complete horizontal
            // row of action cells, never a nested pair of Like and Dislike controls.
            boolean rtl = ViewDirection.isRightToLeft(group);
            for (int i = 0; i < actions.size(); i++) {
                View cell = group.getChildAt(i);
                if (!(cell instanceof ViewGroup) || cell.getWidth() < MIN_WIDTH
                        || cell.getHeight() < MIN_WIDTH || cell.getVisibility() != View.VISIBLE) return;
                if (i > 0) {
                    View previous = group.getChildAt(i - 1);
                    if (rtl ? previous.getLeft() < cell.getRight() : previous.getRight() > cell.getLeft()) return;
                }
                if (!actions.get(i).getContent().hasSubscribeButton()) buttons.add(cell);
            }
        }
        if (buttons.size() >= 2) closeGaps(buttons, ViewDirection.isRightToLeft(group));
    }

    private static void hideExternalLabel(ViewGroup view, int depth) {
        for (var drawn : ElementHostsPatch.getDrawnTexts(view)) {
            var layout = ElementHostsPatch.getTextLayout(drawn.unit());
            if (layout != null && layout.getText().length() > 0
                    && drawn.text().codePoints().noneMatch(Character::isDigit)) {
                ElementHostsPatch.replaceText(view, drawn.unit(), layout, "", false);
            }
        }
        if (depth < MAX_DEPTH) {
            for (int i = 0; i < view.getChildCount(); i++) {
                if (view.getChildAt(i) instanceof ViewGroup child) hideExternalLabel(child, depth + 1);
            }
        }
    }

    private static void closeGaps(List<View> buttons, boolean rtl) {
        Comparator<View> order = Comparator.comparingInt(View::getLeft);
        buttons.sort(rtl ? order.reversed() : order);
        int offset = 0;
        View previous = null;
        for (View button : buttons) {
            restore(button);
            if (button.getTranslationX() != 0 || button.getVisibility() != View.VISIBLE || button.getWidth() <= 0) {
                previous = null;
                offset = 0;
                continue;
            }
            if (previous != null) {
                if (previous.getBottom() <= button.getTop() || previous.getTop() >= button.getBottom()) return;
                offset = ActionButtonGeometry.offset(offset, rtl ? previous.getLeft() : previous.getRight(),
                        rtl ? button.getRight() : button.getLeft(), rtl, GAP, MAX_GAP);
            }
            if (offset != 0) {
                final float shift = offset;
                button.setTranslationX(shift);
                shifts.put(button, shift);
            }
            previous = button;
        }
    }
}
