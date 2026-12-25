package com.joshuaglenlee.soundrecorder2.fragments;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.os.BundleCompat;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.joshuaglenlee.soundrecorder2.R;
import com.joshuaglenlee.soundrecorder2.RecordingItem;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Dialog fragment for playing back a selected audio recording.
 */
public class PlaybackFragment extends DialogFragment {
    private static final String LOG_TAG = "PlaybackFragment";
    private static final String ARG_ITEM = "recording_item";
    private static final long SEEKBAR_UPDATE_INTERVAL_MS = 250L;

    private RecordingItem mItem;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private MediaPlayer mMediaPlayer;
    private SeekBar mSeekBar;
    private FloatingActionButton mPlayButton;
    private TextView mCurrentProgressTextView;
    private TextView mFileLengthTextView;
    private boolean mIsPlaying = false;

    private final Runnable mUpdateSeekBarRunnable = new Runnable() {
        @Override
        public void run() {
            if (mMediaPlayer != null && mIsPlaying) {
                int currentPosition = mMediaPlayer.getCurrentPosition();
                mSeekBar.setProgress(currentPosition);
                mCurrentProgressTextView.setText(formatDuration(currentPosition));
                mHandler.postDelayed(this, SEEKBAR_UPDATE_INTERVAL_MS);
            }
        }
    };

