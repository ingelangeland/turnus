package no.turnus.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;

/**
 * Deler rotasjonen med CarLink, bare for lesing:
 * content://no.turnus.app.rotation/rotation gir én rad (format, on_days, off_days, start).
 * Alle andre enn CarLink, signert med CarLinks sertifikat, får ingen rad.
 */
public class RotationProvider extends ContentProvider {
    static final String AUTHORITY = "no.turnus.app.rotation";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/rotation");
    static final String[] COLUMNS = {"format", "on_days", "off_days", "start"};
    private static final byte[] CERT = RotationRules.hex(RotationRules.ALLOWED_CERT_SHA256);

    @Override
    public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        MatrixCursor c = new MatrixCursor(COLUMNS, 1);
        Context ctx = getContext();
        if (ctx == null || !"/rotation".equals(uri.getPath()) || !callerAllowed(ctx)) return c;
        RotationStore.Rotation r = RotationStore.load(ctx);
        if (r != null) c.addRow(new Object[]{RotationRules.FORMAT, r.on, r.off, r.start});
        c.setNotificationUri(ctx.getContentResolver(), URI);
        return c;
    }

    private static boolean callerAllowed(Context ctx) {
        int uid = Binder.getCallingUid();
        PackageManager pm = ctx.getPackageManager();
        boolean cert;
        try {
            cert = pm.hasSigningCertificate(uid, CERT, PackageManager.CERT_INPUT_SHA256);
        } catch (Exception e) {
            cert = false;
        }
        return RotationRules.isAllowed(pm.getPackagesForUid(uid), cert);
    }

    @Override
    public String getType(Uri uri) { return "vnd.android.cursor.item/vnd.no.turnus.rotation"; }

    @Override
    public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
}
