/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.content.res.Configuration;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.settings.Setting;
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
        ORIGINAL, ABOVE, ACTIONS, SWAP
    }

    static Placement placement(boolean enabled, boolean landscape, LandscapePosition position, boolean swap) {
        if (!enabled) return Placement.ORIGINAL;
        if (!landscape) return Placement.ABOVE;
        return switch (position) {
            case PORTRAIT_ONLY -> Placement.ORIGINAL;
            case ABOVE_TIME -> Placement.ABOVE;
            case BESIDE_ACTIONS -> swap ? Placement.SWAP : Placement.ACTIONS;
        };
    }

    public static final class SwapAvailability implements Setting.Availability {
        @Override
        public boolean isAvailable() {
            return Settings.MOVE_CHAPTER_TITLE_ABOVE_TIMESTAMP.get()
                    && Settings.CHAPTER_TITLE_LANDSCAPE_POSITION.get() == LandscapePosition.BESIDE_ACTIONS;
        }

        @Override
        public List<Setting<?>> getParentSettings() {
            return List.of(Settings.MOVE_CHAPTER_TITLE_ABOVE_TIMESTAMP, Settings.CHAPTER_TITLE_LANDSCAPE_POSITION);
        }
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
        final int originalMinHeight;
        final ViewGroup.MarginLayoutParams aboveMargins;
        final List<Runnable> restore = new ArrayList<>();
        ActionSlot slot;
        ActionSwap swap;

        Controller(ViewGroup bottom, View chapterContainer, View title, View tap, View timestamps,
                   ViewGroup.MarginLayoutParams above) {
            this.bottom = bottom;
            this.chapterContainer = chapterContainer;
            chapterTitleView = title;
            tapContainer = tap;
            timestampsContainer = timestamps;
            original = chapterContainer.getLayoutParams();
            originalMinHeight = chapterContainer.getMinimumHeight();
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
                        landscape, Settings.CHAPTER_TITLE_LANDSCAPE_POSITION.get(),
                        Settings.SWAP_CHAPTER_TITLE_QUICK_ACTIONS.get());
                if (swap != null) {
                    if (target == Placement.SWAP && swap.isActive()) {
                        swap.updateTimestampInset(timestampsContainer);
                        return;
                    }
                    clearSlot();
                }
                View actions = null;
                if ((target == Placement.ACTIONS || target == Placement.SWAP)
                        && actionsId != 0 && chapterContainer.isShown()) {
                    actions = slot != null && slot.actions.isAttachedToWindow()
                            ? slot.actions : bottom.getRootView().findViewById(actionsId);
                }
                if (actions != null && (!actions.isShown() || actions.getHeight() == 0)) actions = null;
                if (slot != null && (target != Placement.ACTIONS || slot.actions != actions
                        || slot.actions.getLayoutParams() != slot.margins)) {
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
                View chip = tapContainer != null ? tapContainer : chapterTitleView;
                if (actions != null && target == Placement.SWAP) {
                    // Include any intermediate wrapper YouTube uses for the title.
                    while (chip.getParent() instanceof ViewGroup wrapper && wrapper != chapterContainer) {
                        chip = wrapper;
                    }
                    if (chapterContainer instanceof ViewGroup row && chip.getParent() == row
                            && actions.getParent() instanceof ViewGroup parent && chip.isShown()
                            && parent != row && !isAncestor(actions, bottom)) {
                        swap = new ActionSwap(actions, parent, chip, row);
                        chapterContainer.setMinimumHeight(originalMinHeight);
                        chapterContainer.setLayoutParams(original);
                        swap.install();
                    }
                } else if (actions != null) {
                    if (slot == null) {
                        slot = ActionSlot.create(actions, chip);
                    }
                    if (slot != null) slot.update();
                }
            } catch (Exception ex) {
                bottom.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                clearSlot();
                Logger.printException(() -> "Could not position chapter title", ex);
            }
        }

        private static boolean isAncestor(View ancestor, View view) {
            for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
                if (parent == ancestor) return true;
            }
            return false;
        }

        private void clearSlot() {
            if (swap != null) {
                swap.remove();
                swap = null;
                chapterContainer.setMinimumHeight(0);
                chapterContainer.setLayoutParams(aboveMargins);
            }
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
            restore.add(() -> chapterContainer.setMinimumHeight(originalMinHeight));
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

    /**
     * Keep the native time-row container and its ID between the timestamp and fullscreen
     * controls. The quick actions inherit that space, including custom overlay reservations.
     * Keep the chip in a separate frame so it never receives a foreign LayoutParams type.
     */
    private static final class ActionSwap {
        final View actions;
        final ViewGroup parent;
        final View chip;
        final ViewGroup row;
        final FrameLayout titleHost;
        final int actionIndex;
        final int chipIndex;
        final ViewGroup.LayoutParams actionParams;
        final ViewGroup.LayoutParams chipParams;

        ActionSwap(View actions, ViewGroup parent, View chip, ViewGroup row) {
            this.actions = actions;
            this.parent = parent;
            this.chip = chip;
            this.row = row;
            titleHost = new FrameLayout(parent.getContext());
            titleHost.setId(View.generateViewId());
            actionIndex = parent.indexOfChild(actions);
            chipIndex = row.indexOfChild(chip);
            actionParams = actions.getLayoutParams();
            chipParams = chip.getLayoutParams();
        }

        void install() {
            parent.removeView(actions);
            parent.addView(titleHost, actionIndex, actionParams);
            row.removeView(chip);
            titleHost.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
            row.addView(actions, chipIndex, new ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        void updateTimestampInset(View timestamps) {
            // The native chapter anchor overlaps the timestamp. Both layouts use physical
            // left/right constraints. Keep the entire timestamp hit area clear as it resizes.
            if (actions.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params) {
                int inset = timestamps.getVisibility() == View.GONE ? 0
                        : timestampInset(timestamps.getRight(), row.getLeft());
                if (params.leftMargin != inset) {
                    params.leftMargin = inset;
                    actions.setLayoutParams(params);
                }
            }
        }

        boolean isActive() {
            return actions.getParent() == row && chip.getParent() == titleHost
                    && titleHost.getParent() == parent && actions.isShown() && chip.isShown();
        }

        void remove() {
            if (actions.getParent() == row) row.removeView(actions);
            if (chip.getParent() == titleHost) titleHost.removeView(chip);
            if (titleHost.getParent() == parent) parent.removeView(titleHost);
            if (chip.getParent() == null) {
                row.addView(chip, Math.min(chipIndex, row.getChildCount()), chipParams);
            }
            if (actions.getParent() == null) {
                parent.addView(actions, Math.min(actionIndex, parent.getChildCount()), actionParams);
            }
        }
    }

    static int timestampInset(int timeRight, int rowLeft) {
        return Math.max(0, timeRight - rowLeft);
    }

    // Logical coordinates within the quick-actions row (start to end, including RTL).
    record ActionSpan(int start, int end) {}

    /**
     * Find space immediately after the leading action buttons. A trailing More videos
     * button limits that space; when hidden, the title can extend to the row's end.
     */
    @Nullable
    static ActionSpan actionGap(int rowWidth, int gap, int minimum, List<ActionSpan> controls) {
        if (controls.isEmpty() || rowWidth <= 0) return null;
        List<ActionSpan> sorted = new ArrayList<>(controls);
        sorted.sort(Comparator.comparingInt(ActionSpan::start));
        int end = 0;
        boolean seenControl = false;
        for (ActionSpan control : sorted) {
            int start = Math.max(0, control.start());
            int right = Math.min(rowWidth, control.end());
            if (right <= start) continue;
            if (seenControl && start - end - 2 * gap >= minimum) {
                return new ActionSpan(end + gap, start - gap);
            }
            end = Math.max(end, right);
            seenControl = true;
        }
        if (!seenControl || rowWidth - end - gap < minimum) return null;
        return new ActionSpan(end + gap, rowWidth);
    }

    /**
     * Collect occupied intervals, not the bounds of the match-parent Litho wrapper.
     * If a virtual accessibility tree cannot be inspected, do not assume its space is empty.
     */
    private static final class ActionBounds {
        final View row;
        final int[] rowScreen = new int[2];
        final int[] location = new int[2];
        final List<ActionSpan> spans = new ArrayList<>();
        final boolean rtl;
        int remainingNodes = 128;

        ActionBounds(View row) {
            this.row = row;
            row.getLocationOnScreen(rowScreen);
            rtl = row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        }

        void add(Rect bounds) {
            int left = Math.max(0, bounds.left - rowScreen[0]);
            int right = Math.min(row.getWidth(), bounds.right - rowScreen[0]);
            if (right <= left) return;
            spans.add(rtl ? new ActionSpan(row.getWidth() - right, row.getWidth() - left)
                          : new ActionSpan(left, right));
        }

        void add(View view) {
            Rect bounds = new Rect();
            if (!view.getLocalVisibleRect(bounds)) return;
            view.getLocationOnScreen(location);
            bounds.offset(location[0], location[1]);
            add(bounds);
        }

        boolean collect(View view) {
            if (!view.isShown() || view.getAlpha() == 0 || view.getWidth() == 0
                    || view.getHeight() == 0) return true;
            if (--remainingNodes < 0) return false;
            int before = spans.size();
            if (view instanceof ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (!collect(group.getChildAt(i))) return false;
                }
            }
            // Litho may draw buttons on a single host and expose them as virtual views.
            // Query that host only if the real view hierarchy did not already expose its controls.
            if (spans.size() == before && view.getAccessibilityNodeProvider() != null) {
                if (Build.VERSION.SDK_INT < 34 || !collectVirtual(view)) {
                    // A narrow opaque host is safe to reserve in full; a full-width one
                    // will leave no gap, so we fall back to the above-time layout.
                    add(view);
                }
            }
            if (spans.size() == before && (view.isClickable() || view.isLongClickable()
                    || !(view instanceof ViewGroup))) {
                add(view);
            }
            return true;
        }

        @android.annotation.TargetApi(34)
        boolean collectVirtual(View view) {
            int before = spans.size();
            try {
                AccessibilityNodeInfo info = view.createAccessibilityNodeInfo();
                if (info != null) {
                    info.setQueryFromAppProcessEnabled(view, true);
                    if (collectNode(info) && spans.size() > before) return true;
                }
            } catch (RuntimeException ignored) {
                // Some hosts do not support direct queries.
            }
            spans.subList(before, spans.size()).clear();
            return false;
        }

        boolean collectNode(AccessibilityNodeInfo info) {
            if (--remainingNodes < 0) return false;
            if (!info.isVisibleToUser()) return true;
            int before = spans.size();
            for (int i = 0; i < info.getChildCount(); i++) {
                AccessibilityNodeInfo child = info.getChild(i);
                if (child == null || !collectNode(child)) return false;
            }
            if (spans.size() == before && (info.isClickable() || info.isLongClickable()
                    || info.getChildCount() == 0)) {
                Rect rect = new Rect();
                info.getBoundsInScreen(rect);
                add(rect);
            }
            return true;
        }
    }

    private static final class ActionSlot {
        final View actions;
        final View chip;
        final ViewGroup home;
        final int index;
        final ViewGroup.LayoutParams chipParams;
        final FrameLayout host;
        final FrameLayout slot;
        final ViewGroup.MarginLayoutParams margins;
        final int gap;
        final int[] rowLocation = new int[2];
        final int[] hostLocation = new int[2];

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
            index = home.indexOfChild(chip);
            chipParams = chip.getLayoutParams();
            slot = new FrameLayout(host.getContext());
            gap = Dim.dp8;
        }

        void update() {
            if (chip.getVisibility() != View.VISIBLE) {
                remove();
                return;
            }
            ActionBounds bounds = new ActionBounds(actions);
            ActionSpan space = bounds.collect(actions)
                    ? actionGap(actions.getWidth(), gap, Dim.dp16 * 6, bounds.spans) : null;
            if (space == null) {
                // Never cover an unknown or crowded action row. Keep the title above time.
                remove();
                return;
            }

            actions.getLocationInWindow(rowLocation);
            host.getLocationInWindow(hostLocation);
            int start = rowLocation[0] - hostLocation[0];
            int width = space.end() - space.start();
            int x = bounds.rtl ? start + actions.getWidth() - space.end() : start + space.start();
            int y = rowLocation[1] - hostLocation[1];
            int height = actions.getHeight();
            if (x < 0 || x + width > host.getWidth()) {
                remove();
                return;
            }
            if (y < 0 || y + height > host.getHeight()) {
                remove();
                return;
            }

            if (slot.getParent() == null) {
                host.addView(slot, new FrameLayout.LayoutParams(width, height));
                home.removeView(chip);
                slot.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL));
            }
            ViewGroup.LayoutParams params = slot.getLayoutParams();
            if (params.width != width || params.height != height) {
                params.width = width;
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
        }
    }
}