    @NonNull
    public static PlaybackFragment newInstance(@NonNull RecordingItem item) {
        PlaybackFragment fragment = new PlaybackFragment();
        Bundle args = new Bundle();
        args.putParcelable(ARG_ITEM, item);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            mItem = BundleCompat.getParcelable(getArguments(), ARG_ITEM, RecordingItem.class);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        if (mItem == null) {
            return new AlertDialog.Builder(requireContext())
                    .setMessage(R.string.toast_playback_error)
                    .setNeutralButton(R.string.action_ok, null)
                    .create();
        }

        View view = getLayoutInflater()
                .inflate(R.layout.fragment_media_playback, null);

        TextView fileNameTextView = view.findViewById(R.id.file_name_text_view);
        mFileLengthTextView = view.findViewById(R.id.file_length_text_view);
        mCurrentProgressTextView = view.findViewById(R.id.current_progress_text_view);
        mSeekBar = view.findViewById(R.id.seekbar);
        mPlayButton = view.findViewById(R.id.fab_play);

        ColorStateList primaryTint = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.primary));
        mSeekBar.setProgressTintList(primaryTint);
        mSeekBar.setThumbTintList(primaryTint);
        mSeekBar.setMax((int) Math.min(Integer.MAX_VALUE, mItem.getLength()));

        mSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    if (mMediaPlayer != null) {
                        mMediaPlayer.seekTo(progress);
                    }
                    mCurrentProgressTextView.setText(formatDuration(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                mHandler.removeCallbacks(mUpdateSeekBarRunnable);
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progress = seekBar.getProgress();
                if (mMediaPlayer != null) {
                    mMediaPlayer.seekTo(progress);
                    mCurrentProgressTextView.setText(formatDuration(progress));
                    if (mIsPlaying) {
                        scheduleSeekBarUpdate();
                    }
                } else if (prepareMediaPlayer(progress)) {
                    mCurrentProgressTextView.setText(formatDuration(progress));
                }
            }
        });

        mPlayButton.setOnClickListener(v -> togglePlayback());
        fileNameTextView.setText(mItem.getName());
        mFileLengthTextView.setText(formatDuration(mItem.getLength()));

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(view)
                .create();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        return dialog;
    }

    @Override
    public void onPause() {
        super.onPause();
        stopPlaying(false);
    }

    @Override
    public void onDestroy() {
        stopPlaying(false);
        super.onDestroy();
    }

    private void togglePlayback() {
        if (!mIsPlaying) {
            if (mMediaPlayer == null) {
                startPlaying(0);
            } else {
                resumePlaying();
            }
        } else {
            pausePlaying();
        }
    }

    private void startPlaying(int startPositionMs) {
        if (!prepareMediaPlayer(startPositionMs)) {
            return;
        }
        mMediaPlayer.start();
        mIsPlaying = true;
        updatePlayButtonUi(true);
        setKeepScreenOn(true);
        scheduleSeekBarUpdate();
    }

    private boolean prepareMediaPlayer(int seekPositionMs) {
        if (mItem == null || mItem.getFilePath() == null) {
            showPlaybackError();
            return false;
        }
        releaseMediaPlayer();
        mMediaPlayer = new MediaPlayer();
        try {
            mMediaPlayer.setDataSource(mItem.getFilePath());
            mMediaPlayer.prepare();
            int duration = mMediaPlayer.getDuration();
            if (mSeekBar != null) {
                mSeekBar.setMax(duration);
            }
            if (mFileLengthTextView != null) {
                mFileLengthTextView.setText(formatDuration(duration));
            }
            if (seekPositionMs > 0 && seekPositionMs < duration) {
                mMediaPlayer.seekTo(seekPositionMs);
            }
            mMediaPlayer.setOnCompletionListener(mp -> stopPlaying(true));
            return true;
        } catch (IOException | IllegalStateException e) {
            Log.e(LOG_TAG, "Failed to prepare MediaPlayer", e);
            releaseMediaPlayer();
            showPlaybackError();
            return false;
        }
    }

    private void pausePlaying() {
        if (mMediaPlayer == null) {
            return;
        }
        mHandler.removeCallbacks(mUpdateSeekBarRunnable);
        mMediaPlayer.pause();
        mIsPlaying = false;
        updatePlayButtonUi(false);
    }

    private void resumePlaying() {
        if (mMediaPlayer == null) {
            startPlaying(0);
            return;
        }
        mMediaPlayer.start();
        mIsPlaying = true;
        updatePlayButtonUi(true);
        scheduleSeekBarUpdate();
    }

    private void stopPlaying(boolean completedNaturally) {
        mHandler.removeCallbacks(mUpdateSeekBarRunnable);
        mIsPlaying = false;
        releaseMediaPlayer();
        updatePlayButtonUi(false);
        setKeepScreenOn(false);
        if (completedNaturally && mSeekBar != null && mCurrentProgressTextView != null && mFileLengthTextView != null) {
            mSeekBar.setProgress(mSeekBar.getMax());
            mCurrentProgressTextView.setText(mFileLengthTextView.getText());
        }
    }

    private void releaseMediaPlayer() {
        if (mMediaPlayer != null) {
            try {
                if (mMediaPlayer.isPlaying()) {
                    mMediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
                // Player may already be stopped/released.
            }
            mMediaPlayer.reset();
            mMediaPlayer.release();
            mMediaPlayer = null;
        }
    }

    private void updatePlayButtonUi(boolean isPlaying) {
        if (mPlayButton == null || !isAdded()) {
            return;
        }
        mPlayButton.setImageResource(isPlaying ? R.drawable.ic_media_pause : R.drawable.ic_media_play);
        mPlayButton.setContentDescription(getString(isPlaying ? R.string.cd_pause_button : R.string.cd_play_button));
    }

    private void setKeepScreenOn(boolean keepOn) {
        if (getActivity() == null || getActivity().getWindow() == null) {
            return;
        }
        if (keepOn) {
            getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void scheduleSeekBarUpdate() {
        mHandler.removeCallbacks(mUpdateSeekBarRunnable);
        mHandler.postDelayed(mUpdateSeekBarRunnable, SEEKBAR_UPDATE_INTERVAL_MS);
    }

    private void showPlaybackError() {
        if (isAdded()) {
            Toast.makeText(requireContext(), R.string.toast_playback_error, Toast.LENGTH_SHORT).show();
        }
    }

    @NonNull
    private static String formatDuration(long durationMillis) {
        long minutes = TimeUnit.MILLISECONDS.toMinutes(durationMillis);
        long seconds = TimeUnit.MILLISECONDS.toSeconds(durationMillis) - TimeUnit.MINUTES.toSeconds(minutes);
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }
}
