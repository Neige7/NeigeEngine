package pers.neige.engine.client.gui;

/** A surface can only send a bounded, single-line input as part of a declared GUI action. */
public final class SurfaceText {
    private SurfaceText() {}
    public static boolean accepts(String value) {
        if (value == null || value.length() > 256) return false;
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (Character.isISOControl(cp) || Character.getType(cp) == Character.SURROGATE
                    || Character.getType(cp) == Character.FORMAT || cp == 0x2028 || cp == 0x2029) return false;
            i += Character.charCount(cp);
        }
        return true;
    }
}
