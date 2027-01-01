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
import static app.morphe.extension.youtube.comments.CommentSortingPatch.dp;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.util.List;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.youtube.comments.CommentPage.Comment;
import app.morphe.extension.youtube.comments.CommentPage.Order;

/** Covers only the section list, leaving the native header, composer and sheet controls in place. */
final class SortedComments extends LinearLayout {
    // Limit background requests on large threads. The user can stop a batch or continue with another.
    private static final int INITIAL_PAGES = 5;
    private static final int MORE_PAGES = 25;
    private int remaining;
    final Order order;
    private final CommentReader reader;
    private final TextView status;
    private final TextView more;
    private final ListView list;
    private final Rows rows = new Rows();
    private final FrameLayout container;
    private final int originalVisibility;

    static SortedComments show(FrameLayout container, CommentTarget target, Order order, boolean overlay) {
        SortedComments view = new SortedComments(container, target, order);
        container.addView(view, MATCH_PARENT, MATCH_PARENT);
        if (overlay) container.setVisibility(VISIBLE);
        view.start(INITIAL_PAGES);
        return view;
    }

    private SortedComments(FrameLayout container, CommentTarget target, Order order) {
        super(container.getContext());
        this.container = container;
        originalVisibility = container.getVisibility();
        this.order = order;
        reader = new CommentReader(target.id(), target.post(), order);
        setOrientation(VERTICAL);
        setClickable(true);
        setBackgroundColor(ThemeUtils.getAppBackgroundColor());
        Context context = getContext();
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        status = new TextView(context);
        status.setTextColor(ThemeUtils.getAppForegroundColor());
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        final int padding = dp(context, 12);
        status.setPadding(padding, 0, padding, 0);
        bar.addView(status, new LayoutParams(0, WRAP_CONTENT, 1));
        more = new TextView(context);
        more.setGravity(Gravity.CENTER);
        more.setPadding(padding, 0, padding, 0);
        more.setTextColor(ThemeUtils.getAppForegroundColor());
        more.setOnClickListener(v -> {
            if (remaining == 0) {
                start(MORE_PAGES);
            } else {
                remaining = 1; // Finish the request already in flight.
                more.setVisibility(GONE);
            }
        });
        bar.addView(more, WRAP_CONTENT, dp(context, 48));
        bar.setMinimumHeight(dp(context, 48));
        addView(bar, MATCH_PARENT, WRAP_CONTENT);
        list = new ListView(context);
        list.setAdapter(rows);
        addView(list, MATCH_PARENT, MATCH_PARENT);
    }

    private void start(int pages) {
        remaining = pages;
        more.setText(str("morphe_comment_sort_pause"));
        more.setVisibility(VISIBLE);
        status.setText(str("morphe_comment_sort_loading"));
        load();
    }

    private void load() {
        Utils.runOnBackgroundThread(() -> {
            boolean error = false;
            try {
                reader.loadPage();
            } catch (Exception ex) {
                if (reader.cancelled) return;
                Logger.printInfo(() -> "Could not load public comments", ex);
                error = true;
            }
            if (reader.cancelled) return;
            List<Comment> data = reader.results();
            final boolean failed = error;
            Utils.runOnMainThread(() -> {
                if (reader.cancelled) return;
                rows.comments = data;
                rows.notifyDataSetChanged();
                if (order != Order.NEWEST && list.getFirstVisiblePosition() == 0) list.setSelection(0);
                if (!failed && reader.hasMore() && --remaining > 0 && isShown()) {
                    status.setText(str("morphe_comment_sort_scanning", data.size()));
                    load();
                    return;
                }
                remaining = 0;
                status.setText(failed ? str("morphe_comment_sort_error")
                        : str(reader.hasMore() ? "morphe_comment_sort_progress" : "morphe_comment_sort_complete",
                                data.size()));
                more.setText(str(failed ? "morphe_comment_sort_retry" : "morphe_comment_sort_more"));
                more.setVisibility(failed || reader.hasMore() ? VISIBLE : GONE);
            });
        });
    }

    void close() {
        reader.cancelled = true;
        if (getParent() == container) {
            container.removeView(this);
            if (container.getChildCount() == 0) container.setVisibility(originalVisibility);
        }
    }

    private static final class Rows extends BaseAdapter {
        List<Comment> comments = List.of();

        @Override
        public int getCount() {
            return comments.size();
        }

        @Override
        public Comment getItem(int position) {
            return comments.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, @Nullable View recycled, ViewGroup parent) {
            Comment c = getItem(position);
            CommentRow row = recycled instanceof CommentRow reuse ? reuse : new CommentRow(parent.getContext());
            row.author.setText(c.author() + "  ·  " + c.published());
            row.text.setText(c.text());
            row.likes.setText(str("morphe_comment_sort_likes", c.likes()));
            return row;
        }
    }

    private static final class CommentRow extends LinearLayout {
        final TextView author;
        final TextView text;
        final TextView likes;

        CommentRow(Context context) {
            super(context);
            setOrientation(VERTICAL);
            final int padding = dp(context, 12);
            setPadding(padding, padding, padding, padding);
            author = line(13);
            text = line(15);
            text.setPadding(0, padding / 2, 0, padding / 2);
            text.setTextIsSelectable(true);
            likes = line(13);
        }

        private TextView line(int size) {
            TextView line = new TextView(getContext());
            line.setTextColor(ThemeUtils.getAppForegroundColor());
            line.setTextSize(size);
            addView(line, MATCH_PARENT, WRAP_CONTENT);
            return line;
        }
    }
}
