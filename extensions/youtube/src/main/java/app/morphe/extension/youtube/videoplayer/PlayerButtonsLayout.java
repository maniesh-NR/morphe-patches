/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6339
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.videoplayer;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

import app.morphe.extension.youtube.settings.Settings;

/**
 * Rows run from left to right, columns from top to bottom. Disabled buttons keep their slots.
 */
public final class PlayerButtonsLayout {
    // Saved in this order. Older layouts only have the first two fields.
    public enum Edge {
        TOP, BOTTOM, LEFT, RIGHT;

        public boolean isVertical() {
            return this == LEFT || this == RIGHT;
        }
    }

    static int columnHeight(int count, int buttonSize, int top, int bottom) {
        return Math.min(count * buttonSize, Math.max(0, bottom - top));
    }

    private static final String BUTTON_SEPARATOR = ",";

    // The player uses one snapshot until restart. The editor works on a separate copy.
    private static final class Current {
        static final PlayerButtonsLayout LAYOUT = load();
    }

    static PlayerButtonsLayout current() {
        return Current.LAYOUT;
    }

    private final EnumMap<Edge, List<PlayerButton>> buttons = new EnumMap<>(Edge.class);

    private PlayerButtonsLayout() {
        for (Edge edge : Edge.values()) {
            buttons.put(edge, new ArrayList<>());
        }
    }

    public static PlayerButtonsLayout load() {
        return parse(Settings.PLAYER_BUTTONS_LAYOUT.get());
    }

    public static PlayerButtonsLayout parse(String saved) {
        PlayerButtonsLayout layout = new PlayerButtonsLayout();
        String[] fields = saved.split("\\|", -1);
        if (fields.length >= 2) {
            for (Edge edge : Edge.values()) {
                if (edge.ordinal() >= fields.length) break;
                for (String name : fields[edge.ordinal()].split(BUTTON_SEPARATOR)) {
                    for (PlayerButton button : PlayerButton.values()) {
                        if (button.name().equals(name) && layout.findEdge(button) == null) {
                            layout.buttons.get(edge).add(button);
                            break;
                        }
                    }
                }
            }
        }

        // Also the buttons that did not exist yet when the layout was saved.
        for (PlayerButton button : PlayerButton.values()) {
            if (layout.findEdge(button) == null) layout.addToDefaultPlace(button);
        }
        return layout;
    }

    private void addToDefaultPlace(PlayerButton button) {
        List<PlayerButton> row = buttons.get(button.topByDefault ? Edge.TOP : Edge.BOTTOM);
        // The old editor showed YouTube's buttons after all movable buttons, even those from the bottom.
        if (button.isNative()) {
            row.add(button);
            return;
        }
        int index = 0;
        for (int i = 0; i < row.size(); i++) {
            PlayerButton other = row.get(i);
            if (other.topByDefault == button.topByDefault && other.compareTo(button) < 0) {
                index = i + 1;
            }
        }
        row.add(index, button);
    }

    public String serialize() {
        StringJoiner fields = new StringJoiner("|");
        for (List<PlayerButton> row : buttons.values()) {
            StringJoiner names = new StringJoiner(BUTTON_SEPARATOR);
            for (PlayerButton button : row) names.add(button.name());
            fields.add(names.toString());
        }
        return fields.toString();
    }

    @Nullable
    private Edge findEdge(PlayerButton button) {
        for (var entry : buttons.entrySet()) {
            if (entry.getValue().contains(button)) return entry.getKey();
        }
        return null;
    }

    public Edge edgeOf(PlayerButton button) {
        return Objects.requireNonNull(findEdge(button));
    }

    int indexOf(PlayerButton button) {
        return buttons.get(edgeOf(button)).indexOf(button);
    }

    /**
     * Keep the native trailing group in YouTube's own layout whenever its order still fits.
     */
    boolean needsPlacement(PlayerButton button) {
        if (edgeOf(button) != Edge.TOP) return true;
        List<PlayerButton> top = buttons.get(Edge.TOP);
        for (int i = top.indexOf(button) + 1; i < top.size(); i++) {
            PlayerButton next = top.get(i);
            if (!next.isNative() || next.compareTo(top.get(i - 1)) < 0) return true;
        }
        return false;
    }

    /**
     * Native controls can be moved when their destination is inflated. The top controls
     * exist before the fullscreen/bottom controls, including on a paused player.
     */
    List<PlayerButton> nativeButtonsNeedingPlacement(boolean bottom) {
        List<PlayerButton> result = new ArrayList<>();
        for (PlayerButton button : PlayerButton.values()) {
            if (button.isNative() && needsPlacement(button) && (edgeOf(button) == Edge.BOTTOM) == bottom) {
                result.add(button);
            }
        }
        return result;
    }

    public List<PlayerButton> getShownButtons(Edge edge) {
        List<PlayerButton> shown = new ArrayList<>();
        for (PlayerButton button : buttons.get(edge)) {
            if (button.isTurnedOn()) shown.add(button);
        }
        return shown;
    }

    /**
     * @param before Button to insert before, or null for the end of the edge.
     */
    public void move(PlayerButton button, Edge edge, @Nullable PlayerButton before) {
        if (before == button) return;
        buttons.get(edgeOf(button)).remove(button);
        List<PlayerButton> row = buttons.get(edge);
        final int index = row.indexOf(before);
        row.add(index < 0 ? row.size() : index, button);
    }
}
