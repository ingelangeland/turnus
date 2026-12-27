package no.turnus.app;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Rene regler for delingen med CarLink. Ingen Android-kode, så de kan testes på PC. */
final class RotationRules {
    private RotationRules() { }

    static final int FORMAT = 1;
    static final String ALLOWED_PACKAGE = "no.carlink.sender";
    /** SHA-256 av signeringssertifikatet til CarLink på telefonen. */
    static final String ALLOWED_CERT_SHA256 =
            "530e00b3d825ea2bd53ab2f48d77489c838364656c29eb8d7399bb40361935ce";

    /** Samme grenser som innstillingene i appen: 1–120 dager på, 1–200 fri, en ekte dato yyyy-MM-dd. */
    static boolean isValid(int on, int off, String start) {
        if (on < 1 || on > 120 || off < 1 || off > 200) return false;
        if (start == null || !start.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        try {
            return LocalDate.parse(start).toString().equals(start);
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /** Den som spør får lese bare når den er CarLink og er signert med CarLinks sertifikat. */
    static boolean isAllowed(String[] packagesForCaller, boolean callerHasAllowedCert) {
        if (packagesForCaller == null || !callerHasAllowedCert) return false;
        for (String p : packagesForCaller) {
            if (ALLOWED_PACKAGE.equals(p)) return true;
        }
        return false;
    }

    static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return out;
    }
}
