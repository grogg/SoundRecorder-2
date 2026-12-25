package com.joshuaglenlee.soundrecorder2.fragments;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Chronometer;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.joshuaglenlee.soundrecorder2.R;
import com.joshuaglenlee.soundrecorder2.RecordingService;

import java.util.ArrayList;
import java.util.List;

/**
 * Fragment providing audio recording controls and live elapsed timer.
 */
public class RecordFragment extends Fragment {
    private FloatingActionButton mRecordButton;
    private TextView mRecordingPrompt;
    private Chronometer mChronometer;
    private int mRecordPromptCount = 0;
    private boolean mIsStarting = false;
    private boolean mIsShowingRecordingUi = false;

    private final RecordingService.RecordingStateListener mRecordingStateListener =
            (isRecording, startElapsedRealtime) -> {
                mIsStarting = false;
                if (!isAdded()) {
                    return;
                }
                if (isRecording) {
                    showRecordingUi(startElapsedRealtime > 0L
                            ? startElapsedRealtime
                            : SystemClock.elapsedRealtime());
                } else {
                    showIdleUi();
                }
            };

    private final ActivityResultLauncher<String[]> mPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean audioGranted = result.get(Manifest.permission.RECORD_AUDIO);
                boolean hasAudioPermission = Boolean.TRUE.equals(audioGranted)
                        || (isAdded()
                        && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED);
                if (hasAudioPermission) {
                    startRecordingInternal();
                } else if (isAdded()) {
                    Toast.makeText(requireContext(), R.string.toast_permission_denied, Toast.LENGTH_LONG).show();
                }
            });

    @NonNull
    public static RecordFragment newInstance() {
        return new RecordFragment();
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View recordView = inflater.inflate(R.layout.fragment_record, container, false);
        mChronometer = recordView.findViewById(R.id.chronometer);
        mRecordingPrompt = recordView.findViewById(R.id.recording_status_text);
        mRecordButton = recordView.findViewById(R.id.btnRecord);

        mRecordButton.setOnClickListener(v -> {
            if (RecordingService.isRecording() || mIsStarting) {
                stopRecordingInternal();
            } else {
                requestPermissionsAndStart();
            }
        });

        return recordView;
    }

    @Override
    public void onStart() {
        super.onStart();
        RecordingService.setRecordingStateListener(mRecordingStateListener);
        syncUiWithServiceState();
    }

    @Override
    public void onResume() {
        super.onResume();
        syncUiWithServiceState();
    }

    @Override
    public void onStop() {
        RecordingService.clearRecordingStateListener(mRecordingStateListener);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        if (mChronometer != null) {
            mChronometer.setOnChronometerTickListener(null);
            mChronometer.stop();
        }
        mIsShowingRecordingUi = false;
        mRecordButton = null;
        mRecordingPrompt = null;
        mChronometer = null;
        super.onDestroyView();
    }

    private void requestPermissionsAndStart() {
        List<String> permissionsNeeded = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (permissionsNeeded.isEmpty()) {
            startRecordingInternal();
        } else {
            mPermissionLauncher.launch(permissionsNeeded.toArray(new String[0]));
        }
    }

    private void startRecordingInternal() {
        if (!isAdded()) {
            return;
        }
        mIsStarting = true;
        showRecordingUi(SystemClock.elapsedRealtime());

        Intent intent = new Intent(requireContext(), RecordingService.class);
        try {
            ContextCompat.startForegroundService(requireContext(), intent);
            Toast.makeText(requireContext(), R.string.toast_recording_start, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException e) {
            mIsStarting = false;
            showIdleUi();
            Toast.makeText(requireContext(), R.string.toast_recording_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void stopRecordingInternal() {
        if (!isAdded()) {
            return;
        }
        mIsStarting = false;
        Intent intent = new Intent(requireContext(), RecordingService.class);
        requireContext().stopService(intent);
        showIdleUi();
    }

    private void syncUiWithServiceState() {
        if (RecordingService.isRecording()) {
            mIsStarting = false;
            long startBase = RecordingService.getStartElapsedRealtime();
            showRecordingUi(startBase > 0L ? startBase : SystemClock.elapsedRealtime());
        } else if (!mIsStarting) {
            showIdleUi();
        }
    }

    private void showRecordingUi(long baseElapsedRealtime) {
        if (mRecordButton == null || mChronometer == null || mRecordingPrompt == null) {
            return;
        }
        mRecordButton.setImageResource(R.drawable.ic_media_stop);
        mRecordButton.setContentDescription(getString(R.string.cd_stop_button));

        if (!mIsShowingRecordingUi) {
            mRecordPromptCount = 0;
            mRecordingPrompt.setText(getString(R.string.record_in_progress_format, "."));
        }
        mIsShowingRecordingUi = true;

        mChronometer.setBase(baseElapsedRealtime);
        mChronometer.setOnChronometerTickListener(chronometer -> {
            if (mRecordingPrompt == null) {
                return;
            }
            mRecordPromptCount = (mRecordPromptCount + 1) % 3;
            String dots = mRecordPromptCount == 0 ? "." : (mRecordPromptCount == 1 ? ".." : "...");
            mRecordingPrompt.setText(getString(R.string.record_in_progress_format, dots));
        });
        mChronometer.start();

        if (getActivity() != null) {
            getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void showIdleUi() {
        if (mRecordButton == null || mChronometer == null || mRecordingPrompt == null) {
            return;
        }
        mIsShowingRecordingUi = false;
        mRecordButton.setImageResource(R.drawable.ic_mic_white_36dp);
        mRecordButton.setContentDescription(getString(R.string.cd_record_button));
        mChronometer.setOnChronometerTickListener(null);
        mChronometer.stop();
        mChronometer.setBase(SystemClock.elapsedRealtime());
        mRecordPromptCount = 0;
        mRecordingPrompt.setText(R.string.record_prompt);

        if (getActivity() != null) {
            getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }
}
