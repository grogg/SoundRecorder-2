package com.joshuaglenlee.soundrecorder2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.os.Parcel;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class SoundRecorderTest {
    private Context context;
    private DBHelper dbHelper;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(DBHelper.DATABASE_NAME);
        dbHelper = new DBHelper(context);
    }

    @After
    public void tearDown() {
        dbHelper.close();
    }

    @Test
    public void recordingItem_parcelRoundTrip_preservesAllFields() {
        RecordingItem original = new RecordingItem();
        original.setId(42);
        original.setName("Interview.mp4");
        original.setFilePath("/data/recordings/Interview.mp4");
        original.setLength(123456L);
        original.setTime(1700000000000L);

        Parcel parcel = Parcel.obtain();
        try {
            original.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);

            RecordingItem restored = RecordingItem.CREATOR.createFromParcel(parcel);
            assertNotNull(restored);
            assertEquals(original.getId(), restored.getId());
            assertEquals(original.getName(), restored.getName());
            assertEquals(original.getFilePath(), restored.getFilePath());
            assertEquals(original.getLength(), restored.getLength());
            assertEquals(original.getTime(), restored.getTime());
        } finally {
            parcel.recycle();
        }
    }

    @Test
    public void sanitizeFileName_replacesInvalidCharacters() {
        assertEquals("Meeting_Note_2026", RecordingStorage.sanitizeFileName("  Meeting/Note:2026  "));
        assertEquals("a_b_c_d", RecordingStorage.sanitizeFileName("a\\b*c?d"));
    }

    @Test
    public void dbHelper_addRenameRemove_persistsCorrectly() {
        long rowId = dbHelper.addRecording("First.mp4", "/tmp/First.mp4", 5000L);
        assertTrue(rowId > 0);
        assertEquals(1, dbHelper.getCount());

        List<RecordingItem> items = dbHelper.getAllRecordingsNewestFirst();
        assertEquals(1, items.size());
        RecordingItem item = items.get(0);
        assertEquals("First.mp4", item.getName());

        dbHelper.renameItem(item, "Renamed.mp4", "/tmp/Renamed.mp4");
        List<RecordingItem> afterRename = dbHelper.getAllRecordingsNewestFirst();
        assertEquals("Renamed.mp4", afterRename.get(0).getName());
        assertEquals("/tmp/Renamed.mp4", afterRename.get(0).getFilePath());

        dbHelper.removeItemWithId(item.getId());
        assertEquals(0, dbHelper.getCount());
    }

    @Test
    public void recordFragment_startRecording_keepsStatusAndButtonAcrossResume() {
        org.robolectric.Shadows.shadowOf((android.app.Application) context)
                .grantPermissions(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.POST_NOTIFICATIONS);

        try (androidx.test.core.app.ActivityScenario<com.joshuaglenlee.soundrecorder2.activities.MainActivity> scenario =
                     androidx.test.core.app.ActivityScenario.launch(com.joshuaglenlee.soundrecorder2.activities.MainActivity.class)) {
            scenario.onActivity(activity -> {
                android.view.View btnRecord = activity.findViewById(R.id.btnRecord);
                android.widget.TextView status = activity.findViewById(R.id.recording_status_text);
                assertNotNull(btnRecord);
                assertNotNull(status);

                btnRecord.performClick();
                assertEquals("Recording.", status.getText().toString());
                assertEquals(activity.getString(R.string.cd_stop_button), btnRecord.getContentDescription().toString());

                // Simulate onResume firing before asynchronous startForegroundService completes.
                androidx.fragment.app.Fragment fragment = activity.getSupportFragmentManager()
                        .getFragments().get(0);
                fragment.onResume();

                assertEquals("Recording.", status.getText().toString());
                assertEquals(activity.getString(R.string.cd_stop_button), btnRecord.getContentDescription().toString());

                // Stop recording cleanly.
                btnRecord.performClick();
                assertEquals(activity.getString(R.string.record_prompt), status.getText().toString());
            });
        }
    }

    @Test
    public void fileViewerAdapter_deleteButton_removesFileAndDatabaseEntry() throws java.io.IOException {
        java.io.File tempFile = new java.io.File(RecordingStorage.getRecordingsDir(context), "DeleteMe.mp4");
        assertTrue(tempFile.createNewFile() || tempFile.exists());
        dbHelper.addRecording("DeleteMe.mp4", tempFile.getAbsolutePath(), 3000L);
        assertEquals(1, dbHelper.getCount());

        try (androidx.test.core.app.ActivityScenario<com.joshuaglenlee.soundrecorder2.activities.MainActivity> scenario =
                     androidx.test.core.app.ActivityScenario.launch(com.joshuaglenlee.soundrecorder2.activities.MainActivity.class)) {
            scenario.onActivity(activity -> {
                androidx.recyclerview.widget.RecyclerView recyclerView =
                        new androidx.recyclerview.widget.RecyclerView(activity);
                androidx.recyclerview.widget.LinearLayoutManager layoutManager =
                        new androidx.recyclerview.widget.LinearLayoutManager(activity);
                recyclerView.setLayoutManager(layoutManager);

                final boolean[] emptyFlag = {false};
                com.joshuaglenlee.soundrecorder2.adapters.FileViewerAdapter adapter =
                        new com.joshuaglenlee.soundrecorder2.adapters.FileViewerAdapter(
                                activity, layoutManager, isEmpty -> emptyFlag[0] = isEmpty);
                recyclerView.setAdapter(adapter);
                recyclerView.measure(
                        android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY));
                recyclerView.layout(0, 0, 1080, 1920);
                androidx.recyclerview.widget.RecyclerView.ViewHolder holder =
                        recyclerView.findViewHolderForAdapterPosition(0);
                assertNotNull(holder);
                holder.itemView.findViewById(R.id.btn_delete).performClick();

                androidx.appcompat.app.AlertDialog dialog =
                        (androidx.appcompat.app.AlertDialog) org.robolectric.shadows.ShadowAlertDialog.getLatestDialog();
                assertNotNull(dialog);
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

                assertEquals(0, dbHelper.getCount());
                assertTrue(emptyFlag[0]);
                assertTrue(!tempFile.exists());
                adapter.detach();
            });
        }
    }
}
