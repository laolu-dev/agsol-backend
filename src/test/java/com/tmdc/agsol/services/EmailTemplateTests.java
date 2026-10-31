package com.tmdc.agsol.services;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The API tests mock EmailService, so the real template and code check are covered here. */
@SpringBootTest
@ActiveProfiles("test")
class EmailTemplateTests {

    @Autowired
    private TemplateEngine templateEngine;

    @ParameterizedTest
    @ValueSource(strings = {"4821", "482193"})
    void loginEmailShowsEveryDigit(String code) {
        assertThatCode(() -> EmailService.validateOtpCode(code)).doesNotThrowAnyException();

        Context context = new Context();
        context.setVariable("userName", "Ada");
        context.setVariable("otp", code);
        context.setVariable("otpDigits", code.chars().mapToObj(Character::toString).toList());
        context.setVariable("expiryMinutes", 5);
        String html = templateEngine.process("login-otp", context);

        for (char digit : code.toCharArray()) {
            assertThat(html).contains(">" + digit + "</td>");
        }
        assertThat(html.split("width: 48px").length - 1).isEqualTo(code.length());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123", "12a456", "123456789"})
    void malformedCodesAreRejected(String code) {
        assertThatThrownBy(() -> EmailService.validateOtpCode(code)).isInstanceOf(IllegalArgumentException.class);
    }
}
