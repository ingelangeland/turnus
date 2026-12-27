package no.turnus.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Datoene her er bare eksempler. */
public class RotationRulesTest {

    // ---- kontroll av verdiene ----

    @Test public void godtarVanligeRotasjoner() {
        assertTrue(RotationRules.isValid(15, 27, "2030-01-07"));
        assertTrue(RotationRules.isValid(15, 20, "2030-06-30"));
        assertTrue(RotationRules.isValid(4, 3, "2030-02-28"));
    }

    @Test public void godtarGrensene() {
        assertTrue(RotationRules.isValid(1, 1, "2030-01-01"));
        assertTrue(RotationRules.isValid(120, 200, "2030-12-31"));
        assertTrue(RotationRules.isValid(14, 28, "2028-02-29")); // skuddår
    }

    @Test public void avviserDagerUtenforGrensene() {
        assertFalse(RotationRules.isValid(0, 27, "2030-01-07"));
        assertFalse(RotationRules.isValid(121, 27, "2030-01-07"));
        assertFalse(RotationRules.isValid(15, 0, "2030-01-07"));
        assertFalse(RotationRules.isValid(15, 201, "2030-01-07"));
        assertFalse(RotationRules.isValid(-5, 27, "2030-01-07"));
    }

    @Test public void avviserUgyldigeDatoer() {
        assertFalse(RotationRules.isValid(15, 27, null));
        assertFalse(RotationRules.isValid(15, 27, ""));
        assertFalse(RotationRules.isValid(15, 27, "2030-02-30"));
        assertFalse(RotationRules.isValid(15, 27, "2029-02-29")); // ikke skuddår
        assertFalse(RotationRules.isValid(15, 27, "2030-13-01"));
        assertFalse(RotationRules.isValid(15, 27, "2030-1-7"));
        assertFalse(RotationRules.isValid(15, 27, "07.01.2030"));
        assertFalse(RotationRules.isValid(15, 27, "2030-01-07T00:00"));
        assertFalse(RotationRules.isValid(15, 27, " 2030-01-07"));
        assertFalse(RotationRules.isValid(15, 27, "+12030-01-07"));
    }

    // ---- hvem som får lese ----

    @Test public void carlinkMedRiktigSignaturFaarLese() {
        assertTrue(RotationRules.isAllowed(new String[]{"no.carlink.sender"}, true));
    }

    @Test public void ukjentAppFaarIngenRad() {
        assertFalse(RotationRules.isAllowed(new String[]{"com.example.ukjent"}, true));
        assertFalse(RotationRules.isAllowed(new String[]{"com.example.ukjent"}, false));
    }

    @Test public void carlinkNavnMedFeilSignaturFaarIngenRad() {
        assertFalse(RotationRules.isAllowed(new String[]{"no.carlink.sender"}, false));
    }

    @Test public void ingenPakkeFaarIngenRad() {
        assertFalse(RotationRules.isAllowed(null, true));
        assertFalse(RotationRules.isAllowed(new String[0], true));
    }

    @Test public void lignendeNavnFaarIngenRad() {
        assertFalse(RotationRules.isAllowed(new String[]{"no.carlink.sender.fake"}, true));
        assertFalse(RotationRules.isAllowed(new String[]{"no.carlink"}, true));
    }

    @Test public void sertifikatetGjoresOmRiktig() {
        byte[] b = RotationRules.hex(RotationRules.ALLOWED_CERT_SHA256);
        assertEquals(32, b.length);
        assertEquals((byte) 0x53, b[0]);
        assertEquals((byte) 0xce, b[31]);
        assertArrayEquals(new byte[]{(byte) 0x0a, (byte) 0xff}, RotationRules.hex("0aff"));
    }
}
