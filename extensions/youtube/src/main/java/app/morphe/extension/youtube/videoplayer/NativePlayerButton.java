/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.videoplayer;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewStub;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;

/**
 * YouTube still looks up its controls by id, uses them as layout anchors and animates them.
 * Leave them in their original parents and draw the live control in the user's chosen slot.
 */
@SuppressLint("ViewConstructor")
final class NativePlayerButton extends View implements ViewTreeObserver.OnGlobalLayoutListener {
    private final ViewGroup controls;
    private final int sourceId;
    private final int alternativeId;
    private final int switchId;
    @Nullable
    private View source;
    @Nullable
    private View target;

    NativePlayerButton(ViewGroup controls, PlayerButton button) {
        super(controls.getContext());
        this.controls = controls;
        sourceId = ResourceUtils.getIdentifier(ResourceType.ID, switch (button) {
            case NATIVE_AUTOPLAY -> "autonav_toggle";
            case CAPTIONS -> "player_subtitle_button";
            case CAST -> "media_route_button";
            case SETTINGS -> "player_overflow_button";
            default -> throw new IllegalArgumentException(button.name());
        });
        alternativeId = button == PlayerButton.CAST
                ? ResourceUtils.getIdentifier(ResourceType.ID, "player_mdx_entry_point_button") : 0;
        switchId = button == PlayerButton.NATIVE_AUTOPLAY
                ? ResourceUtils.getIdentifier(ResourceType.ID, "autonav_toggle_button") : 0;
        setFocusable(true);
        setOnClickListener(v -> {
            if (target != null) target.performClick();
        });
        setOnLongClickListener(v -> target != null && target.performLongClick());
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // Captions and Cast can be inserted or replaced after the player is created.
        getViewTreeObserver().addOnGlobalLayoutListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnGlobalLayoutListener(this);
        super.onDetachedFromWindow();
    }

    @Override
    public void onGlobalLayout() {
        View original = sourceId == 0 ? null : controls.findViewById(sourceId);
        if (alternativeId != 0 && (original == null || !original.isShown())) {
            original = controls.findViewById(alternativeId);
        }
        if (original == null || original instanceof ViewStub) {
            source = target = null;
            return;
        }
        View action = switchId == 0 ? original : original.findViewById(switchId);
        if (action == null || original.getWidth() == 0) return;
        source = original;
        target = action;

        // Keep the measured size for drawing, but release its space to the next top button.
        if (original.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params
                && params.getMarginStart() != -original.getWidth()) {
            params.setMarginStart(-original.getWidth());
            original.setLayoutParams(params);
        }
        original.setTranslationY(-controls.getHeight() - original.getHeight());
        original.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        action.setFocusable(false);
    }

    boolean isAvailable() {
        if (target == null || !target.isShown() || source == null) return false;
        setEnabled(target.isEnabled());
        setLongClickable(target.isLongClickable());
        if (!TextUtils.equals(getContentDescription(), target.getContentDescription())) {
            setContentDescription(target.getContentDescription());
            invalidate();
        }
        if (source.isDirty() || target.isDirty()) invalidate();
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (target == null) return;
        info.setClassName(target.getAccessibilityClassName());
        if (target instanceof Checkable toggle) {
            info.setCheckable(true);
            info.setChecked(toggle.isChecked());
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return PlayerOverlayButton.acceptsTouch(this, event) && super.dispatchTouchEvent(event);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (source == null || source.getWidth() == 0 || source.getHeight() == 0) return;
        final int size = Math.min(PlayerOverlayButton.BUTTON_SIZE, Math.min(getWidth(), getHeight()));
        final float scale = (float) size / Math.max(source.getWidth(), source.getHeight());
        final int save = canvas.save();
        canvas.translate((getWidth() - source.getWidth() * scale) / 2,
                (getHeight() - source.getHeight() * scale) / 2);
        canvas.scale(scale, scale);
        source.draw(canvas);
        canvas.restoreToCount(save);
    }
}
