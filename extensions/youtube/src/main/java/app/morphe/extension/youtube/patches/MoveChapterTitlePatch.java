/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.youtube.settings.Settings;

/**
 * Moves the player chapter title container onto the line above the video timestamp.
 * Relies on a hidden anchor view inserted into compatible bottom overlay layouts at patch time
 * so the native ConstraintLayout.LayoutParams type and compiled constraints are preserved.
 */
@SuppressWarnings("unused")
public final class MoveChapterTitlePatch {
    static final String ANCHOR_TAG = "morphe_chapter_title_above_anchor";
    private static final int MAX_PARENT_DEPTH = 4;

    private static int chapterContainerId;
    private static int tapContainerId;
    private static int timestampsContainerId;
    private static boolean idsResolved;

    private static void resolveIdsIfNeeded() {
        if (idsResolved) {
            return;
        }
        chapterContainerId = ResourceUtils.getIdentifier(
                ResourceType.ID, "time_bar_chapter_title_container");
        tapContainerId = ResourceUtils.getIdentifier(
                ResourceType.ID, "time_bar_entry_point_tap_container");
        timestampsContainerId = ResourceUtils.getIdentifier(
                ResourceType.ID, "timestamps_container");
        idsResolved = true;
    }

    static final class LayoutConfig {
        final int horizontalMargin;
        final int bottomMargin;
        final int chapterBottomPadding;
        final boolean clearLeadingDrawable;

        LayoutConfig(int horizontalMargin,
                     int bottomMargin,
                     int chapterBottomPadding,
                     boolean clearLeadingDrawable) {
            this.horizontalMargin = horizontalMargin;
            this.bottomMargin = bottomMargin;
            this.chapterBottomPadding = chapterBottomPadding;
            this.clearLeadingDrawable = clearLeadingDrawable;
        }
    }

    private MoveChapterTitlePatch() {
    }

    static LayoutConfig computeLayoutConfig(boolean isModernLayout,
                                            int timestampsLeftMargin,
                                            int timestampsMarginStart,
                                            int timestampsPaddingStart,
                                            int defaultMargin,
                                            int defaultBottomGap,
                                            int defaultClassicBottomPadding) {
        if (isModernLayout) {
            final int margin = timestampsLeftMargin > 0
                    ? timestampsLeftMargin
                    : (timestampsMarginStart > 0 ? timestampsMarginStart : defaultMargin);
            return new LayoutConfig(margin, defaultBottomGap, 0, false);
        }

        final int margin = timestampsPaddingStart > 0 ? timestampsPaddingStart : defaultMargin;
        return new LayoutConfig(margin, 0, defaultClassicBottomPadding, true);
    }

    /**
     * Injection point.
     */
    public static void moveChapterTitle(@Nullable View chapterTitleView) {
        if (!Settings.MOVE_CHAPTER_TITLE_ABOVE_TIMESTAMP.get() || chapterTitleView == null) {
            return;
        }

        try {
            resolveIdsIfNeeded();
            if (chapterContainerId == 0 || timestampsContainerId == 0) {
                return;
            }

            View tapContainer = null;
            View chapterContainer = null;
            ViewParent current = chapterTitleView.getParent();
            for (int depth = 0; depth < MAX_PARENT_DEPTH && current instanceof View parentView; depth++) {
                final int id = parentView.getId();
                if (tapContainerId != 0 && id == tapContainerId) {
                    tapContainer = parentView;
                } else if (id == chapterContainerId) {
                    chapterContainer = parentView;
                    break;
                }
                current = parentView.getParent();
            }

            if (chapterContainer == null
                    || !(chapterContainer.getParent() instanceof ViewGroup bottomUiContainer)) {
                return;
            }

            View anchor = bottomUiContainer.findViewWithTag(ANCHOR_TAG);
            View timestampsContainer = bottomUiContainer.findViewById(timestampsContainerId);
            if (anchor == null
                    || timestampsContainer == null
                    || timestampsContainer.getParent() != bottomUiContainer) {
                return;
            }

            ViewGroup.LayoutParams aboveParams = anchor.getLayoutParams();
            if (!(aboveParams instanceof ViewGroup.MarginLayoutParams aboveMargins)) {
                return;
            }

            int tsLeftMargin = 0;
            int tsMarginStart = 0;
            if (timestampsContainer.getLayoutParams() instanceof ViewGroup.MarginLayoutParams tsMargins) {
                tsLeftMargin = tsMargins.leftMargin;
                tsMarginStart = tsMargins.getMarginStart();
            }

            final boolean isModernLayout = tapContainer != null;
            LayoutConfig config = computeLayoutConfig(
                    isModernLayout,
                    tsLeftMargin,
                    tsMarginStart,
                    timestampsContainer.getPaddingStart(),
                    Dim.dp16,
                    Dim.dp2,
                    Dim.dp2
            );

            // Span the full row width minus horizontal margins and hug the chip height.
            chapterContainer.setMinimumHeight(0);
            aboveParams.width = 0;
            aboveParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            aboveMargins.setMarginStart(config.horizontalMargin);
            aboveMargins.setMarginEnd(config.horizontalMargin);
            aboveMargins.leftMargin = config.horizontalMargin;
            aboveMargins.rightMargin = config.horizontalMargin;
            aboveMargins.bottomMargin = config.bottomMargin;

            if (tapContainer != null) {
                ViewGroup.LayoutParams tapParams = tapContainer.getLayoutParams();
                if (tapParams != null) {
                    tapParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    tapContainer.setLayoutParams(tapParams);
                }
                // Drop the horizontal spacer and top offset that assumed the chip shared the time row.
                tapContainer.setPaddingRelative(
                        0,
                        0,
                        tapContainer.getPaddingEnd(),
                        tapContainer.getPaddingBottom()
                );
                // Exploder layouts put a bottom margin (e.g. 16dp) directly on the chapter/timeline TextViews.
                if (tapContainer instanceof ViewGroup tapGroup) {
                    for (int i = 0, count = tapGroup.getChildCount(); i < count; i++) {
                        View child = tapGroup.getChildAt(i);
                        if (child.getLayoutParams() instanceof ViewGroup.MarginLayoutParams childMargins
                                && childMargins.bottomMargin != 0) {
                            childMargins.bottomMargin = 0;
                            child.setLayoutParams(childMargins);
                        }
                    }
                }
            }

            if (chapterTitleView instanceof TextView chapterText) {
                if (chapterText.getMaxWidth() != Integer.MAX_VALUE) {
                    chapterText.setMaxWidth(Integer.MAX_VALUE);
                }
                if (config.clearLeadingDrawable) {
                    Drawable[] drawables = chapterText.getCompoundDrawablesRelative();
                    if (drawables[0] != null) {
                        chapterText.setCompoundDrawablesRelativeWithIntrinsicBounds(
                                null, drawables[1], drawables[2], drawables[3]
                        );
                    }
                    // Trim bottom padding because the classic timestamp container already has top whitespace.
                    chapterText.setPaddingRelative(
                            0,
                            chapterText.getPaddingTop(),
                            chapterText.getPaddingEnd(),
                            config.chapterBottomPadding
                    );
                }
            }

            bottomUiContainer.removeView(anchor);
            chapterContainer.setLayoutParams(aboveParams);
        } catch (Exception ex) {
            Logger.printException(() -> "moveChapterTitle failure", ex);
        }
    }
}
