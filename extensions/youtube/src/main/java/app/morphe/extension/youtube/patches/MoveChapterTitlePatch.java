/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.youtube.settings.Settings;

/**
 * Positions the chapter title above the time or beside the fullscreen quick actions.
 * Relies on a hidden anchor view inserted into compatible bottom overlay layouts at patch time
 * so the native ConstraintLayout.LayoutParams type and compiled constraints are preserved.
 */
@SuppressWarnings("unused")
public final class MoveChapterTitlePatch {
    public enum LandscapePosition {
        PORTRAIT_ONLY, ABOVE_TIME, BESIDE_ACTIONS
    }

    enum Placement {
        ORIGINAL, ABOVE, ACTIONS
    }

    static Placement placement(boolean enabled, boolean landscape, LandscapePosition position) {
        if (!enabled) return Placement.ORIGINAL;
        if (!landscape) return Placement.ABOVE;
        return switch (position) {
            case PORTRAIT_ONLY -> Placement.ORIGINAL;
            case ABOVE_TIME -> Placement.ABOVE;
            case BESIDE_ACTIONS -> Placement.ACTIONS;
        };
    }

    static final String ANCHOR_TAG = "morphe_chapter_title_above_anchor";
    private static final int MAX_PARENT_DEPTH = 4;

    private static int chapterContainerId;
    private static int tapContainerId;
    private static int timestampsContainerId;
    private static int actionsId;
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
        actionsId = ResourceUtils.getIdentifier(ResourceType.ID, "quick_actions_element_container");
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

