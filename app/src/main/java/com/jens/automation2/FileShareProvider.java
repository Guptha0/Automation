package com.jens.automation2;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;

public class FileShareProvider extends ContentProvider
{
    public static String getAuthority()
    {
        return BuildConfig.APPLICATION_ID + ".fileprovider";
    }

    public static String buildUriString(String fileName)
    {
        return "content://" + getAuthority() + "/" + fileName;
    }

    public static Uri buildUri(String fileName)
    {
        return Uri.parse(buildUriString(fileName));
    }

    @Override
    public boolean onCreate()
    {
        return true;
    }

    @Nullable
    @Override
    public Cursor query(@NonNull Uri uri, @Nullable String[] projection, @Nullable String selection, @Nullable String[] selectionArgs, @Nullable String sortOrder)
    {
        return null;
    }

    @Nullable
    @Override
    public String getType(@NonNull Uri uri)
    {
        String name = uri != null ? uri.getLastPathSegment() : null;
        if ("call_screening_export.csv".equals(name))
            return "text/csv";
        if ("call_screening_export.json".equals(name))
            return "application/json";
        return "application/zip";
    }

    @Nullable
    @Override
    public Uri insert(@NonNull Uri uri, @Nullable ContentValues values)
    {
        return null;
    }

    @Override
    public int delete(@NonNull Uri uri, @Nullable String selection, @Nullable String[] selectionArgs)
    {
        return 0;
    }

    @Override
    public int update(@NonNull Uri uri, @Nullable ContentValues values, @Nullable String selection, @Nullable String[] selectionArgs)
    {
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(@NonNull Uri uri, @NonNull String mode) throws FileNotFoundException
    {
        if (!"r".equals(mode))
            throw new SecurityException("Read-only access permitted");

        Context ctx = getContext();
        if (ctx == null)
            throw new FileNotFoundException("Context unavailable");

        File cacheDir = ctx.getCacheDir();
        String requested = (uri != null) ? uri.getLastPathSegment() : null;
        String safeFileName;
        if ("call_screening_export.csv".equals(requested))
            safeFileName = "call_screening_export.csv";
        else if ("call_screening_export.json".equals(requested))
            safeFileName = "call_screening_export.json";
        else
            safeFileName = Settings.zipFileName;

        File privateFile = new File(cacheDir, safeFileName);
        try
        {
            String cacheCanonical = cacheDir.getCanonicalPath();
            String fileCanonical = privateFile.getCanonicalPath();
            if (!fileCanonical.startsWith(cacheCanonical + File.separator))
                throw new SecurityException("Path traversal blocked");
        }
        catch (IOException e)
        {
            throw new FileNotFoundException("Invalid file path");
        }

        return ParcelFileDescriptor.open(privateFile, ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
