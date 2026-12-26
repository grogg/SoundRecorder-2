package com.joshuaglenlee.soundrecorder2.adapters;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.joshuaglenlee.soundrecorder2.DBHelper;
import com.joshuaglenlee.soundrecorder2.R;
import com.joshuaglenlee.soundrecorder2.RecordingItem;
import com.joshuaglenlee.soundrecorder2.RecordingStorage;
import com.joshuaglenlee.soundrecorder2.fragments.PlaybackFragment;
import com.joshuaglenlee.soundrecorder2.listeners.OnDatabaseChangedListener;

import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * RecyclerView adapter for displaying, playing, renaming, and deleting saved recordings.
 */
public class FileViewerAdapter extends RecyclerView.Adapter<FileViewerAdapter.RecordingsViewHolder>
        implements OnDatabaseChangedListener {

    private static final String LOG_TAG = "FileViewerAdapter";

    public interface EmptyStateListener {
        void onEmptyStateChanged(boolean isEmpty);
    }

    private final Context mContext;
    private final DBHelper mDatabase;
    private final LinearLayoutManager mLayoutManager;
    private final EmptyStateListener mEmptyStateListener;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final DateFormat mDateFormatter = DateFormat.getDateTimeInstance(
            DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault());
    private final List<RecordingItem> mItems = new ArrayList<>();

    public FileViewerAdapter(
            @NonNull Context context,
            @NonNull LinearLayoutManager layoutManager,
            @NonNull EmptyStateListener emptyStateListener) {
        mContext = context;
        mLayoutManager = layoutManager;
        mEmptyStateListener = emptyStateListener;
        mDatabase = new DBHelper(context);
        mItems.addAll(mDatabase.getAllRecordingsNewestFirst());
        DBHelper.setOnDatabaseChangedListener(this);
    }

    public void detach() {
        DBHelper.clearOnDatabaseChangedListener(this);
        mMainHandler.removeCallbacksAndMessages(null);
        mDatabase.close();
    }

    public void refresh() {
        List<RecordingItem> oldItems = new ArrayList<>(mItems);
        List<RecordingItem> updated = mDatabase.getAllRecordingsNewestFirst();
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldItems.size();
            }

            @Override
            public int getNewListSize() {
                return updated.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return oldItems.get(oldItemPosition).getId() == updated.get(newItemPosition).getId();
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                RecordingItem oldItem = oldItems.get(oldItemPosition);
                RecordingItem newItem = updated.get(newItemPosition);
                return Objects.equals(oldItem.getName(), newItem.getName())
                        && Objects.equals(oldItem.getFilePath(), newItem.getFilePath())
                        && oldItem.getLength() == newItem.getLength()
                        && oldItem.getTime() == newItem.getTime();
            }
        });
        mItems.clear();
        mItems.addAll(updated);
        diffResult.dispatchUpdatesTo(this);
        mEmptyStateListener.onEmptyStateChanged(mItems.isEmpty());
    }

    @NonNull
    @Override
    public RecordingsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View itemView = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.card_view, parent, false);
        return new RecordingsViewHolder(itemView);
    }

    @Override
    public void onBindViewHolder(@NonNull final RecordingsViewHolder holder, int position) {
        RecordingItem item = mItems.get(position);
        long durationMillis = item.getLength();
        long minutes = TimeUnit.MILLISECONDS.toMinutes(durationMillis);
        long seconds = TimeUnit.MILLISECONDS.toSeconds(durationMillis) - TimeUnit.MINUTES.toSeconds(minutes);

        holder.vName.setText(item.getName());
        holder.vLength.setText(String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds));
        holder.vDateAdded.setText(mDateFormatter.format(item.getTime()));

        holder.cardView.setOnClickListener(v -> {
            RecordingItem current = getItemAtAdapterPosition(holder);
            if (current != null && mContext instanceof FragmentActivity) {
                PlaybackFragment playbackFragment = PlaybackFragment.newInstance(current);
                playbackFragment.show(((FragmentActivity) mContext).getSupportFragmentManager(), "dialog_playback");
            }
        });

        holder.cardView.setOnLongClickListener(v -> {
            RecordingItem current = getItemAtAdapterPosition(holder);
            if (current == null) {
                return false;
            }
            showOptionsDialog(current);
            return true;
        });

        holder.btnDelete.setOnClickListener(v -> {
            RecordingItem current = getItemAtAdapterPosition(holder);
            if (current != null) {
                showDeleteDialog(current);
            }
        });
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @Override
    public void onNewDatabaseEntryAdded() {
        mMainHandler.post(() -> {
            refresh();
            if (!mItems.isEmpty()) {
                mLayoutManager.scrollToPosition(0);
            }
        });
    }

    @Override
    public void onDatabaseEntryRenamed() {
        mMainHandler.post(this::refresh);
    }

    private RecordingItem getItemAtAdapterPosition(@NonNull RecordingsViewHolder holder) {
        int adapterPos = holder.getBindingAdapterPosition();
        if (adapterPos == RecyclerView.NO_POSITION || adapterPos >= mItems.size()) {
            return null;
        }
        return mItems.get(adapterPos);
    }

    private int findPositionById(int itemId) {
        for (int i = 0; i < mItems.size(); i++) {
            if (mItems.get(i).getId() == itemId) {
                return i;
            }
        }
        return RecyclerView.NO_POSITION;
    }

    private void showOptionsDialog(@NonNull RecordingItem item) {
        CharSequence[] options = {
                mContext.getString(R.string.action_rename),
                mContext.getString(R.string.action_delete)
        };
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.dialog_title_options)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showRenameDialog(item);
                    } else if (which == 1) {
                        showDeleteDialog(item);
                    }
                })
                .setNegativeButton(R.string.action_cancel, (dialog, id) -> dialog.cancel())
                .show();
    }

    private void showRenameDialog(@NonNull RecordingItem item) {
        View view = LayoutInflater.from(mContext).inflate(R.layout.dialog_rename_file, null);
        final EditText input = view.findViewById(R.id.new_name);
        String currentName = item.getName() != null ? item.getName() : "";
        if (currentName.endsWith(".mp4")) {
            currentName = currentName.substring(0, currentName.length() - 4);
        }
        input.setText(currentName);
        input.setSelection(currentName.length());

        new AlertDialog.Builder(mContext)
                .setTitle(R.string.dialog_title_rename)
                .setView(view)
                .setPositiveButton(R.string.action_ok, (dialog, id) -> {
                    String rawBaseName = RecordingStorage.sanitizeFileName(input.getText().toString());
                    if (rawBaseName.isEmpty()) {
                        Toast.makeText(mContext, R.string.toast_rename_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    renameItem(item, rawBaseName + ".mp4");
                })
                .setNegativeButton(R.string.action_cancel, (dialog, id) -> dialog.cancel())
                .show();
    }

    private void showDeleteDialog(@NonNull RecordingItem item) {
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.dialog_title_delete)
                .setMessage(R.string.dialog_text_delete)
                .setPositiveButton(R.string.action_yes, (dialog, id) -> removeItem(item))
                .setNegativeButton(R.string.action_no, (dialog, id) -> dialog.cancel())
                .show();
    }

    private void renameItem(@NonNull RecordingItem item, @NonNull String newName) {
        if (findPositionById(item.getId()) == RecyclerView.NO_POSITION) {
            return;
        }
        File oldFile = new File(item.getFilePath());
        File parentDir = oldFile.getParentFile();
        if (parentDir == null) {
            parentDir = RecordingStorage.getRecordingsDir(mContext);
        }
        File targetFile = new File(parentDir, newName);
        if (targetFile.getAbsolutePath().equals(oldFile.getAbsolutePath())) {
            return;
        }
        if (targetFile.exists()) {
            Toast.makeText(mContext, mContext.getString(R.string.toast_file_exists, newName), Toast.LENGTH_SHORT).show();
            return;
        }
        if (oldFile.exists() && !oldFile.renameTo(targetFile)) {
            Toast.makeText(mContext, R.string.toast_rename_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        mDatabase.renameItem(item, newName, targetFile.getAbsolutePath());
    }

    private void removeItem(@NonNull RecordingItem item) {
        int position = findPositionById(item.getId());
        if (position == RecyclerView.NO_POSITION) {
            return;
        }
        File file = new File(item.getFilePath());
        if (file.exists() && !file.delete()) {
            Log.w(LOG_TAG, "Unable to delete file from storage: " + file.getAbsolutePath());
        }
        mDatabase.removeItemWithId(item.getId());
        mItems.remove(position);
        notifyItemRemoved(position);
        mEmptyStateListener.onEmptyStateChanged(mItems.isEmpty());
        Toast.makeText(mContext, mContext.getString(R.string.toast_file_deleted, item.getName()), Toast.LENGTH_SHORT).show();
    }

    static final class RecordingsViewHolder extends RecyclerView.ViewHolder {
        final TextView vName;
        final TextView vLength;
        final TextView vDateAdded;
        final View cardView;
        final ImageButton btnDelete;

        RecordingsViewHolder(@NonNull View v) {
            super(v);
            vName = v.findViewById(R.id.file_name_text);
            vLength = v.findViewById(R.id.file_length_text);
            vDateAdded = v.findViewById(R.id.file_date_added_text);
            cardView = v.findViewById(R.id.card_view);
            btnDelete = v.findViewById(R.id.btn_delete);
        }
    }
}
