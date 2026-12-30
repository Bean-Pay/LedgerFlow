
package com.ledgerflow.core.payment.bank;

import java.util.function.Predicate;

public class BankFailurePredicate implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable exception) {

        // Network timeout
        if (exception instanceof BankTimeoutException) {
            return true;
        }

        // Connection failure
        if (exception instanceof BankCommunicationException) {
            return true;
        }

        // Only HTTP 5xx responses count as bank failures
        if (exception instanceof BankHttpException httpException) {
            return httpException.getStatusCode() >= 500;
        }

        return false;
    }
}
