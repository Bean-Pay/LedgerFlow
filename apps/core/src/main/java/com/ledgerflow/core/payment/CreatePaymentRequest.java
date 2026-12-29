
package com.ledgerflow.core.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreatePaymentRequest(

        @NotNull
        @Positive
        Long amountMinor,

        @NotBlank
        @Pattern(regexp = "^[A-Z]{3}$",
                message = "Currency must be a 3-letter uppercase code")
        String currency,

        @Size(max = 255)
        String orderRef

) {
}
