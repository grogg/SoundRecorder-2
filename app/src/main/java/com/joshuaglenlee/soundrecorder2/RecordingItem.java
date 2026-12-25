package com.joshuaglenlee.soundrecorder2;

import android.os.Parcel;
import android.os.Parcelable;

/**
 * Model representing a saved audio recording entry.
 */
public class RecordingItem implements Parcelable {
    private String mName;
    private String mFilePath;
    private int mId;
    private long mLength;
    private long mTime;

    public RecordingItem() {
    }

    protected RecordingItem(Parcel in) {
        mId = in.readInt();
        mLength = in.readLong();
        mTime = in.readLong();
        mFilePath = in.readString();
        mName = in.readString();
    }

    public String getFilePath() {
        return mFilePath;
    }

    public void setFilePath(String filePath) {
        mFilePath = filePath;
    }

    public long getLength() {
        return mLength;
    }

    public void setLength(long length) {
        mLength = length;
    }

    public int getId() {
        return mId;
    }

    public void setId(int id) {
        mId = id;
    }

    public String getName() {
        return mName;
    }

    public void setName(String name) {
        mName = name;
    }

    public long getTime() {
        return mTime;
    }

    public void setTime(long time) {
        mTime = time;
    }

    public static final Parcelable.Creator<RecordingItem> CREATOR =
            new Parcelable.Creator<RecordingItem>() {
                @Override
                public RecordingItem createFromParcel(Parcel in) {
                    return new RecordingItem(in);
                }

                @Override
                public RecordingItem[] newArray(int size) {
                    return new RecordingItem[size];
                }
            };

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(mId);
        dest.writeLong(mLength);
        dest.writeLong(mTime);
        dest.writeString(mFilePath);
        dest.writeString(mName);
    }

    @Override
    public int describeContents() {
        return 0;
    }
}
