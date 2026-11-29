
package com.ledgerflow.core;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record Money(long amountMinor) {

    public Money add(Money other) {
        return new Money(Math.addExact(this.amountMinor, other.amountMinor));
    }

    public Money subtract(Money other) {
        return new Money(Math.subtractExact(this.amountMinor, other.amountMinor));
    }

    public Money calculateFee(int feeBps) {
        if (feeBps < 0 || feeBps > 10000) {
            throw new IllegalArgumentException("Invalid fee basis points");
        }

        long fee = BigDecimal.valueOf(amountMinor)
                .multiply(BigDecimal.valueOf(feeBps))
                .divide(BigDecimal.valueOf(10000), 0, RoundingMode.HALF_UP)
                .longValueExact();

        return new Money(fee);
    }
}
