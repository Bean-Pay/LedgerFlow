
package com.ledgerflow.core.payment;

import com.ledgerflow.core.risk.RiskAssessmentResult;
import com.ledgerflow.core.risk.RiskContext;
import com.ledgerflow.core.risk.RiskDecision;
import com.ledgerflow.core.risk.RiskEngine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentRiskAssessmentServiceTest {

    @Mock
    private RiskEngine riskEngine;

    @Mock
    private Payment payment;

    @InjectMocks
    private PaymentRiskAssessmentService assessmentService;

    private void mockPayment() {
        when(payment.getId()).thenReturn(UUID.randomUUID());
        when(payment.getMerchantId()).thenReturn(UUID.randomUUID());
        when(payment.getAmountMinor()).thenReturn(50000L);
        when(payment.getCurrency()).thenReturn("INR");
    }

    @Test
    void shouldReturnAllowDecisionWithoutChangingPayment() {
        mockPayment();

        RiskAssessmentResult expected = new RiskAssessmentResult(
                10, RiskDecision.ALLOW, List.of()
        );

        when(riskEngine.assess(any(RiskContext.class)))
                .thenReturn(expected);

        RiskAssessmentResult actual = assessmentService.assess(payment);

        assertThat(actual).isEqualTo(expected);
        verify(riskEngine).assess(any(RiskContext.class));
        verifyNoMoreInteractions(payment);
    }

    @Test
    void shouldReturnReviewDecisionWithoutChangingPayment() {
        mockPayment();

        RiskAssessmentResult expected = new RiskAssessmentResult(
                45, RiskDecision.REVIEW, List.of()
        );

        when(riskEngine.assess(any(RiskContext.class)))
                .thenReturn(expected);

        RiskAssessmentResult actual = assessmentService.assess(payment);

        assertThat(actual).isEqualTo(expected);
        verify(riskEngine).assess(any(RiskContext.class));
        verifyNoMoreInteractions(payment);
    }

    @Test
    void shouldReturnBlockDecisionWithoutChangingPayment() {
        mockPayment();

        RiskAssessmentResult expected = new RiskAssessmentResult(
                85, RiskDecision.BLOCK, List.of()
        );

        when(riskEngine.assess(any(RiskContext.class)))
                .thenReturn(expected);

        RiskAssessmentResult actual = assessmentService.assess(payment);

        assertThat(actual).isEqualTo(expected);
        verify(riskEngine).assess(any(RiskContext.class));
        verifyNoMoreInteractions(payment);
    }
}
