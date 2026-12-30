/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import androidx.annotation.Nullable;

import java.util.Objects;

/**
 * Tracks exact playback position for videos played from YouTube Downloads ({@code PPSV})
 * in in-app download mode, and reports it to watch history via a {@link ReportSink}.
 */
final class OfflineWatchHistoryTracker {

    static final String DOWNLOADS_PLAYLIST_ID = "PPSV";

    /**
     * Ignore accidental opens before at least 2 seconds have played, unless the video ended.
     */
    static final long MIN_REPORT_POSITION_MS = 2_000L;

    /**
     * Skip duplicate reports when the position changed by less than 2 seconds.
     */
    static final long MIN_REPORT_DELTA_MS = 2_000L;

    /**
     * Periodically checkpoint watch history during continuous playback so abrupt app kills
     * do not lose progress.
     */
    static final long PERIODIC_REPORT_DELTA_MS = 30_000L;

    @FunctionalInterface
    interface ReportSink {
        void report(String videoId, long positionMillis);
    }

    private final ReportSink reportSink;

    @Nullable
    private String trackedVideoId;
    private long trackedPositionMs;
    private long trackedDurationMs;
    @Nullable
    private String lastReportedVideoId;
    private long lastReportedPositionMs = -1L;
    private boolean lastReportedEnded;

    OfflineWatchHistoryTracker(ReportSink reportSink) {
        this.reportSink = Objects.requireNonNull(reportSink);
    }

    /**
     * Updates the active playback position for a tick from the player time hook.
     */
    synchronized void onPlaybackTime(boolean inAppMode,
                                     @Nullable String videoId,
                                     @Nullable String playlistId,
                                     long positionMs,
                                     long durationMs) {
        if (!inAppMode || !isDownloadPlayback(videoId, playlistId)) {
            if (trackedVideoId != null) {
                flushLocked(true);
            }
            return;
        }

        if (!videoId.equals(trackedVideoId)) {
            flushLocked(true);
            trackedVideoId = videoId;
            trackedPositionMs = 0L;
            trackedDurationMs = 0L;
        }

        if (positionMs >= 0L) {
            trackedPositionMs = positionMs;
        }
        if (durationMs > 0L) {
            trackedDurationMs = durationMs;
        }

        if (shouldReportPeriodicLocked()) {
            sendReportLocked(trackedPositionMs, false);
        }
    }

    /**
     * Called when playback pauses.
     */
    synchronized void onPaused() {
        flushLocked(false);
    }

    /**
     * Called when playback ends.
     */
    synchronized void onEnded() {
        if (trackedVideoId == null) {
            return;
        }
        long endPosition = trackedDurationMs > 0L ? trackedDurationMs : trackedPositionMs;
        if (endPosition > trackedPositionMs) {
            trackedPositionMs = endPosition;
        }
        sendReportLocked(endPosition, true);
    }

    /**
     * Called when the player is hidden/closed or when switching to a different video.
     */
    synchronized void onPlayerClosedOrVideoChanged() {
        flushLocked(true);
    }

    /**
     * Called when the video ID changes; flushes the previous downloaded video's exact position
     * before resetting for the new video.
     */
    synchronized void onVideoIdChanged(@Nullable String newVideoId) {
        if (trackedVideoId != null && !trackedVideoId.equals(newVideoId)) {
            flushLocked(true);
        }
    }

    private static boolean isDownloadPlayback(@Nullable String videoId, @Nullable String playlistId) {
        return videoId != null && !videoId.isEmpty() && DOWNLOADS_PLAYLIST_ID.equals(playlistId);
    }

    private void flushLocked(boolean clearTracked) {
        if (trackedVideoId != null) {
            sendReportLocked(trackedPositionMs, false);
        }
        if (clearTracked) {
            trackedVideoId = null;
            trackedPositionMs = 0L;
            trackedDurationMs = 0L;
        }
    }

    private boolean shouldReportPeriodicLocked() {
        if (trackedPositionMs < PERIODIC_REPORT_DELTA_MS) {
            return false;
        }
        if (!trackedVideoId.equals(lastReportedVideoId)) {
            return true;
        }
        return Math.abs(trackedPositionMs - lastReportedPositionMs) >= PERIODIC_REPORT_DELTA_MS;
    }

    private void sendReportLocked(long positionMs, boolean ended) {
        if (trackedVideoId == null) {
            return;
        }
        if (!ended && positionMs < MIN_REPORT_POSITION_MS) {
            return;
        }
        if (trackedVideoId.equals(lastReportedVideoId)) {
            if (ended && lastReportedEnded) {
                return;
            }
            if (!ended && Math.abs(positionMs - lastReportedPositionMs) < MIN_REPORT_DELTA_MS) {
                return;
            }
        }

        String videoId = trackedVideoId;
        lastReportedVideoId = videoId;
        lastReportedPositionMs = Math.max(0L, positionMs);
        lastReportedEnded = ended;
        reportSink.report(videoId, lastReportedPositionMs);
    }
}
