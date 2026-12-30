/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class OfflineWatchHistoryTrackerTest {

    private static final class RecordingSink implements OfflineWatchHistoryTracker.ReportSink {
        final List<String> events = new ArrayList<>();

        @Override
        public void report(String videoId, long positionMillis) {
            events.add(videoId + "@" + positionMillis);
        }
    }

    @Test
    public void reportsExactPositionOnPauseAndCloseForDownloads() {
        RecordingSink sink = new RecordingSink();
        OfflineWatchHistoryTracker tracker = new OfflineWatchHistoryTracker(sink);

        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 12_345L, 120_000L);
        tracker.onPaused();
        assertEquals(List.of("vid1@12345"), sink.events);

        // Pausing again at the same position does not send a duplicate report.
        tracker.onPaused();
        assertEquals(List.of("vid1@12345"), sink.events);

        // Advancing playback and closing the player reports the updated exact position.
        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 47_890L, 120_000L);
        tracker.onPlayerClosedOrVideoChanged();
        assertEquals(List.of("vid1@12345", "vid1@47890"), sink.events);
    }

    @Test
    public void flushesPreviousDownloadOnVideoChange() {
        RecordingSink sink = new RecordingSink();
        OfflineWatchHistoryTracker tracker = new OfflineWatchHistoryTracker(sink);

        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 18_000L, 90_000L);
        tracker.onVideoIdChanged("vid2");
        assertEquals(List.of("vid1@18000"), sink.events);

        // Online video after download is ignored.
        tracker.onPlaybackTime(true, "vid2", "", 25_000L, 90_000L);
        tracker.onPaused();
        assertEquals(List.of("vid1@18000"), sink.events);
    }

    @Test
    public void ignoresNonDownloadAndDisabledModeAndVeryShortPositions() {
        RecordingSink sink = new RecordingSink();
        OfflineWatchHistoryTracker tracker = new OfflineWatchHistoryTracker(sink);

        // Non-PPSV video.
        tracker.onPlaybackTime(true, "online1", "PL123", 15_000L, 60_000L);
        tracker.onPaused();
        assertEquals(List.of(), sink.events);

        // In-app download mode disabled.
        tracker.onPlaybackTime(false, "dl1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 15_000L, 60_000L);
        tracker.onPaused();
        assertEquals(List.of(), sink.events);

        // Too short (< 2s) unless ended.
        tracker.onPlaybackTime(true, "dl1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 1_500L, 60_000L);
        tracker.onPaused();
        assertEquals(List.of(), sink.events);
    }

    @Test
    public void reportsEndedAndPeriodicCheckpoints() {
        RecordingSink sink = new RecordingSink();
        OfflineWatchHistoryTracker tracker = new OfflineWatchHistoryTracker(sink);

        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 35_000L, 100_000L);
        assertEquals(List.of("vid1@35000"), sink.events);

        // Only 10s later: no new periodic report yet.
        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 45_000L, 100_000L);
        assertEquals(List.of("vid1@35000"), sink.events);

        // 30s after last report: checkpoint fires.
        tracker.onPlaybackTime(true, "vid1", OfflineWatchHistoryTracker.DOWNLOADS_PLAYLIST_ID, 65_000L, 100_000L);
        assertEquals(List.of("vid1@35000", "vid1@65000"), sink.events);

        // Ended reports the full duration once.
        tracker.onEnded();
        tracker.onEnded();
        assertEquals(List.of("vid1@35000", "vid1@65000", "vid1@100000"), sink.events);
    }
}
