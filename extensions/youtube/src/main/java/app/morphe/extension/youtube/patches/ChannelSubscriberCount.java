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
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.LineHeightSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.patches.ElementHostsPatch;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.shared.ui.Dim;
import app.morphe.extension.shared.ui.ViewDirection;
import app.morphe.extension.youtube.patches.ghostplay.GhostChannelSearchApi;
import app.morphe.extension.youtube.patches.utils.FeedVideoCardsPatch;

/** The name span reserves room beneath the centered native Subscribe button or notification bell. */
final class ChannelSubscriberCount implements LineHeightSpan {
    private static final Pattern SHORT_COUNT = Pattern.compile("\\p{Nd}+[.,\\p{Nd}\\h]*\\p{L}{0,3}");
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

    private record RaisedControl(WeakReference<View> control, float translationY) {}

    private static final Map<ViewGroup, RaisedControl> raisedControls = new WeakHashMap<>();
    private static final Map<ViewGroup, WeakReference<View>> clippedHeaders = new WeakHashMap<>();
    private static final Map<ViewGroup, WeakReference<TextView>> nameLabels = new WeakHashMap<>();

    private static final Map<ViewGroup, Boolean> pendingRows = new WeakHashMap<>();
    private static final Pattern ENGLISH_HEADER = Pattern.compile("(.+?)\\s+([0-9][0-9.,]*[KMB]?) subscribers?");

    static void onLayout(ViewGroup host) {
        // ComponentHost.onLayout runs before Litho finishes mounting the child views
        // and their text drawables. Inspect the current children after that traversal.
        if (ElementHostsPatch.isLithoHost(host) && host.getWidth() >= Dim.dp(200)
                && host.getHeight() >= Dim.dp(44) && host.getHeight() <= ROW_HEIGHT * 2) {
            if (pendingRows.put(host, true) == null) {
                host.post(() -> {
                    pendingRows.remove(host);
                    if (!host.isAttachedToWindow()) return;
                    try {
                        updateRow(host);
                        // A component can mount its accessibility text after the first
                        // posted layout. Retry once, only for a plausible channel row.
                        if (!overlays.containsKey(host) && hasChannelHeader(host)) {
                            host.postDelayed(() -> {
                                if (!host.isAttachedToWindow() || overlays.containsKey(host)) return;
                                try {
                                    updateRow(host);
                                } catch (Exception ex) {
                                    Logger.printException(() -> "Deferred portrait channel layout failure", ex);
                                }
                            }, 150);
                        }
                    } catch (Exception ex) {
                        Logger.printException(() -> "Portrait channel layout failure", ex);
                    }
                });
            }
            return;
        }
        updateRow(host);
    }

    private static void updateRow(ViewGroup host) {
        var clipped = clippedHeaders.remove(host);
        View header = clipped == null ? null : clipped.get();
        if (header != null) header.setClipBounds(null);
        var previousName = nameLabels.remove(host);
        TextView name = previousName == null ? null : previousName.get();
        if (name != null) host.getOverlay().remove(name);
        var raised = raisedControls.remove(host);
        View control = raised == null ? null : raised.control().get();
        if (control != null && control.getTranslationY() == raised.translationY()) control.setTranslationY(0);
        WeakReference<TextView> previous = overlays.remove(host);
        TextView count = previous == null ? null : previous.get();
        if (count != null && count.getParent() != null) {
            // The text host can be nested inside the row that owns the overlay.
            if (count.getTag() instanceof WeakReference<?> owner && owner.get() instanceof ViewGroup row) {
                row.getOverlay().remove(count);
            }
        }
        if (host.getHeight() > ROW_HEIGHT * 2) return;
        if (ElementHostsPatch.isLithoHost(host) && host.getHeight() >= Dim.dp(44)
                && host.getChildCount() == 2 && host.getWidth() >= Dim.dp(200)
                && moveLithoCount(host)) return;
        View root = ElementHostsPatch.getRootView(host);
        if (root != null) {
            if (root != host || host.getHeight() < Dim.dp(54)) return;
            byte[] bytes = ElementHostsPatch.getRootViewElement(host);
            if (bytes == null || !FeedVideoCardsPatch.getElementText(bytes).contains("compact_channel_bar.e")) return;
            // RenderNext may draw the native short count beside the name in a separate
            // paint unit. Reuse that localized value instead of fetching a second count.
            if (moveNativeCount(host, host, 0)) return;
        }
        if (host.getHeight() < ROW_HEIGHT) return;
        bindMarkedName(host, host, root == null ? 0 : 6);
    }

