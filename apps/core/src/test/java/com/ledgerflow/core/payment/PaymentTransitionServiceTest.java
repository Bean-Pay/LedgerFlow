
package com.ledgerflow.core.payment;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import({PaymentTransitionService.class, PaymentStateMachine.class})
class PaymentTransitionServiceTest {

    @Autowired
    private PaymentTransitionService paymentTransitionService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldUpdatePaymentAndCreateEvent() {

        Merchant merchant = createMerchant();

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchant.getId(),
                        50000L,
                        "INR",
                        "ORDER-TRANSITION-001"
                )
        );

        Payment updatedPayment = paymentTransitionService.transition(
                payment.getId(),
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "SYSTEM"
        );

        assertThat(updatedPayment.getStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);

        var events = paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(payment.getId());

        assertThat(events).hasSize(1);
        assertThat(events.get(0).getFromStatus())
                .isEqualTo(PaymentStatus.CREATED);
        assertThat(events.get(0).getToStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(events.get(0).getReason())
                .isEqualTo("Bank approved payment");
    }

    @Test
    void shouldRejectInvalidTransitionWithoutCreatingEvent() {

        Merchant merchant = createMerchant();

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchant.getId(),
                        50000L,
                        "INR",
                        "ORDER-TRANSITION-002"
                )
        );

        assertThatThrownBy(() ->
                paymentTransitionService.transition(
                        payment.getId(),
                        PaymentStatus.CAPTURED,
                        "Invalid direct capture",
                        "SYSTEM"
                )
        ).isInstanceOf(IllegalStateException.class);

        assertThat(paymentRepository.findById(payment.getId())
                .orElseThrow()
                .getStatus())
                .isEqualTo(PaymentStatus.CREATED);

        assertThat(paymentEventRepository
                .findByPaymentIdOrderByCreatedAtAsc(payment.getId()))
                .isEmpty();
    }

    @Test
    void shouldThrowExceptionWhenPaymentDoesNotExist() {

        UUID missingPaymentId = UUID.randomUUID();

        assertThatThrownBy(() ->
                paymentTransitionService.transition(
                        missingPaymentId,
                        PaymentStatus.AUTHORIZED,
                        "Bank approved payment",
                        "SYSTEM"
                )
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Payment not found");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldRollbackEventWhenPaymentUpdateFails() {

        Merchant merchant = createMerchant();

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchant.getId(),
                        50000L,
                        "INR",
                        "ORDER-TRANSITION-ROLLBACK"
                )
        );

        jdbcTemplate.execute("""
            CREATE OR REPLACE FUNCTION payment.reject_authorized_transition_test()
            RETURNS trigger AS $$
            BEGIN
                IF NEW.status = 'AUTHORIZED' THEN
                    RAISE EXCEPTION 'Simulated payment update failure';
                END IF;
                RETURN NEW;
            END;
            $$ LANGUAGE plpgsql
            """);

        jdbcTemplate.execute("""
            CREATE TRIGGER reject_authorized_transition_test
            BEFORE UPDATE ON payment.payments
            FOR EACH ROW
            EXECUTE FUNCTION payment.reject_authorized_transition_test()
            """);

        try {
            assertThatThrownBy(() ->
                    paymentTransitionService.transition(
                            payment.getId(),
                            PaymentStatus.AUTHORIZED,
                            "Bank approved payment",
                            "SYSTEM"
                    )
            ).isInstanceOf(RuntimeException.class);

            Payment savedPayment = paymentRepository.findById(payment.getId())
                    .orElseThrow();

            assertThat(savedPayment.getStatus())
                    .isEqualTo(PaymentStatus.CREATED);

            assertThat(paymentEventRepository
                    .findByPaymentIdOrderByCreatedAtAsc(payment.getId()))
                    .isEmpty();

        } finally {
        // Remove the temporary trigger
        jdbcTemplate.execute(
                "DROP TRIGGER IF EXISTS reject_authorized_transition_test ON payment.payments"
        );

        // Remove the temporary database function
        jdbcTemplate.execute(
                "DROP FUNCTION IF EXISTS payment.reject_authorized_transition_test()"
        );

        // Clean up test data
        jdbcTemplate.update(
                "DELETE FROM payment.payment_events WHERE payment_id = ?",
                payment.getId()
        );

        jdbcTemplate.update(
                "DELETE FROM payment.payments WHERE id = ?",
                payment.getId()
        );

        jdbcTemplate.update(
                "DELETE FROM merchant.merchants WHERE id = ?",
                merchant.getId()
        );
    }
    }

    private Merchant createMerchant() {

        Merchant merchant = new Merchant(
                "Transition Test Merchant",
                "transition-test@example.com",
                200,
                LocalTime.of(18, 0)
        );

        return merchantRepository.saveAndFlush(merchant);
    }
}
