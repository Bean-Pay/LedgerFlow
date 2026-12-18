
package com.ledgerflow.core.merchant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record CreateMerchantRequest(

        @NotBlank
        String name,

        @NotBlank
        @Email
        String email,

        @Min(0)
        @Max(10000)
        int feeBps,

        @NotNull
        LocalTime settlementCutoff

) {
}
