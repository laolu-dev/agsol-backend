package com.tmdc.agsol.requests;

import java.util.Locale;

/** Emails are stored and looked up trimmed and lowercased, so "Ada@x.com " and "ada@x.com" are one account. */
final class EmailAddress {
    private EmailAddress() {
    }

    static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
