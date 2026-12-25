package com.joshuaglenlee.soundrecorder2;

import android.content.Context;

import androidx.annotation.NonNull;

import java.io.File;

/**
 * Provides app-specific storage for recordings without requiring legacy storage permissions.
 */
public final class RecordingStorage {
    private static final String FOLDER_NAME = "SoundRecorder";

    private RecordingStorage() {
    }

    @NonNull
    public static File getRecordingsDir(@NonNull Context context) {
        File baseDir = context.getExternalFilesDir(null);
        if (baseDir == null) {
            baseDir = context.getFilesDir();
        }
        File recordingsDir = new File(baseDir, FOLDER_NAME);
        if (!recordingsDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            recordingsDir.mkdirs();
        }
        return recordingsDir;
    }

    @NonNull
    public static String sanitizeFileName(@NonNull String rawName) {
        String trimmed = rawName.trim();
        return trimmed.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
