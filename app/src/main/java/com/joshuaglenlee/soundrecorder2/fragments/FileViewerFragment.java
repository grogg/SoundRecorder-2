package com.joshuaglenlee.soundrecorder2.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.joshuaglenlee.soundrecorder2.R;
import com.joshuaglenlee.soundrecorder2.adapters.FileViewerAdapter;

/**
 * Fragment displaying saved recordings in a scrollable list.
 */
public class FileViewerFragment extends Fragment {
    private FileViewerAdapter mFileViewerAdapter;
    private RecyclerView mRecyclerView;
    private TextView mEmptyView;

    @NonNull
    public static FileViewerFragment newInstance() {
        return new FileViewerFragment();
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_file_viewer, container, false);
        mRecyclerView = view.findViewById(R.id.recyclerView);
        mEmptyView = view.findViewById(R.id.empty_view);

        mRecyclerView.setHasFixedSize(true);
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        mRecyclerView.setLayoutManager(layoutManager);
        mRecyclerView.setItemAnimator(new DefaultItemAnimator());

        mFileViewerAdapter = new FileViewerAdapter(requireContext(), layoutManager, this::updateEmptyState);
        mRecyclerView.setAdapter(mFileViewerAdapter);
        updateEmptyState(mFileViewerAdapter.getItemCount() == 0);
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mFileViewerAdapter != null) {
            mFileViewerAdapter.refresh();
        }
    }

    @Override
    public void onDestroyView() {
        if (mFileViewerAdapter != null) {
            mFileViewerAdapter.detach();
            mFileViewerAdapter = null;
        }
        mRecyclerView = null;
        mEmptyView = null;
        super.onDestroyView();
    }

    private void updateEmptyState(boolean isEmpty) {
        if (mEmptyView == null || mRecyclerView == null) {
            return;
        }
        mEmptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        mRecyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }
}
