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

    // Values owned by YouTube before temporarily relocating the native control.
    private float originalTranslationY;
    private float relocatedTranslationY;
    private int originalAccessibility;
    private int originalFocusability;
    @Nullable
    private ViewGroup.MarginLayoutParams relocatedMargins;
    private int originalMarginStart;
    private int originalLeftMargin;
    private int originalRightMargin;
    private boolean originalRelativeMargins;
    private int relocatedMarginStart;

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
        setEnabled(false);
        setOnClickListener(v -> {
            if (isAvailable() && target.isEnabled()) target.performClick();
        });
        setOnLongClickListener(v -> isAvailable() && target.isEnabled() && target.performLongClick());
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
        clearBinding();
        super.onDetachedFromWindow();
    }

    @Override
    public void onGlobalLayout() {
        View original = sourceId == 0 ? null : controls.findViewById(sourceId);
        if (alternativeId != 0 && (original == null || !original.isShown())) {
            original = controls.findViewById(alternativeId);
        }
        if (original == null || original instanceof ViewStub) {
            clearBinding();
            return;
        }
        View action = switchId == 0 ? original : original.findViewById(switchId);
        if (action == null || original.getWidth() == 0 || original.getHeight() == 0) {
            clearBinding();
            return;
        }
        if (source != original || target != action) {
            clearBinding();
            source = original;
            target = action;
            originalTranslationY = original.getTranslationY();
            originalAccessibility = original.getImportantForAccessibility();
            originalFocusability = action.getFocusable();
        }

        // Keep the measured size for drawing, but release its space to the next top button.
        if (original.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params) {
            // The app may replace the layout params or change the start margin in place.
            if (relocatedMargins != params || params.getMarginStart() != relocatedMarginStart) {
                relocatedMargins = params;
                originalRelativeMargins = params.isMarginRelative();
                originalMarginStart = params.getMarginStart();
                originalLeftMargin = params.leftMargin;
                originalRightMargin = params.rightMargin;
            }
            relocatedMarginStart = -original.getWidth();
            if (params.getMarginStart() != relocatedMarginStart) {
                params.setMarginStart(relocatedMarginStart);
                original.setLayoutParams(params);
            }
        } else {
            relocatedMargins = null;
        }
        relocatedTranslationY = -controls.getHeight() - original.getHeight();
        if (original.getTranslationY() != relocatedTranslationY) {
            original.setTranslationY(relocatedTranslationY);
        }
        if (original.getImportantForAccessibility() != IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) {
            original.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        if (action.isFocusable()) action.setFocusable(false);
    }

    /**
     * Release the old binding before it disappears, changes action child, or is replaced.
     * Restore only layout values that this proxy still owns.
     */
    private void clearBinding() {
        View previousSource = source;
        View previousTarget = target;
        if (previousSource == null && previousTarget == null) return;
        source = target = null;
        if (previousSource != null) {
            if (relocatedMargins != null && previousSource.getLayoutParams() == relocatedMargins
                    && relocatedMargins.getMarginStart() == relocatedMarginStart) {
                if (originalRelativeMargins) {
                    relocatedMargins.setMarginStart(originalMarginStart);
                } else {
                    // Clear the start override and restore the physical margins.
                    relocatedMargins.setMarginStart(Integer.MIN_VALUE);
                    relocatedMargins.leftMargin = originalLeftMargin;
                    relocatedMargins.rightMargin = originalRightMargin;
                }
                previousSource.setLayoutParams(relocatedMargins);
            }
            if (previousSource.getTranslationY() == relocatedTranslationY) {
                previousSource.setTranslationY(originalTranslationY);
            }
            if (previousSource.getImportantForAccessibility() == IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) {
                previousSource.setImportantForAccessibility(originalAccessibility);
            }
        }
        relocatedMargins = null;
        if (previousTarget != null && previousTarget.getFocusable() == NOT_FOCUSABLE) {
            previousTarget.setFocusable(originalFocusability);
        }
        setEnabled(false);
        setLongClickable(false);
        setContentDescription(null);
        invalidate();
    }

    private boolean isSourceAvailable() {
        return source != null && source.getWidth() > 0 && source.getHeight() > 0
                && source.isAttachedToWindow() && target != null && target.isAttachedToWindow() && target.isShown();
    }

    private boolean checked;
    private boolean selected;

    boolean isAvailable() {
        // Native controls can be replaced between global layouts, including during menu transitions.
        onGlobalLayout();
        if (!isSourceAvailable()) {
            setEnabled(false);
            setLongClickable(false);
            return false;
        }
        setEnabled(target.isEnabled());
        setLongClickable(target.isLongClickable());
        if (!TextUtils.equals(getContentDescription(), target.getContentDescription())) {
            setContentDescription(target.getContentDescription());
            invalidate();
        }
        boolean currentChecked = target instanceof Checkable toggle && toggle.isChecked();
        boolean currentSelected = target.isSelected();
        if (checked != currentChecked || selected != currentSelected || source.isDirty() || target.isDirty()) {
            checked = currentChecked;
            selected = currentSelected;
            invalidate();
        }
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(@NonNull AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (!isSourceAvailable()) return;
        info.setClassName(target.getAccessibilityClassName());
        if (target instanceof Checkable toggle) {
            info.setCheckable(true);
            info.setChecked(toggle.isChecked());
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // Only reject a new gesture. Always deliver UP/CANCEL for a gesture already accepted.
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                && (!isAvailable() || !isEnabled() || !PlayerOverlayButton.acceptsTouch(this, event))) {
            return false;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        if (!isSourceAvailable()) return;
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