            // Consume the anchor once. Keep both sets of native constraints for rotations.
            bottomUiContainer.removeView(anchor);
            Controller controller = new Controller(bottomUiContainer, chapterContainer, chapterTitleView,
                    tapContainer, timestampsContainer, aboveMargins);
            chapterContainer.setTag(chapterContainerId, controller);
            bottomUiContainer.addOnAttachStateChangeListener(controller);
            if (bottomUiContainer.isAttachedToWindow()) controller.onViewAttachedToWindow(bottomUiContainer);
        } catch (Exception ex) {
            Logger.printException(() -> "moveChapterTitle failure", ex);
        }
    }

    /** Apply overlay reservations to the native row even while its constraints are parked. */
    public static ViewGroup.LayoutParams timeRowParams(View container) {
        if (chapterContainerId != 0 && container.getTag(chapterContainerId) instanceof Controller controller) {
            return controller.original;
        }
        return container.getLayoutParams();
    }

    private static final class Controller implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnGlobalLayoutListener {
        final ViewGroup bottom;
        final View chapterContainer;
        final View chapterTitleView;
        final View tapContainer;
        final View timestampsContainer;
        final ViewGroup.LayoutParams original;
        final ViewGroup.MarginLayoutParams aboveMargins;
        final List<Runnable> restore = new ArrayList<>();
        ActionSlot slot;

        Controller(ViewGroup bottom, View chapterContainer, View title, View tap, View timestamps,
                   ViewGroup.MarginLayoutParams above) {
            this.bottom = bottom;
            this.chapterContainer = chapterContainer;
            chapterTitleView = title;
            tapContainer = tap;
            timestampsContainer = timestamps;
            original = chapterContainer.getLayoutParams();
            aboveMargins = above;
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            bottom.getViewTreeObserver().addOnGlobalLayoutListener(this);
            onGlobalLayout();
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            bottom.getViewTreeObserver().removeOnGlobalLayoutListener(this);
            clearSlot();
        }

        @Override
        public void onGlobalLayout() {
            try {
                boolean landscape = bottom.getResources().getConfiguration().orientation
                        == Configuration.ORIENTATION_LANDSCAPE;
                Placement target = placement(Settings.MOVE_CHAPTER_TITLE_ABOVE_TIMESTAMP.get(),
                        landscape, Settings.CHAPTER_TITLE_LANDSCAPE_POSITION.get());
                View actions = null;
                if (target == Placement.ACTIONS && actionsId != 0 && chapterContainer.isShown()) {
                    actions = slot != null && slot.actions.isAttachedToWindow()
                            ? slot.actions : bottom.getRootView().findViewById(actionsId);
                }
                if (actions != null && (!actions.isShown() || actions.getHeight() == 0)) actions = null;
                if (slot != null && (slot.actions != actions || slot.actions.getLayoutParams() != slot.margins)) {
                    clearSlot();
                }

                if (target == Placement.ORIGINAL) {
                    if (!restore.isEmpty()) {
                        restore.forEach(Runnable::run);
                        restore.clear();
                        chapterContainer.setLayoutParams(original);
                    }
                    return;
                }
                if (restore.isEmpty()) moveAbove();
                if (actions != null) {
                    if (slot == null) {
                        slot = ActionSlot.create(actions, tapContainer != null ? tapContainer : chapterTitleView);
                    }
                    if (slot != null) slot.update();
                }
            } catch (Exception ex) {
                bottom.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                clearSlot();
                Logger.printException(() -> "Could not position chapter title", ex);
            }
        }

        private void clearSlot() {
            if (slot != null) {
                slot.remove();
                slot = null;
            }
        }

        private void savePadding(View view) {
            int start = view.getPaddingStart();
            int top = view.getPaddingTop();
            int end = view.getPaddingEnd();
            int bottomPadding = view.getPaddingBottom();
            restore.add(() -> view.setPaddingRelative(start, top, end, bottomPadding));
        }

        private void moveAbove() {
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
            int minHeight = chapterContainer.getMinimumHeight();
            restore.add(() -> chapterContainer.setMinimumHeight(minHeight));
            chapterContainer.setMinimumHeight(0);
            aboveMargins.width = 0;
            aboveMargins.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            aboveMargins.setMarginStart(config.horizontalMargin);
            aboveMargins.setMarginEnd(config.horizontalMargin);
            aboveMargins.leftMargin = config.horizontalMargin;
            aboveMargins.rightMargin = config.horizontalMargin;
            aboveMargins.bottomMargin = config.bottomMargin;

            if (tapContainer != null) {
                ViewGroup.LayoutParams tapParams = tapContainer.getLayoutParams();
                if (tapParams != null) {
                    int height = tapParams.height;
                    restore.add(() -> {
                        tapParams.height = height;
                        tapContainer.setLayoutParams(tapParams);
                    });
                    tapParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    tapContainer.setLayoutParams(tapParams);
                }
                // Drop the horizontal spacer and top offset that assumed the chip shared the time row.
                savePadding(tapContainer);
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
                            int margin = childMargins.bottomMargin;
                            restore.add(() -> {
                                childMargins.bottomMargin = margin;
                                child.setLayoutParams(childMargins);
                            });
                            childMargins.bottomMargin = 0;
                            child.setLayoutParams(childMargins);
                        }
                    }
                }
            }

            if (chapterTitleView instanceof TextView chapterText) {
                if (chapterText.getMaxWidth() != Integer.MAX_VALUE) {
                    int maxWidth = chapterText.getMaxWidth();
                    int maxEms = chapterText.getMaxEms();
                    restore.add(() -> {
                        if (maxEms >= 0) chapterText.setMaxEms(maxEms);
                        else chapterText.setMaxWidth(maxWidth);
                    });
                    chapterText.setMaxWidth(Integer.MAX_VALUE);
                }
                if (config.clearLeadingDrawable) {
                    Drawable[] drawables = chapterText.getCompoundDrawablesRelative();
                    if (drawables[0] != null) {
                        restore.add(() -> chapterText.setCompoundDrawablesRelative(
                                drawables[0], drawables[1], drawables[2], drawables[3]));
                        chapterText.setCompoundDrawablesRelativeWithIntrinsicBounds(
                                null, drawables[1], drawables[2], drawables[3]
                        );
                    }
                    // Trim bottom padding because the classic timestamp container already has top whitespace.
                    savePadding(chapterText);
                    chapterText.setPaddingRelative(
                            0,
                            chapterText.getPaddingTop(),
                            chapterText.getPaddingEnd(),
                            config.chapterBottomPadding
                    );
                }
            }

            chapterContainer.setLayoutParams(aboveMargins);
        }
    }

    // Leave at least two thirds of the row for YouTube's own responsive action layout.
    static int actionSlotWidth(int rowWidth, int minimum, int maximum) {
        int width = Math.min(rowWidth / 3, maximum);
        return width < minimum ? 0 : width;
    }

    /**
     * Keep both ConstraintLayout children in place. Only the existing clickable chip moves
     * into a sibling overlay, outside the subtree YouTube rebuilds for quick actions.
     */
    private static final class ActionSlot {
        final View actions;
        final View chip;
        final ViewGroup home;
        final int index;
        final ViewGroup.LayoutParams chipParams;
        final FrameLayout host;
        final FrameLayout slot;
        final ViewGroup.MarginLayoutParams margins;
        final int originalEnd;
        final int gap;
        final int[] rowLocation = new int[2];
        final int[] hostLocation = new int[2];
        int reserved;
        int unavailableAtWidth = -1;

        @Nullable
        static ActionSlot create(View actions, View chip) {
            if (!(actions.getLayoutParams() instanceof ViewGroup.MarginLayoutParams margins)
                    || !(chip.getParent() instanceof ViewGroup home)
                    || actions.getWidth() == 0 || !chip.isShown()) return null;

            ViewParent parent = actions.getParent();
            while (parent instanceof ViewGroup group) {
                if (group instanceof FrameLayout host) {
                    return new ActionSlot(actions, chip, home, host, margins);
                }
                parent = group.getParent();
            }
            return null;
        }

        private ActionSlot(View actions, View chip, ViewGroup home, FrameLayout host,
                           ViewGroup.MarginLayoutParams margins) {
            this.actions = actions;
            this.chip = chip;
            this.home = home;
            this.host = host;
            this.margins = margins;
            originalEnd = margins.getMarginEnd();
            index = home.indexOfChild(chip);
            chipParams = chip.getLayoutParams();
            slot = new FrameLayout(host.getContext());
            gap = Dim.dp8;
        }

        void update() {
            // Base the reservation on the parent. The row itself shrinks when its margin changes.
            if (!(actions.getParent() instanceof ViewGroup parent)) return;
            int available = parent.getWidth();
            if (available == unavailableAtWidth) return;
            unavailableAtWidth = -1;
            int width = actionSlotWidth(available, Dim.dp16 * 6, Dim.dp16 * 16);
            if (width == 0 || chip.getVisibility() != View.VISIBLE) {
                remove();
                return;
            }
            if (reserved != width) {
                reserved = width;
                margins.setMarginEnd(originalEnd + width);
                actions.setLayoutParams(margins);
                return; // Wait for the action row to be measured with its new end margin.
            }

            actions.getLocationInWindow(rowLocation);
            host.getLocationInWindow(hostLocation);
            int start = rowLocation[0] - hostLocation[0];
            int x = actions.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                    ? start - width : start + actions.getWidth() + gap;
            int y = rowLocation[1] - hostLocation[1];
            int height = actions.getHeight();
            if (x < 0 || x + width - gap > host.getWidth() || actions.getWidth() == 0) {
                // Fixed-width rows may ignore the margin. Do not overlap controls or retry every layout.
                unavailableAtWidth = available;
                remove();
                return;
            }
            if (y < 0 || y + height > host.getHeight()) {
                slot.setVisibility(View.INVISIBLE);
                return;
            }

            if (slot.getParent() == null) {
                host.addView(slot, new FrameLayout.LayoutParams(width - gap, height));
                home.removeView(chip);
                slot.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
            }
            ViewGroup.LayoutParams params = slot.getLayoutParams();
            if (params.width != width - gap || params.height != height) {
                params.width = width - gap;
                params.height = height;
                slot.setLayoutParams(params);
            }
            slot.setVisibility(View.VISIBLE);
            slot.setX(x);
            slot.setY(y);
        }

        void remove() {
            if (slot.getParent() != null) {
                slot.removeView(chip);
                home.addView(chip, Math.min(index, home.getChildCount()), chipParams);
                host.removeView(slot);
            }
            if (reserved != 0) {
                margins.setMarginEnd(originalEnd);
                if (actions.getLayoutParams() == margins) actions.setLayoutParams(margins);
                reserved = 0;
            }
        }
    }
}
