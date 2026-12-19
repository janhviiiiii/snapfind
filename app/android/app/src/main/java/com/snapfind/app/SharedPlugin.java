package com.snapfind.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Takes pictures and PDFs that other apps send through Android's Share menu, and passes them to the web app. */
@CapacitorPlugin(name = "Shared")
public class SharedPlugin extends Plugin {
    private final List<JSObject> waiting = new ArrayList<>();
    private int failed;

    @Override
    public void load() {
        // Anything still here is from an earlier share that has already been uploaded
        File[] old = folder().listFiles();
        if (old != null) for (File f : old) f.delete();
        receive(getActivity().getIntent());
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        receive(intent);
    }

    /** Copies the files straight away, because permission to read them can end at any time. */
    private void receive(Intent intent) {
        if (intent == null || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Uri one = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (one != null) uris.add(one);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            List<Uri> many = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (many != null) uris.addAll(many);
        }
        if (uris.isEmpty()) return;
        intent.setAction(Intent.ACTION_MAIN); // so turning the phone doesn't add them twice
        execute(() -> {
            for (Uri uri : uris) copy(uri);
            notifyListeners("arrived", new JSObject());
        });
    }

    private void copy(Uri uri) {
        // Only files another app really offers, never a path into this app's own storage
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme()) || (getContext().getPackageName() + ".fileprovider").equals(uri.getAuthority())) return;
        ContentResolver files = getContext().getContentResolver();
        String name = "Shared";
        try (Cursor c = files.query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
        } catch (RuntimeException noName) {
            // Some apps don't say. The picture still works.
        }
        try (InputStream in = files.openInputStream(uri)) {
            if (in == null) return;
            File copy = File.createTempFile("shared", null, folder());
            try (OutputStream out = new FileOutputStream(copy)) {
                byte[] part = new byte[65536];
                for (int n; (n = in.read(part)) > 0; ) out.write(part, 0, n);
            }
            JSObject file = new JSObject();
            file.put("path", copy.getAbsolutePath());
            file.put("name", name);
            file.put("type", files.getType(uri));
            synchronized (waiting) {
                waiting.add(file);
            }
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("SnapFind", "Could not take in a shared file", e);
            synchronized (waiting) {
                failed++;
            }
        }
    }

    private File folder() {
        File f = new File(getContext().getCacheDir(), "shared");
        f.mkdirs();
        return f;
    }

    /** Hands each file over once. */
    @PluginMethod
    public void take(PluginCall call) {
        JSArray files = new JSArray();
        JSObject out = new JSObject();
        synchronized (waiting) {
            for (JSObject f : waiting) files.put(f);
            waiting.clear();
            out.put("failed", failed);
            failed = 0;
        }
        out.put("files", files);
        call.resolve(out);
    }
}
