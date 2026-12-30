
package com.ledgerflow.core.payment;

import com.ledgerflow.core.risk.RiskAssessmentResult;
import com.ledgerflow.core.risk.RiskContext;
import com.ledgerflow.core.risk.RiskEngine;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class PaymentRiskAssessmentService {

    private final RiskEngine riskEngine;

    public PaymentRiskAssessmentService(RiskEngine riskEngine) {
        this.riskEngine = riskEngine;
    }

    public RiskAssessmentResult assess(Payment payment) {

        RiskContext context = new RiskContext(
                payment.getId(),
                payment.getMerchantId(),
                payment.getAmountMinor(),
                payment.getCurrency(),
                Instant.now()
        );

        return riskEngine.assess(context);
    }
}
