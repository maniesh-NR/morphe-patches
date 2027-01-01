/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6339
 * https://github.com/MorpheApp/morphe-patches/pull/6359
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.videoplayer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;

import androidx.annotation.Nullable;

import com.google.android.libraries.youtube.common.ui.TouchImageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.shared.ui.ViewDirection;
import app.morphe.extension.youtube.videoplayer.PlayerButtonsLayout.Edge;

/**
 * Top row and optional side columns attached to one player controls layout.
 */
public final class PlayerTopButtons {

    record Button(PlayerButton id, View view, BooleanSupplier isEnabled) {
    }

    /**
     * Every player layout has its own row, all with the same id.
     */
    private static final int ROW_ID = View.generateViewId();

    private static final int CONTROLS_ID = ResourceUtils.getIdentifier(ResourceType.ID, "controls_layout");
    /**
     * Containers of the app for buttons that are only shown sometimes, such as captions and cast.
     */
    private static final int BUTTON_CONTAINER_ID =
            ResourceUtils.getIdentifier(ResourceType.ID, "player_additional_view_container");
    private static final int ADS_BUTTON_CONTAINER_ID =
            ResourceUtils.getIdentifier(ResourceType.ID, "ads_additional_view_container");
    private static final int ICON_PADDING = ResourceUtils.getDimensionPixelSize(
            "controls_overlay_action_button_padding");

    private PlayerTopButtons() {
    }

    /**
     * Injection point for relocated native top controls. Do not wait for the fullscreen
     * button: YouTube may inflate its bottom controls only after playback has started.
     */
    @SuppressWarnings("unused")
    public static void initializeTopButton(View controlsView) {
        try {
            if (!(controlsView instanceof RelativeLayout controls)) return;
            for (PlayerButton id : PlayerButtonsLayout.current().nativeButtonsNeedingPlacement(false)) {
                if (!id.isTurnedOn()) continue;
                PlayerControlsVisibility.setControls(controls);
                getRow(controls).addNativeButton(controls, id);
            }
        } catch (Exception ex) {
            Logger.printException(() -> "Failed to initialize native top controls", ex);
        }
    }

