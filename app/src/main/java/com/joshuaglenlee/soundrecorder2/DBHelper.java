package com.joshuaglenlee.soundrecorder2;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.provider.BaseColumns;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.joshuaglenlee.soundrecorder2.listeners.OnDatabaseChangedListener;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite helper for storing saved recording metadata.
 */
public class DBHelper extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "saved_recordings.db";
    private static final int DATABASE_VERSION = 1;

    private static OnDatabaseChangedListener sOnDatabaseChangedListener;

    public static final class DBHelperItem implements BaseColumns {
        public static final String TABLE_NAME = "saved_recordings";
        public static final String COLUMN_NAME_RECORDING_NAME = "recording_name";
        public static final String COLUMN_NAME_RECORDING_FILE_PATH = "file_path";
        public static final String COLUMN_NAME_RECORDING_LENGTH = "length";
        public static final String COLUMN_NAME_TIME_ADDED = "time_added";

        private DBHelperItem() {
        }
    }

    private static final String SQL_CREATE_ENTRIES =
            "CREATE TABLE " + DBHelperItem.TABLE_NAME + " (" +
                    DBHelperItem._ID + " INTEGER PRIMARY KEY AUTOINCREMENT," +
                    DBHelperItem.COLUMN_NAME_RECORDING_NAME + " TEXT," +
                    DBHelperItem.COLUMN_NAME_RECORDING_FILE_PATH + " TEXT," +
                    DBHelperItem.COLUMN_NAME_RECORDING_LENGTH + " INTEGER," +
                    DBHelperItem.COLUMN_NAME_TIME_ADDED + " INTEGER)";

    public DBHelper(@NonNull Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CREATE_ENTRIES);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Schema version 1; add migrations here if the schema changes.
    }

    public static void setOnDatabaseChangedListener(@Nullable OnDatabaseChangedListener listener) {
        sOnDatabaseChangedListener = listener;
    }

    public static void clearOnDatabaseChangedListener(@NonNull OnDatabaseChangedListener listener) {
        if (sOnDatabaseChangedListener == listener) {
            sOnDatabaseChangedListener = null;
        }
    }

    @NonNull
    public List<RecordingItem> getAllRecordingsNewestFirst() {
        List<RecordingItem> items = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String[] projection = {
                DBHelperItem._ID,
                DBHelperItem.COLUMN_NAME_RECORDING_NAME,
                DBHelperItem.COLUMN_NAME_RECORDING_FILE_PATH,
                DBHelperItem.COLUMN_NAME_RECORDING_LENGTH,
                DBHelperItem.COLUMN_NAME_TIME_ADDED
        };
        try (Cursor c = db.query(
                DBHelperItem.TABLE_NAME,
                projection,
                null,
                null,
                null,
                null,
                DBHelperItem._ID + " DESC")) {
            int idIdx = c.getColumnIndexOrThrow(DBHelperItem._ID);
            int nameIdx = c.getColumnIndexOrThrow(DBHelperItem.COLUMN_NAME_RECORDING_NAME);
            int pathIdx = c.getColumnIndexOrThrow(DBHelperItem.COLUMN_NAME_RECORDING_FILE_PATH);
            int lengthIdx = c.getColumnIndexOrThrow(DBHelperItem.COLUMN_NAME_RECORDING_LENGTH);
            int timeIdx = c.getColumnIndexOrThrow(DBHelperItem.COLUMN_NAME_TIME_ADDED);
            while (c.moveToNext()) {
                RecordingItem item = new RecordingItem();
                item.setId(c.getInt(idIdx));
                item.setName(c.getString(nameIdx));
                item.setFilePath(c.getString(pathIdx));
                item.setLength(c.getLong(lengthIdx));
                item.setTime(c.getLong(timeIdx));
                items.add(item);
            }
        }
        return items;
    }

    public int getCount() {
        SQLiteDatabase db = getReadableDatabase();
        String[] projection = {DBHelperItem._ID};
        try (Cursor c = db.query(DBHelperItem.TABLE_NAME, projection, null, null, null, null, null)) {
            return c.getCount();
        }
    }

    public long addRecording(@NonNull String recordingName, @NonNull String filePath, long lengthMillis) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(DBHelperItem.COLUMN_NAME_RECORDING_NAME, recordingName);
        cv.put(DBHelperItem.COLUMN_NAME_RECORDING_FILE_PATH, filePath);
        cv.put(DBHelperItem.COLUMN_NAME_RECORDING_LENGTH, lengthMillis);
        cv.put(DBHelperItem.COLUMN_NAME_TIME_ADDED, System.currentTimeMillis());
        long rowId = db.insert(DBHelperItem.TABLE_NAME, null, cv);
        OnDatabaseChangedListener listener = sOnDatabaseChangedListener;
        if (rowId != -1 && listener != null) {
            listener.onNewDatabaseEntryAdded();
        }
        return rowId;
    }

    public void removeItemWithId(int id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(DBHelperItem.TABLE_NAME, DBHelperItem._ID + "=?", new String[]{String.valueOf(id)});
    }

    public void renameItem(@NonNull RecordingItem item, @NonNull String recordingName, @NonNull String newFilePath) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(DBHelperItem.COLUMN_NAME_RECORDING_NAME, recordingName);
        cv.put(DBHelperItem.COLUMN_NAME_RECORDING_FILE_PATH, newFilePath);
        db.update(
                DBHelperItem.TABLE_NAME,
                cv,
                DBHelperItem._ID + "=?",
                new String[]{String.valueOf(item.getId())});
        item.setName(recordingName);
        item.setFilePath(newFilePath);
        OnDatabaseChangedListener listener = sOnDatabaseChangedListener;
        if (listener != null) {
            listener.onDatabaseEntryRenamed();
        }
    }
}
