package com.joshuaglenlee.soundrecorder2;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.joshuaglenlee.soundrecorder2.activities.MainActivity;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;

/**
 * Foreground service managing audio capture via {@link MediaRecorder}.
 */
public class RecordingService extends Service {
    private static final String LOG_TAG = "RecordingService";
    private static final String NOTIFICATION_CHANNEL_ID = "recording_channel";
    private static final int NOTIFICATION_ID = 1001;

    /**
     * Listener notified on the main thread when recording starts, stops, or fails.
     */
    public interface RecordingStateListener {
        void onRecordingStateChanged(boolean isRecording, long startElapsedRealtime);
    }

    private static volatile boolean sIsRecording = false;
    private static volatile long sStartElapsedRealtime = 0L;
    private static RecordingStateListener sStateListener;
    private static final Handler sMainHandler = new Handler(Looper.getMainLooper());

    private String mFileName;
    private String mFilePath;
    private MediaRecorder mRecorder;
    private DBHelper mDatabase;
    private long mStartingTimeMillis;
    private Timer mTimer;

    public static boolean isRecording() {
        return sIsRecording;
    }

    public static long getStartElapsedRealtime() {
        return sStartElapsedRealtime;
    }

    public static void setRecordingStateListener(@Nullable RecordingStateListener listener) {
        sStateListener = listener;
    }

    public static void clearRecordingStateListener(@NonNull RecordingStateListener listener) {
        if (sStateListener == listener) {
            sStateListener = null;
        }
    }

    private static void notifyRecordingStateChanged(boolean isRecording, long startElapsedRealtime) {
        sMainHandler.post(() -> {
            RecordingStateListener listener = sStateListener;
            if (listener != null) {
                listener.onRecordingStateChanged(isRecording, startElapsedRealtime);
            }
        });
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mDatabase = new DBHelper(getApplicationContext());
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!sIsRecording) {
            startRecording();
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (mRecorder != null) {
            stopRecording();
        } else {
            cancelTimer();
            sIsRecording = false;
            sStartElapsedRealtime = 0L;
            notifyRecordingStateChanged(false, 0L);
        }
        if (mDatabase != null) {
            mDatabase.close();
            mDatabase = null;
        }
        super.onDestroy();
    }

    private void startRecording() {
        setFileNameAndPath();

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        createNotification(0L),
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                                : 0);
            } else {
                startForeground(NOTIFICATION_ID, createNotification(0L));
            }
        } catch (SecurityException e) {
            Log.e(LOG_TAG, "Missing microphone foreground service permission", e);
            sIsRecording = false;
            sStartElapsedRealtime = 0L;
            notifyRecordingStateChanged(false, 0L);
            showToast(getString(R.string.toast_permission_denied));
            stopSelf();
            return;
        }

        mRecorder = createMediaRecorder();
        mRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mRecorder.setOutputFile(mFilePath);
        mRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mRecorder.setAudioEncodingBitRate(128000);
        mRecorder.setAudioSamplingRate(44100);

        try {
            mRecorder.prepare();
            mRecorder.start();
            mStartingTimeMillis = System.currentTimeMillis();
            sStartElapsedRealtime = SystemClock.elapsedRealtime();
            sIsRecording = true;
            notifyRecordingStateChanged(true, sStartElapsedRealtime);
            startTimer();
        } catch (IOException | RuntimeException e) {
            Log.e(LOG_TAG, "Failed to start MediaRecorder", e);
            releaseRecorder();
            deleteOutputFileQuietly();
            sIsRecording = false;
            sStartElapsedRealtime = 0L;
            notifyRecordingStateChanged(false, 0L);
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
            showToast(getString(R.string.toast_recording_failed));
            stopSelf();
        }
    }

    @NonNull
    private MediaRecorder createMediaRecorder() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new MediaRecorder(this);
        }
        //noinspection deprecation
        return new MediaRecorder();
    }

    private void setFileNameAndPath() {
        File recordingsDir = RecordingStorage.getRecordingsDir(this);
        int baseCount = mDatabase.getCount();
        int offset = 0;
        File outputFile;
        do {
            offset++;
            mFileName = getString(R.string.default_file_name) + " #" + (baseCount + offset) + ".mp4";
            outputFile = new File(recordingsDir, mFileName);
        } while (outputFile.exists() && !outputFile.isDirectory());
        mFilePath = outputFile.getAbsolutePath();
    }

    private void stopRecording() {
        cancelTimer();
        long elapsedMillis = System.currentTimeMillis() - mStartingTimeMillis;
        boolean savedSuccessfully = false;

        try {
            mRecorder.stop();
            savedSuccessfully = true;
        } catch (RuntimeException e) {
            Log.w(LOG_TAG, "Recording stopped before audio data was written", e);
            deleteOutputFileQuietly();
            showToast(getString(R.string.toast_recording_too_short));
        } finally {
            releaseRecorder();
            sIsRecording = false;
            sStartElapsedRealtime = 0L;
            notifyRecordingStateChanged(false, 0L);
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        }

        if (savedSuccessfully && mFileName != null && mFilePath != null) {
            try {
                mDatabase.addRecording(mFileName, mFilePath, Math.max(0L, elapsedMillis));
                showToast(getString(R.string.toast_recording_finish, mFileName));
            } catch (RuntimeException e) {
                Log.e(LOG_TAG, "Failed to save recording entry", e);
            }
        }
    }

    private void releaseRecorder() {
        if (mRecorder != null) {
            try {
                mRecorder.release();
            } catch (RuntimeException e) {
                Log.w(LOG_TAG, "Error releasing MediaRecorder", e);
            }
            mRecorder = null;
        }
    }

    private void deleteOutputFileQuietly() {
        if (mFilePath != null) {
            File file = new File(mFilePath);
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private void startTimer() {
        cancelTimer();
        mTimer = new Timer("RecordingNotificationTimer", true);
        mTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                if (!sIsRecording) {
                    return;
                }
                long elapsedMillis = SystemClock.elapsedRealtime() - sStartElapsedRealtime;
                NotificationManager manager = getSystemService(NotificationManager.class);
                if (manager != null) {
                    manager.notify(NOTIFICATION_ID, createNotification(elapsedMillis));
                }
            }
        }, 1000L, 1000L);
    }

    private void cancelTimer() {
        if (mTimer != null) {
            mTimer.cancel();
            mTimer.purge();
            mTimer = null;
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(getString(R.string.notification_channel_description));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @NonNull
    private Notification createNotification(long elapsedMillis) {
        Intent launchIntent = new Intent(this, MainActivity.class);
        launchIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long minutes = TimeUnit.MILLISECONDS.toMinutes(elapsedMillis);
        long seconds = TimeUnit.MILLISECONDS.toSeconds(elapsedMillis) - TimeUnit.MINUTES.toSeconds(minutes);
        String formattedTime = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);

        return new NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_mic_white_36dp)
                .setContentTitle(getString(R.string.notification_recording))
                .setContentText(formattedTime)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pendingIntent)
                .build();
    }

    private void showToast(@NonNull String message) {
        sMainHandler.post(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show());
    }
}
