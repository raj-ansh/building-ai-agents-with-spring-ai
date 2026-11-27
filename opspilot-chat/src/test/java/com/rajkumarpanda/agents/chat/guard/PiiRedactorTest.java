package com.rajkumarpanda.agents.chat.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiRedactorTest {

    @Test
    void cardNumbersAreRemovedInAnyCommonFormat() {
        assertThat(PiiRedactor.redact("Card 4111 1111 1111 1111, thanks"))
                .isEqualTo("Card [CARD], thanks");
        assertThat(PiiRedactor.redact("4111-1111-1111-1111"))
                .isEqualTo("[CARD]");
    }

    @Test
    void numbersThatFailTheLuhnCheckStay() {
        // 16 digits, but not a valid card number: a tracking number.
        assertThat(PiiRedactor.redact("Tracking 1234 5678 9012 3456"))
                .isEqualTo("Tracking 1234 5678 9012 3456");
    }

    @Test
    void aadhaarAndPanAreRemoved() {
        assertThat(PiiRedactor.redact("Aadhaar 2345 6789 0123, PAN ABCDE1234F"))
                .isEqualTo("Aadhaar [AADHAAR], PAN [PAN]");
    }

    @Test
    void whatTheAgentNeedsIsKept() {
        String message = "Where is KRT-10482? Call me on 98765 43210.";

        assertThat(PiiRedactor.redact(message)).isEqualTo(message);
    }
}
