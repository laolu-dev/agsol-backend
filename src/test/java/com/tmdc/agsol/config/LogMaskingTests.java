package com.tmdc.agsol.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LogMaskingTests {

    @Test
    void keepsOnlyTheFirstLetterAndDomain() {
        assertThat(LogMasking.email("ada.farmer@example.com")).isEqualTo("a***@example.com");
        assertThat(LogMasking.email("a@example.com")).isEqualTo("a***@example.com");
    }

    @Test
    void handlesValuesThatAreNotEmails() {
        assertThat(LogMasking.email(null)).isNull();
        assertThat(LogMasking.email("no-at-sign")).isEqualTo("***");
        assertThat(LogMasking.email("@example.com")).isEqualTo("***");
    }
}
