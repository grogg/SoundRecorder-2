# Keep line number information for crash stack traces while obfuscating source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Parcelable CREATOR fields for RecordingItem.
-keepclassmembers class com.joshuaglenlee.soundrecorder2.RecordingItem implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}