    private static boolean hasChannelHeader(ViewGroup row) {
        if (row.getChildCount() != 2) return false;
        for (int i = 0; i < 2; i++) {
            if (row.getChildAt(i) instanceof ViewGroup header && header.isClickable()
                    && findAvatar(header) != null) return true;
        }
        return false;
    }

    /** The live-channel avatar has a small wrapper containing the ring and image. */
    private static View findAvatar(ViewGroup header) {
        if (header.getChildCount() != 1) return null;
        View candidate = header.getChildAt(0);
        if (candidate.getWidth() < Dim.dp(24) || candidate.getWidth() > Dim.dp(56)) return null;
        if (candidate instanceof ImageView) return candidate;
        if (candidate instanceof ViewGroup group && group.getChildCount() >= 1 && group.getChildCount() <= 2) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (!(group.getChildAt(i) instanceof ImageView)) return null;
            }
            return candidate;
        }
        return null;
    }

    // The end control can be wrapped by an extra host when playback is unavailable
    // or the native subscription component uses a different template.
    private static View findSubscriptionControl(View end) {
        View candidate = end;
        for (int depth = 0; depth < 4; depth++) {
            if (candidate.isClickable()) return candidate;
            if (!(candidate instanceof ViewGroup group) || group.getChildCount() != 1) return null;
            candidate = group.getChildAt(0);
        }
        return null;
    }

    private static boolean moveLithoCount(ViewGroup row) {
        // Litho can flatten both strings into immutable text on the avatar host.
        // The original host remains the click and accessibility target.
        boolean rtl = ViewDirection.isRightToLeft(row);
        for (int i = 0; i < 2; i++) {
            if (!(row.getChildAt(i) instanceof ViewGroup header) || !header.isClickable()
                    || header.getClipBounds() != null) continue;
            View avatar = findAvatar(header);
            if (avatar == null) continue;
            View end = row.getChildAt(1 - i);
            if (end.getWidth() == 0 || end.getWidth() >= row.getWidth() / 2 || end.getTranslationY() != 0
                    || end.getVisibility() != View.VISIBLE) continue;
            View nativeControl = findSubscriptionControl(end);
            if (nativeControl == null || nativeControl.getVisibility() != View.VISIBLE
                    || nativeControl.getWidth() == 0 || nativeControl.getHeight() == 0) continue;
            if (rtl ? end.getRight() > header.getLeft() : end.getLeft() < header.getRight()) continue;
            String name = "";
            String value = "";
            for (CharSequence item : ElementHostsPatch.getTexts(header)) {
                if (item == null) continue;
                String text = item.toString().trim();
                if (text.isEmpty()) continue;
                if (name.isEmpty()) name = text;
                else if (SHORT_COUNT.matcher(text).matches()) value = text;
            }
            CharSequence description = header.getContentDescription();
            if (description == null || description.length() == 0 || value.isEmpty()) {
                var node = header.createAccessibilityNodeInfo();
                CharSequence accessible = node.getContentDescription();
                if (accessible != null && accessible.length() > 0) description = accessible;
                node.recycle();
            }
            if (description != null && (value.isEmpty() || name.isEmpty() || !description.toString().contains(name))) {
                var matcher = ENGLISH_HEADER.matcher(description);
                if (matcher.matches()) {
                    name = matcher.group(1);
                    value = matcher.group(2);
                }
            }
            if (value.isEmpty() || name.isEmpty()
                    || (description != null && !description.toString().contains(name))) continue;
            int start = rtl ? end.getRight() : header.getLeft() + avatar.getRight() + Dim.dp(12);
            int stop = rtl ? header.getLeft() + avatar.getLeft() - Dim.dp(12) : end.getLeft();
            if (stop - start < Dim.dp(24)) continue;
            TextView title = new TextView(row.getContext());
            title.setText(name);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextColor(ThemeUtils.getAppForegroundColor());
            title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 0));
            title.setTextSize(14);
            title.setGravity(Gravity.CENTER_VERTICAL | (rtl ? Gravity.RIGHT : Gravity.LEFT));
            title.measure(View.MeasureSpec.makeMeasureSpec(stop - start, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(row.getHeight(), View.MeasureSpec.EXACTLY));
            title.layout(start, 0, stop, row.getHeight());
            header.setClipBounds(new Rect(rtl ? avatar.getLeft() : 0, 0,
                    rtl ? header.getWidth() : avatar.getRight(), header.getHeight()));
            clippedHeaders.put(row, new WeakReference<>(header));
            row.getOverlay().add(title);
            nameLabels.put(row, new WeakReference<>(title));
            Rect controlBounds = new Rect(0, 0, nativeControl.getWidth(), nativeControl.getHeight());
            row.offsetDescendantRectToMyCoords(nativeControl, controlBounds);
            int lift = ActionButtonGeometry.subscriptionControlLift(controlBounds.top, controlBounds.bottom,
                    countBottom(row) - COUNT_HEIGHT, Dim.dp(2));
            if (lift > 0) {
                end.setTranslationY(-lift);
                raisedControls.put(row, new RaisedControl(new WeakReference<>(end), -lift));
            }
            showLabel(row, row, value);
            return true;
        }
        return false;
    }

    private static boolean bindMarkedName(ViewGroup host, View view, int depth) {
        for (CharSequence text : ElementHostsPatch.getTexts(view)) {
            if (!(text instanceof Spanned marked)) continue;
            var names = marked.getSpans(0, marked.length(), ChannelSubscriberCount.class);
            if (names.length == 1 && names[0].channelId.equals(VideoInformation.getChannelId())) {
                names[0].bind(host);
                return true;
            }
        }
        if (depth > 0 && view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (bindMarkedName(host, group.getChildAt(i), depth - 1)) return true;
            }
        }
        return false;
    }

    private static final class HiddenCount extends ForegroundColorSpan {
        HiddenCount() {
            super(android.graphics.Color.TRANSPARENT);
        }
    }

    private static boolean moveNativeCount(ViewGroup row, View view, int depth) {
        for (var drawn : ElementHostsPatch.getDrawnTexts(view)) {
            String value = drawn.text().toString().trim();
            if (value.isEmpty() || !SHORT_COUNT.matcher(value).matches()
                    || value.equals(VideoInformation.getChannelName())) continue;
            var layout = ElementHostsPatch.getTextLayout(drawn.unit());
            if (layout == null) continue;
            // Keep the text and its measured width across subsequent layouts.
            CharSequence original = layout.getText();
            if (!(original instanceof Spanned styled)
                    || styled.getSpans(0, styled.length(), HiddenCount.class).length == 0) {
                if (original.length() == 0) continue;
                var hidden = new SpannableString(original);
                hidden.setSpan(new HiddenCount(), 0, hidden.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (!ElementHostsPatch.replaceText(view, drawn.unit(), layout, hidden, false)) continue;
            }
            showLabel(row, row, value);
            return true;
        }
        if (depth < 6 && view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (moveNativeCount(row, group.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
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
        showLabel(row, host, value);
    }

    private static int countBottom(ViewGroup row) {
        return Math.min(row.getHeight(), (row.getHeight() + ROW_HEIGHT) / 2);
    }

    private static void showLabel(ViewGroup row, ViewGroup host, String value) {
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
        final int bottom = countBottom(row);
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
