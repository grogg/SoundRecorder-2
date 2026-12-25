package com.joshuaglenlee.soundrecorder2.fragments;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.joshuaglenlee.soundrecorder2.R;

/**
 * Dialog displaying open-source license attributions.
 */
public class LicensesFragment extends DialogFragment {
    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View view = getLayoutInflater()
                .inflate(R.layout.fragment_licenses, null);
        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_title_licenses)
                .setView(view)
                .setNeutralButton(R.string.action_ok, null)
                .create();
    }
}
