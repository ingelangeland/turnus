package no.turnus.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Lagrer den gjeldende rotasjonen privat i appen, så RotationProvider kan dele den. */
final class RotationStore {
    private RotationStore() { }

    private static final String PREFS = "rotation";

    static final class Rotation {
        final int on, off;
        final String start;
        Rotation(int on, int off, String start) { this.on = on; this.off = off; this.start = start; }
    }

    /** Lagrer bare gyldige verdier. Varsler lesere bare når noe faktisk er endret. */
    static synchronized boolean save(Context ctx, int on, int off, String start) {
        if (!RotationRules.isValid(on, off, start)) return false;
        Rotation cur = load(ctx);
        if (cur != null && cur.on == on && cur.off == off && cur.start.equals(start)) return false;
        boolean ok = prefs(ctx).edit()
                .putInt("on", on).putInt("off", off).putString("start", start)
                .commit();
        if (ok) ctx.getContentResolver().notifyChange(RotationProvider.URI, null);
        return ok;
    }

    static Rotation load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        int on = p.getInt("on", 0), off = p.getInt("off", 0);
        String start = p.getString("start", null);
        return RotationRules.isValid(on, off, start) ? new Rotation(on, off, start) : null;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
