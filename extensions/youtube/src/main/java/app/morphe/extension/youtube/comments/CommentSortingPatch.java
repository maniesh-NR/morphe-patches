/*
 * Copyright 2027 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.comments;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static app.morphe.extension.shared.StringRef.str;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.protobuf.MessageLite;
import com.google.protobuf.ByteString;

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.youtube.comments.CommentPage.Order;
import app.morphe.extension.youtube.patches.FeedCardLayoutPatch;
import app.morphe.extension.youtube.patches.VideoInformation;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.shared.EngagementPanel;

@SuppressWarnings("unused")
public final class CommentSortingPatch {
    private static final int SUBHEADER = ResourceUtils.getIdentifier(ResourceType.ID, "panel_subheader");
    private static final int PANEL_CONTENT = ResourceUtils.getIdentifier(ResourceType.ID, "panel_content");
    private static final int OVERLAY = ResourceUtils.getIdentifier(ResourceType.ID, "content_overlay");
    private static final String TAG = "morphe_comment_sort_row";
    private static final Map<ByteString, String> cardCommands = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ByteString, String> eldest) {
            return size() > 1024;
        }
    };
    @Nullable
    private static String tappedCard;
    private static long tappedAt;
    private static final Map<EngagementPanel.Panel, String> cards = new WeakHashMap<>();
    private static final Map<Object, String> registeredCards = new WeakHashMap<>();
    @Nullable
    private static Object pendingController;
    @Nullable
    private static String pendingCard;

    private static boolean enabled() {
        return Settings.COMMENT_SORT.get() || Settings.COMMENT_SORT_POSTS_AND_FEED.get();
    }

    /** Feed layouts may use a native server command with a different continuation format. */
    public static synchronized void rememberCardCommand(String video, byte[] command) {
        if (Settings.COMMENT_SORT_POSTS_AND_FEED.get() || Settings.COMMENT_SORT.get()) {
            ByteString key = ByteString.copyFrom(command);
            String previous = cardCommands.get(key);
            cardCommands.put(key, previous == null || previous.equals(video) ? video : "");
        }
    }

    /** Injection point. The exact command of the button that is being dispatched. */
    public static synchronized void onButtonCommand(@Nullable MessageLite command) {
        tappedCard = null;
        if (!enabled() || command == null) return;
        try {
            byte[] bytes = command.toByteArray();
            String video = cardCommands.get(ByteString.copyFrom(bytes));
            if (video == null) video = CommentTarget.cardVideo(bytes);
            if (video != null) {
                tappedCard = video;
                tappedAt = SystemClock.uptimeMillis();
                pendingCard = video;
                Logger.printInfo(() -> "Comment sorting captured card button command");
            }
        } catch (Exception ex) {
            Logger.printException(() -> "Comment button command failure", ex);
        }
    }

    /** Injection point. Registration can consume the renderer before the show command reaches the controller. */
    public static synchronized void onPanelRegistered(Object controller, @Nullable MessageLite renderer) {
        if (!enabled() || renderer == null) return;
        try {
            String video = CommentTarget.cardRenderer(renderer.toByteArray());
            if (video == null) return;
            registeredCards.put(controller, video);
            if (pendingController == controller && (!video.isEmpty() || pendingCard == null)) pendingCard = video;
            Logger.printDebug(() -> "Comment shortcut renderer registered: " + (video.isEmpty() ? "unresolved" : "resolved"));
        } catch (Exception ex) {
            Logger.printException(() -> "Comment panel registration failure", ex);
        }
    }

    /** Injection point. Capture the actual panel command rather than the last laid out card. */
    public static synchronized void onPanelCommand(Object controller, @Nullable MessageLite command) {
        if (!enabled()) return;
        pendingController = controller;
        String registered = registeredCards.remove(controller);
        // If a feed controller opens a panel with an unreadable token, never use the player ID.
        boolean feed = controller == FeedCardLayoutPatch.getFeedPanelController();
        String tapped = SystemClock.uptimeMillis() - tappedAt < 3000 ? tappedCard : null;
        pendingCard = tapped != null ? tapped : registered != null ? registered : feed ? "" : null;
        try {
            if (command != null) {
                String video = CommentTarget.cardVideo(command.toByteArray());
                if (video != null && (!video.isEmpty() || pendingCard == null)) pendingCard = video;
            }
        } catch (Exception ex) {
            Logger.printException(() -> "Comment panel command failure", ex);
        }
    }

    /** Injection point. The controller opens the panel after setting up its header. */
    public static void onPanelHeaderSetUp(View panel) {
        if (panel == null || SUBHEADER == 0 || !enabled()) return;
        panel.post(() -> {
            try {
                setUp(panel);
            } catch (Exception ex) {
                Logger.printException(() -> "Comment sorting header failure", ex);
            }
        });
    }

    private static synchronized void setUp(View panel) {
        if (!(panel.findViewById(SUBHEADER) instanceof ViewGroup header)) return;
        EngagementPanel.Panel current = EngagementPanel.getLastOpenedPanel();
        if (current != null && pendingCard != null && ("comment-item-section".equals(current.id())
                || "engagement-panel-comments-section".equals(current.id()))) {
            cards.put(current, pendingCard);
            registeredCards.remove(pendingController);
            pendingCard = null;
            pendingController = null;
            tappedCard = null;
        }
        CommentTarget target = current == null ? null : CommentTarget.resolve(current.id(),
                VideoInformation.getRegularPlayerVideoId(), cards.get(current),
                Settings.COMMENT_SORT.get(), Settings.COMMENT_SORT_POSTS_AND_FEED.get());
        if (header.findViewWithTag(TAG) instanceof SortRow old) {
            if (old.panel == current && old.target.equals(target)) {
                header.setVisibility(View.VISIBLE);
                return;
            }
            // A new panel without a subheader hides the preceding row but leaves it attached.
            final boolean hidden = header.getVisibility() != View.VISIBLE;
            old.restore(header);
            if (hidden) header.setVisibility(View.GONE);
        }
        if (target == null || header.getChildCount() > 1 || header.getLayoutParams().height == 0) return;

        // YouTube hides the subheader without clearing the preceding panel's child.
        View nativeBar = header.getVisibility() == View.VISIBLE ? header.getChildAt(0) : null;
        if (nativeBar == null) header.removeAllViews();
        SortRow row = new SortRow(panel, current, target, nativeBar, header.getVisibility());
        if (nativeBar != null) {
            header.removeView(nativeBar);
            row.addView(nativeBar, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        }
        row.addButtons();
        header.addView(row, MATCH_PARENT, WRAP_CONTENT);
        header.setVisibility(View.VISIBLE);
    }

    // The header and panel_content are siblings in both the regular and the layered sheet.
    // The content overlay has the same bounds as the list, excluding the composer.
    @Nullable
    private static FrameLayout content(View header) {
        for (View view = header; view.getParent() instanceof ViewGroup parent; view = parent) {
            if (parent.findViewById(PANEL_CONTENT) instanceof FrameLayout frame && frame.isShown()) {
                if (frame.findViewById(OVERLAY) instanceof FrameLayout overlay && overlay.getChildCount() == 0) {
                    return overlay;
                }
                return frame;
            }
        }
        return null;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class SortRow extends LinearLayout {
        private final View root;
        private final EngagementPanel.Panel panel;
        private final CommentTarget target;
        @Nullable
        private final View nativeBar;
        @Nullable
        private final ViewGroup.LayoutParams originalParams;
        private final int originalVisibility;
        private final LinearLayout buttons;
        @Nullable
        private SortedComments results;

        SortRow(View root, EngagementPanel.Panel panel, CommentTarget target,
                @Nullable View nativeBar, int visibility) {
            super(root.getContext());
            this.root = root;
            this.panel = panel;
            this.target = target;
            this.nativeBar = nativeBar;
            originalParams = nativeBar == null ? null : nativeBar.getLayoutParams();
            originalVisibility = visibility;
            setTag(TAG);
            setGravity(Gravity.CENTER_VERTICAL);
            buttons = new LinearLayout(getContext());
            buttons.setGravity(Gravity.CENTER_VERTICAL);
        }

        void addButtons() {
            if (nativeBar == null) {
                chip(Order.TOP, str("morphe_comment_sort_top"));
                chip(Order.NEWEST, str("morphe_comment_sort_newest"));
            }
            chip(Order.POPULAR, str("morphe_comment_sort_popular"));
            chip(Order.OLDEST, str("morphe_comment_sort_oldest"));
            HorizontalScrollView scroll = new HorizontalScrollView(getContext());
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.addView(buttons);
            // Keep room for the native scrolling chips even at large font sizes.
            addView(scroll, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
            highlight(Order.TOP);
        }

        private void chip(Order order, String title) {
            Context context = getContext();
            TextView chip = new TextView(context);
            chip.setText(title);
            chip.setTag(order);
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(14);
            chip.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
            final int padding = dp(context, 10);
            chip.setPadding(padding, 0, padding, 0);
            chip.setOnClickListener(v -> select(order));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(WRAP_CONTENT, dp(context, 34));
            final int margin = dp(context, 4);
            params.setMargins(margin, margin, margin, margin);
            buttons.addView(chip, params);
        }

        private void highlight(Order order) {
            final int fg = ThemeUtils.getAppForegroundColor();
            for (int i = 0; i < buttons.getChildCount(); i++) {
                TextView chip = (TextView) buttons.getChildAt(i);
                final boolean selected = chip.getTag() == order;
                chip.setSelected(selected);
                chip.setTextColor(selected ? ThemeUtils.getAppBackgroundColor() : fg);
                GradientDrawable shape = new GradientDrawable();
                shape.setCornerRadius(dp(getContext(), 9));
                shape.setColor(selected ? fg : (fg & 0x00ffffff) | 0x1a000000);
                chip.setBackground(shape);
            }
            if (nativeBar != null) nativeBar.setAlpha(results == null ? 1f : 0.65f);
        }

        private void select(Order order) {
            try {
                final boolean reset = order == Order.TOP || (results != null && results.order == order);
                dismiss();
                if (reset || EngagementPanel.getLastOpenedPanel() != panel) return;
                if (!target.shortcut() && !target.id().equals(VideoInformation.getRegularPlayerVideoId())) return;
                FrameLayout list = content(root);
                if (list == null) {
                    Utils.showSnackbarLong(str("morphe_comment_sort_error"));
                    return;
                }
                results = SortedComments.show(list, target, order, list.getId() == OVERLAY);
                highlight(order);
            } catch (Exception ex) {
                Logger.printException(() -> "Comment sorting failure", ex);
            }
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (results != null && nativeBar != null && event.getActionMasked() == MotionEvent.ACTION_DOWN
                    && event.getX() >= nativeBar.getLeft() && event.getX() < nativeBar.getRight()) {
                dismiss();
            }
            return super.dispatchTouchEvent(event);
        }

        private void dismiss() {
            if (results != null) {
                results.close();
                results = null;
                highlight(Order.TOP);
            }
        }

        private void restore(ViewGroup header) {
            dismiss();
            header.removeView(this);
            if (nativeBar != null) {
                removeView(nativeBar);
                header.addView(nativeBar, originalParams);
            }
            header.setVisibility(originalVisibility);
        }

        @Override
        protected void onDetachedFromWindow() {
            dismiss();
            super.onDetachedFromWindow();
        }
    }
}
