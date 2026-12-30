package dev.porthub.touch;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;

/**
 * A standalone game's only link to PortHub. Put this provider in the game activity's process,
 * at <applicationId>.porthub, and bracket the activity's lifetime with setRunning.
 * No game classes, file descriptors, paths or other runner operations cross this interface.
 */
public final class StandaloneTouchProvider extends ContentProvider {
    private static final String HOST = "dev.porthub";
    // Official PortHub release signer. Changing the trusted host requires rebuilding the port.
    private static final String HOST_SHA256 = "75c153dcc2c91342b9c87d17be790429f3e8595b4f60a6b9080eeeb50307c840";
    private static boolean running;

    public static synchronized void setRunning(boolean active) { running = active; }

    /** Also used to decide whether the quick menu can link back to PortHub. */
    public static String trustedHost(Context context) {
        if (Build.VERSION.SDK_INT < 28) return null;
        byte[] pin = new byte[32];
        for (int i = 0; i < pin.length; i++)
            pin[i] = (byte) Integer.parseInt(HOST_SHA256.substring(i * 2, i * 2 + 2), 16);
        return context.getPackageManager().hasSigningCertificate(HOST, pin, PackageManager.CERT_INPUT_SHA256) ? HOST : null;
    }

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        // Android verifies the calling package belongs to the caller's UID.
        if (!HOST.equals(getCallingPackage())) throw new SecurityException();
        long token = Binder.clearCallingIdentity();
        try {
            if (trustedHost(getContext()) == null) throw new SecurityException();
        } finally {
            Binder.restoreCallingIdentity(token);
        }
        return answer(getContext(), method, extras);
    }

    private static synchronized Bundle answer(Context context, String method, Bundle extras) {
        Bundle out = new Bundle();
        switch (method) {
            case "capabilities":
                out.putInt("protocol", 1);
                out.putStringArray("methods", new String[]{"status", "running", "touch"});
                break;
            case "status":
                out.putBoolean("running", running);
                break;
            case "touch":
                String json = extras == null ? null : extras.getString("settings");
                if (json != null) {
                    if (running) throw new IllegalStateException("Game is open");
                    if (!TouchStore.save(context, TouchSettings.fromJson(json)))
                        throw new IllegalStateException("Cannot save touch layout");
                }
                TouchSettings stored = TouchStore.load(context);
                out.putString("settings", stored == null ? "" : stored.toJson());
                break;
            default:
                throw new IllegalArgumentException("Unknown method");
        }
        return out;
    }

    @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
