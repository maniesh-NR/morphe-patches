package app.morphe.extension.youtube.patches;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import app.morphe.extension.shared.patches.ButtonsOrder;
import static org.junit.Assert.assertEquals;

public class FeedFlyoutOrderTest {
    @Test public void mixedActionsCanInterleave() {
        var items = new ArrayList<>(List.of("Open channel", "Share", "Save"));
        var ids = new String[]{"morphe:open_channel", "native:SHARE", "native:SAVE"};
        assertEquals(List.of("native:SHARE", "morphe:open_channel", "native:SAVE"),
                ButtonsOrder.sort(items, ids, List.of(ids[1], ids[0], ids[2])));
        assertEquals(List.of("Share", "Open channel", "Save"), items);
    }
    @Test public void absentAndNewActionsDoNotCorruptOrder() {
        var items = new ArrayList<>(List.of("Share", "New", "Save"));
        var ids = new String[]{"native:SHARE", "native:NEW", "native:SAVE"};
        ButtonsOrder.sort(items, ids, List.of(ids[2], "morphe:open_channel", ids[0]));
        assertEquals(List.of("Save", "New", "Share"), items);
    }
    @Test public void hiddenNativeAndInjectedActionsKeepTheirSavedPositions() {
        var order = List.of("native:SAVE", "morphe:open_channel", "native:SHARE", "native:REPORT");
        var filtered = new ArrayList<>(List.of("Share", "Save"));
        assertEquals(List.of("native:SAVE", "native:SHARE"),
                ButtonsOrder.sort(filtered, new String[]{"native:SHARE", "native:SAVE"}, order));
        assertEquals(List.of("Save", "Share"), filtered);

        var restored = new ArrayList<>(List.of("Open channel", "Share", "Report", "Save"));
        assertEquals(order, ButtonsOrder.sort(restored,
                new String[]{"morphe:open_channel", "native:SHARE", "native:REPORT", "native:SAVE"}, order));
        assertEquals(List.of("Save", "Open channel", "Share", "Report"), restored);
    }

    @Test public void allButOneHiddenDoesNotChangeSavedOrder() {
        var order = List.of("native:REPORT", "native:SHARE");
        var visible = new ArrayList<>(List.of("Share"));
        assertEquals(List.of("native:SHARE"),
                ButtonsOrder.sort(visible, new String[]{"native:SHARE"}, order));
        assertEquals(List.of("native:REPORT", "native:SHARE"), order);
    }

    @Test public void resetPreservesDefault() {
        var items = new ArrayList<>(List.of("Open channel", "Share"));
        var ids = new String[]{"morphe:open_channel", "native:SHARE"};
        ButtonsOrder.sort(items, ids, List.of());
        assertEquals(List.of("Open channel", "Share"), items);
    }
}
