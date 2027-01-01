package com.tenpearls.contactmanagement.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginIdentifiersTest {

    @Test
    void normalizesPhoneSeparatorsIncludingTabs() {
        assertThat(LoginIdentifiers.normalizePhone("+1\t(555)\t123-4567"))
                .isEqualTo("+15551234567");
        assertThat(LoginIdentifiers.normalize(" \t+1 (555) 123-4567\t "))
                .isEqualTo("+15551234567");
    }

    @Test
    void returnsNullForTabOnlyPhone() {
        assertThat(LoginIdentifiers.normalizePhone("\t ")).isNull();
    }
}
