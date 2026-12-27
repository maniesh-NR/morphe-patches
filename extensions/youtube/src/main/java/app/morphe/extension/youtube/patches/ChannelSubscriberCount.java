/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static app.morphe.extension.shared.StringRef.str;

import android.graphics.Paint;
import android.graphics.Rect;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.LineHeightSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.patches.ElementHostsPatch;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.shared.ui.ViewDirection;
import app.morphe.extension.youtube.patches.ghostplay.GhostChannelSearchApi;

/** The name span reserves room beneath the centered native Subscribe button or notification bell. */
final class ChannelSubscriberCount implements LineHeightSpan {
    private static final int ROW_HEIGHT = Dim.dp(68);
    private static final int END_INSET = Dim.dp(16);
    private static final int COUNT_HEIGHT = Dim.dp(14);
    private static final int CACHE_SIZE = 64;

    // Main thread only. Overlay views reference their host, so the values must be weak too.
    private static final Map<ViewGroup, WeakReference<TextView>> overlays = new WeakHashMap<>();
    private static final Map<String, String> counts = Utils.createSizeRestrictedMap(CACHE_SIZE, true);
    private static final Map<String, List<WeakReference<ViewGroup>>> pending = new HashMap<>();

    private final String channelId;

    private ChannelSubscriberCount(String channelId) {
        this.channelId = channelId;
    }

    static CharSequence markName(CharSequence text) {
        String name = VideoInformation.getChannelName();
        String id = VideoInformation.getChannelId();
        // The verification badge can be an inline attachment after the name.
        if (name.isEmpty() || !text.toString().replace("\uFFFC", "").trim().equals(name)
                || !id.startsWith("UC") || id.length() != 24) {
            return text;
        }
        SpannableString marked = new SpannableString(text);
        for (var old : marked.getSpans(0, marked.length(), ChannelSubscriberCount.class)) {
            marked.removeSpan(old);
        }
        marked.setSpan(new ChannelSubscriberCount(id), 0, marked.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return marked;
    }

    @Override
    public void chooseHeight(CharSequence text, int start, int end, int spanstartv, int lineHeight,
                             Paint.FontMetricsInt metrics) {
        final int extra = ROW_HEIGHT - (metrics.descent - metrics.ascent);
        if (extra <= 0) return;
        metrics.ascent -= extra / 2;
        metrics.descent += extra - extra / 2;
        metrics.top = Math.min(metrics.top, metrics.ascent);
        metrics.bottom = Math.max(metrics.bottom, metrics.descent);
    }

    static void onLayout(ViewGroup host) {
        WeakReference<TextView> previous = overlays.remove(host);
        TextView count = previous == null ? null : previous.get();
        if (count != null && count.getParent() != null) {
            // The text host can be nested inside the row that owns the overlay.
            if (count.getTag() instanceof WeakReference<?> owner && owner.get() instanceof ViewGroup row) {
                row.getOverlay().remove(count);
            }
        }
        if (host.getHeight() < ROW_HEIGHT || host.getHeight() > ROW_HEIGHT * 2) return;
        for (CharSequence text : ElementHostsPatch.getTexts(host)) {
            if (!(text instanceof Spanned marked)) continue;
            var names = marked.getSpans(0, marked.length(), ChannelSubscriberCount.class);
            if (names.length == 1 && names[0].channelId.equals(VideoInformation.getChannelId())) {
                names[0].bind(host);
                return;
            }
        }
    }

    private void bind(ViewGroup host) {
        String value = counts.get(channelId);
        if (value == null) {
            List<WeakReference<ViewGroup>> waiting = pending.get(channelId);
            if (waiting == null) {
                waiting = new ArrayList<>();
                pending.put(channelId, waiting);
                Utils.runOnBackgroundThread(this::fetch);
            }
            for (var target : waiting) {
                if (target.get() == host) return;
            }
            waiting.add(new WeakReference<>(host));
            return;
        }
        if (value.isEmpty()) return;

        ViewGroup row = host;
        while (row.getParent() instanceof ViewGroup parent && ElementHostsPatch.isElementHost(parent)
                && parent.getHeight() <= ROW_HEIGHT * 2) {
            row = parent;
        }
        TextView label = new TextView(row.getContext());
        label.setText(value);
        label.setContentDescription(str("morphe_action_button_subscribers", value));
        label.setTextSize(10);
        label.setTextColor(ThemeUtils.getAppForegroundColor());
        label.setSingleLine();
        label.setIncludeFontPadding(false);
        label.setGravity(Gravity.CENTER);
        label.measure(View.MeasureSpec.makeMeasureSpec(row.getWidth() / 2, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(COUNT_HEIGHT, View.MeasureSpec.EXACTLY));
        final int width = label.getMeasuredWidth();
        final boolean rtl = ViewDirection.isRightToLeft(row);
        int center = endControlCenter(row, row, rtl, 0);
        if (center < 0) {
            // Some RenderNext rows paint the control directly, without a clickable child view.
            final int inset = END_INSET + Dim.dp(24);
            center = rtl ? inset : row.getWidth() - inset;
        }
        final int left = Math.max(0, Math.min(row.getWidth() - width, center - width / 2));
        final int bottom = (row.getHeight() + ROW_HEIGHT) / 2;
        label.layout(left, bottom - COUNT_HEIGHT, left + width, bottom);
        label.setTag(new WeakReference<>(row));
        row.getOverlay().add(label);
        overlays.put(host, new WeakReference<>(label));
    }

    /** The last control can change width when Subscribe turns into the bell or the language changes. */
    private static int endControlCenter(ViewGroup row, ViewGroup parent, boolean rtl, int depth) {
        if (depth > 4) return -1;
        int best = -1;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() == 0) continue;
            final int center;
            if (child.isClickable() && child.getWidth() < row.getWidth() / 2) {
                Rect bounds = new Rect(0, 0, child.getWidth(), child.getHeight());
                row.offsetDescendantRectToMyCoords(child, bounds);
                center = bounds.centerX();
            } else if (child instanceof ViewGroup group) {
                center = endControlCenter(row, group, rtl, depth + 1);
            } else {
                continue;
            }
            if (center < 0 || (rtl ? center >= row.getWidth() / 2 : center <= row.getWidth() / 2)) continue;
            if (best < 0 || (rtl ? center < best : center > best)) best = center;
        }
        return best;
    }

    private void fetch() {
        String value = "";
        try {
            value = GhostChannelSearchApi.fetchSubscriberCount(channelId);
        } catch (Exception ex) {
            Logger.printDebug(() -> "Subscriber count unavailable", ex);
        }
        String result = value;
        Utils.runOnMainThread(() -> {
            counts.put(channelId, result);
            var waiting = pending.remove(channelId);
            if (waiting == null || result.isEmpty()) return;
            try {
                // Re-read the span. YouTube can recycle the host while the request is in flight.
                for (var target : waiting) {
                    ViewGroup host = target.get();
                    if (host != null && host.isAttachedToWindow()) onLayout(host);
                }
            } catch (Exception ex) {
                Logger.printException(() -> "Subscriber count display failure", ex);
            }
        });
    }
}
