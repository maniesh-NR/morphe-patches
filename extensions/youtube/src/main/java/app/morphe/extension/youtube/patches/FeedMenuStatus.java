/*
 * Copyright 2026 Morphe.
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.extension.youtube.patches;

final class FeedMenuStatus {
    private FeedMenuStatus() {}

    static boolean isLoading(String id, String label) {
        if (!id.startsWith("native:")) return false;
        // Some popup menus supply only the text, others provide the offline enum.
        if (id.startsWith("native:OFFLINE") && id.contains("LOADING")) return true;
        String text = label.trim();
        return text.equalsIgnoreCase("Loading downloads state…")
                || text.equalsIgnoreCase("Loading downloads state...");
    }
}
