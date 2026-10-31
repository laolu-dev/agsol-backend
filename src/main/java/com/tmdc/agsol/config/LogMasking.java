package com.tmdc.agsol.config;

/** Keeps personal data out of logs while leaving enough to tell users apart. */
public final class LogMasking {
    private LogMasking() {
    }

    /** "ada.farmer@example.com" becomes "a***@example.com". */
    public static String email(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