    /**
     * Places a button that is at the top by default. The bottom bar is inflated later.
     *
     * @param controlsView Root view of the player controls.
     * @param isEnabled    If the button is shown together with the other player controls.
     * @return The button, with the icon of {@link PlayerButton#iconBaseName}.
     *         Not added to the player if it is turned off.
     */
    public static ImageView add(View controlsView,
                                PlayerButton id,
                                BooleanSupplier isEnabled,
                                View.OnClickListener onClickListener,
                                @Nullable View.OnLongClickListener onLongClickListener) {
        Utils.verifyOnMainThread();

        PlayerControlsVisibility.setControls(controlsView);

        ImageView view = new TouchImageView(controlsView.getContext()) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                return PlayerOverlayButton.acceptsTouch(this, event) && super.dispatchTouchEvent(event);
            }
        };
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setFocusable(true);
        view.setImageResource(id.getIconId());
        if (id.hasAppIcons()) {
            view.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        }
        PlayerIcons.setClickListeners(view, onClickListener, onLongClickListener);

        // If all buttons are off, the player has no row and the title keeps its margin.
        if (!id.isTurnedOn()) return view;

        Row row = getRow((RelativeLayout) controlsView);
        Button button = new Button(id, view, isEnabled);
        if (PlayerButtonsLayout.current().edgeOf(id) == Edge.BOTTOM) {
            row.bottomButtons.add(button);
        } else {
            row.addButton(button);
        }
        return view;
    }

    /**
     * Moves a bottom button to the top or to a side.
     *
     * @param sourceButton Button of the app at the bottom of the player.
     * @return If the player has a top to add the button to.
     */
    static boolean addFromBottom(View sourceButton, Button button) {
        RelativeLayout controls = findControls(sourceButton);
        if (controls == null) return false;

        getRow(controls).addButton(button);
        return true;
    }

    /**
     * The bottom of the player is created after the top, so its buttons wait in the row of the player.
     *
     * @param sourceButton Button of the app at the bottom of the player.
     * @return Buttons that were moved to the bottom, which the caller adds there.
     */
    static List<Button> takeBottomButtons(View sourceButton) {
        RelativeLayout controls = findControls(sourceButton);
        Row row = controls == null ? null : controls.findViewById(ROW_ID);
        if (row == null) return Collections.emptyList();

        List<Button> buttons = new ArrayList<>(row.bottomButtons);
        row.bottomButtons.clear();
        return buttons;
    }

    @Nullable
    static RelativeLayout findControls(View view) {
        for (ViewParent parent = view.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof RelativeLayout layout && layout.getId() == CONTROLS_ID) {
                return layout;
            }
        }
        return null;
    }

    private static Row getRow(RelativeLayout controls) {
        Row row = controls.findViewById(ROW_ID);
        if (row == null) {
            row = new Row(controls);
            controls.addView(row, createRowParams());
        }
        return row;
    }

    private static RelativeLayout.LayoutParams createRowParams() {
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Dim.dp2;
        params.alignWithParent = true;
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(RelativeLayout.START_OF, ResourceUtils.getIdentifierOrThrow(
                ResourceType.ID, "music_app_deeplink_button"));
        return params;
    }

    /**
     * @return Background of the buttons the app has in the player.
     */
    static int getButtonBackgroundId(Context context) {
        TypedValue background = new TypedValue();
        context.getTheme().resolveAttribute(ResourceUtils.getIdentifierOrThrow(
                ResourceType.ATTR, "ytPlayerOverlayButtonBackground"), background, true);
        return background.resourceId;
    }

    /**
     * Button of the app at the top.
     *
     * @param container Container of the app the button is in, or null if it is in no container.
     * @param center    Distance from the edge of the player to the center of the button, before it is moved.
     */
    private record AppButton(View view, @Nullable ViewGroup container, float center, int width) {
        /**
         * @return If the button is more than an icon, such as a button with text, and needs its width.
         */
        boolean isWide() {
            return width > PlayerOverlayButton.BUTTON_SIZE;
        }
    }

    private static int insertionIndex(List<Button> buttons, PlayerButton id) {
        PlayerButtonsLayout layout = PlayerButtonsLayout.current();
        final int position = layout.indexOf(id);
        int index = 0;
        while (index < buttons.size() && layout.indexOf(buttons.get(index).id) < position) index++;
        return index;
    }

    private static int updateVisibility(List<Button> buttons) {
        int shown = 0;
        for (Button button : buttons) {
            final boolean enabled = button.isEnabled.getAsBoolean();
            button.view.setVisibility(enabled ? View.VISIBLE : View.GONE);
            if (enabled) shown++;
        }
        return shown;
    }

    /**
     * A short column wraps just its buttons, leaving gestures above and below it to the player.
     * When the player is short, scroll between the two rows instead of shrinking tap targets.
     */
    @SuppressLint("ViewConstructor")
    private static final class Column extends ScrollView {
        private final List<Button> buttons = new ArrayList<>();
        private final LinearLayout content;

        Column(RelativeLayout controls, Edge edge) {
            super(controls.getContext());
            content = new LinearLayout(getContext());
            content.setOrientation(LinearLayout.VERTICAL);
            addView(content);
            setVisibility(GONE);
            setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);

            final int size = PlayerOverlayButton.BUTTON_SIZE;
            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                    size, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = params.bottomMargin = size + Dim.dp8;
            // Left and right always refer to the physical edges, including for RTL locales.
            params.addRule(edge == Edge.LEFT ? RelativeLayout.ALIGN_PARENT_LEFT : RelativeLayout.ALIGN_PARENT_RIGHT);
            params.addRule(RelativeLayout.CENTER_VERTICAL);
            controls.addView(this, params);
        }

        void addButton(Button button) {
            final int index = insertionIndex(buttons, button.id);
            buttons.add(index, button);
            final int size = PlayerOverlayButton.BUTTON_SIZE;
            if (button.view instanceof ImageView) {
                button.view.setPadding(ICON_PADDING, ICON_PADDING, ICON_PADDING, ICON_PADDING);
            }
            content.addView(button.view, index, new LinearLayout.LayoutParams(size, size));
        }

        void follow(View source) {
            final boolean shown = source.getVisibility() == VISIBLE && updateVisibility(buttons) > 0;
            setVisibility(shown ? VISIBLE : GONE);
            setAlpha(source.getAlpha());
        }
    }

    @SuppressLint("ViewConstructor")
    private static final class Row extends LinearLayout implements ViewTreeObserver.OnPreDrawListener {
        private final List<Button> buttons = new ArrayList<>();
        private final List<Button> bottomButtons = new ArrayList<>();
        private final EnumMap<Edge, Column> columns = new EnumMap<>(Edge.class);
        private final EnumSet<PlayerButton> nativeButtons = EnumSet.noneOf(PlayerButton.class);
        /**
         * Settings button of the app. The app fades the player controls one by one,
         * and the row fades together with this button.
         */
        private final View sourceButton;
        private final View title;
        /**
         * Button of the app at the other end of the top.
         */
        @Nullable
        private final View collapseButton;
        private final int buttonBackgroundId;
        private int buttonWidth = PlayerOverlayButton.BUTTON_SIZE;
        /**
         * Buttons of the app that are moved, from the edge of the player. Empty if all buttons fit.
         */
        private final List<AppButton> appButtons = new ArrayList<>();

        Row(View controlsView) {
            super(controlsView.getContext());
            sourceButton = Objects.requireNonNull(
                    Utils.getChildViewByResourceName(controlsView, "player_overflow_button"));
            title = Objects.requireNonNull(
                    Utils.getChildViewByResourceName(controlsView, "player_video_heading"));
            collapseButton = Utils.getChildViewByResourceName(controlsView, "player_collapse_button");
            buttonBackgroundId = getButtonBackgroundId(getContext());

            setId(ROW_ID);
            // If the buttons do not fit, the first ones are cut off and not the ones next to the app buttons.
            setGravity(Gravity.END);
            setVisibility(GONE);
        }

        void addNativeButton(RelativeLayout controls, PlayerButton id) {
            if (nativeButtons.contains(id)) return;
            NativePlayerButton button = new NativePlayerButton(controls, id);
            addButton(new Button(id, button, button::isAvailable));
            nativeButtons.add(id);
        }

        /**
         * Gives the button the same look as the buttons the app has at the top.
         */
        void addButton(Button button) {
            View view = button.view;
            view.setId(View.generateViewId());
            view.setBackgroundResource(buttonBackgroundId);
            Edge edge = PlayerButtonsLayout.current().edgeOf(button.id);
            if (edge.isVertical()) {
                columns.computeIfAbsent(edge, side -> new Column((RelativeLayout) getParent(), side))
                        .addButton(button);
                return;
            }
            final int index = insertionIndex(buttons, button.id);
            buttons.add(index, button);
            setIconPadding(view);
            addView(view, index, new LayoutParams(buttonWidth, PlayerOverlayButton.BUTTON_SIZE));
        }

        private void setIconPadding(View view) {
            // Text needs the whole width.
            if (!(view instanceof ImageView)) return;

            final int iconSize = PlayerOverlayButton.BUTTON_SIZE - 2 * ICON_PADDING;
            final int horizontal = Math.max(0, (buttonWidth - iconSize) / 2);
            view.setPadding(horizontal, ICON_PADDING, horizontal, ICON_PADDING);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnPreDrawListener(this);
        }

        @Override
        protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnPreDrawListener(this);
            super.onDetachedFromWindow();
        }

        @Override
        public boolean onPreDraw() {
            for (Column column : columns.values()) column.follow(sourceButton);
            setVisibility(sourceButton.getVisibility());
            setAlpha(sourceButton.getAlpha());

            if (getVisibility() == VISIBLE) {
                final int shownButtons = updateVisibility(buttons);
                final int appButtonsShift = updateSpacing(shownButtons);
                updateTitleMargin(shownButtons * buttonWidth - appButtonsShift);
            }
            return true;
        }

        /**
         * Moves all buttons of the top closer together if they would cover the button at the other end.
         * The buttons of the app are only moved, as the app lays them out by itself.
         *
         * @return How far the row moved into the space of the app buttons.
         */
        private int updateSpacing(int shownButtons) {
            // Without a right edge the row is not laid out yet.
            if (getRight() == 0 || !(getParent() instanceof ViewGroup controls)) return 0;

            final boolean isRightToLeft = ViewDirection.isRightToLeft(this);
            final int rowEnd = isRightToLeft ? getLeft() : controls.getWidth() - getRight();
            int available = controls.getWidth();
            // A view that is gone keeps the width of its last layout.
            if (collapseButton != null && collapseButton.isAttachedToWindow()
                    && collapseButton.getVisibility() != GONE) {
                available -= collapseButton.getWidth();
            }

            final boolean fits = rowEnd + shownButtons * PlayerOverlayButton.BUTTON_SIZE <= available;
            for (AppButton button : appButtons) {
                // Moving a button back and forth would draw the player again and again.
                if (!fits && button.view.getVisibility() == VISIBLE) continue;
                button.view.setTranslationX(0);
                if (fits && button.container != null) button.container.setTranslationX(0);
            }
            appButtons.clear();
            if (fits) {
                setTranslationX(0);
                setButtonWidth(PlayerOverlayButton.BUTTON_SIZE);
                return 0;
            }
            findAppButtons(controls, isRightToLeft, rowEnd);

            float end = rowEnd;
            float space = available - rowEnd;
            float slots = shownButtons;
            if (!appButtons.isEmpty()) {
                // The button at the edge keeps its place, so only half of it takes part.
                end = appButtons.get(0).center;
                space = available - end;
                float part = 0.5f;
                for (AppButton button : appButtons) {
                    if (button.isWide()) {
                        space -= part * button.width;
                    } else {
                        slots += part;
                    }
                    part = 1;
                }
            }
            final int width = Math.min(PlayerOverlayButton.BUTTON_SIZE, (int) (space / slots));
            if (width <= 0) return 0;

            final int direction = isRightToLeft ? -1 : 1;
            ViewGroup movedContainer = null;
            for (int i = 0; i < appButtons.size(); i++) {
                AppButton button = appButtons.get(i);
                final float halfWidth = (button.isWide() ? button.width : width) / 2f;
                final float center = i == 0 ? end : end + halfWidth;
                float translation = direction * (button.center - center);
                end = center + halfWidth;

                if (button.container != null) {
                    // A container cuts off what is outside it, so it moves with its button closest to the edge.
                    if (button.container != movedContainer) {
                        movedContainer = button.container;
                        movedContainer.setTranslationX(translation);
                    }
                    translation -= movedContainer.getTranslationX();
                }
                button.view.setTranslationX(translation);
            }

            final int shift = (int) (rowEnd - end);
            setTranslationX(direction * shift);
            setButtonWidth(width);
            return shift;
        }

        /**
         * Finds the shown buttons of the app between the row and the edge of the player, from the edge.
         */
        private void findAppButtons(ViewGroup controls, boolean isRightToLeft, int rowEnd) {
            for (int i = 0; i < controls.getChildCount(); i++) {
                View view = controls.getChildAt(i);
                if (view == this || view instanceof Column || view.getVisibility() != VISIBLE || view.getWidth() == 0
                        || view.getY() + view.getHeight() <= 0 || view.getTop() >= PlayerOverlayButton.BUTTON_SIZE / 2) continue;

                final int start = isRightToLeft ? view.getRight() : controls.getWidth() - view.getLeft();
                if (start > rowEnd) continue;

                if (!(view instanceof LinearLayout container)
                        || (view.getId() != BUTTON_CONTAINER_ID && view.getId() != ADS_BUTTON_CONTAINER_ID)) {
                    appButtons.add(new AppButton(view, null, start - view.getWidth() / 2f, view.getWidth()));
                    continue;
                }
                for (int j = 0; j < container.getChildCount(); j++) {
                    View button = container.getChildAt(j);
                    if (button.getVisibility() != VISIBLE || button.getWidth() == 0
                            || button.getY() + button.getHeight() <= 0) continue;

                    final int buttonStart = isRightToLeft
                            ? view.getLeft() + button.getRight()
                            : start - button.getLeft();
                    appButtons.add(new AppButton(button, container,
                            buttonStart - button.getWidth() / 2f, button.getWidth()));
                }
            }
            appButtons.sort(Comparator.comparingDouble(AppButton::center));
        }

        /**
         * A narrow button has less space around its icon, and the icon keeps its size.
         */
        private void setButtonWidth(int width) {
            if (width == buttonWidth) return;
            buttonWidth = width;

            for (Button button : buttons) {
                ViewGroup.LayoutParams params = button.view.getLayoutParams();
                params.width = width;
                button.view.setLayoutParams(params);
                setIconPadding(button.view);
            }
        }

        /**
         * The app sets the view the title ends at by itself, so the title can only be kept
         * clear of the row with a margin.
         */
        private void updateTitleMargin(int rowWidth) {
            if (!(title.getLayoutParams() instanceof RelativeLayout.LayoutParams params)) return;

            // In vertical fullscreen the title is below the buttons.
            final int margin = params.getRule(RelativeLayout.BELOW) == 0 ? rowWidth : 0;
            if (params.getMarginEnd() != margin) {
                params.setMarginEnd(margin);
                title.setLayoutParams(params);
            }
        }
    }
}
