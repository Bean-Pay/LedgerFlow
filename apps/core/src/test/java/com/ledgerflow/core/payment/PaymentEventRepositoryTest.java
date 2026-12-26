
package com.ledgerflow.core.payment;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class PaymentEventRepositoryTest {

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSavePaymentEvent() {

        Merchant merchant = createMerchant();

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchant.getId(),
                        50000L,
                        "INR",
                        "ORDER-EVENT-001"
                )
        );

        PaymentEvent event = new PaymentEvent(
                payment.getId(),
                PaymentStatus.CREATED,
                PaymentStatus.AUTHORIZED,
                "Bank approved payment",
                "SYSTEM"
        );

        PaymentEvent saved =
                paymentEventRepository.saveAndFlush(event);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPaymentId()).isEqualTo(payment.getId());
        assertThat(saved.getFromStatus())
                .isEqualTo(PaymentStatus.CREATED);
        assertThat(saved.getToStatus())
                .isEqualTo(PaymentStatus.AUTHORIZED);
    }

    @Test
    void shouldRetrieveEventsInChronologicalOrder() {

        Merchant merchant = createMerchant();

        Payment payment = paymentRepository.saveAndFlush(
                new Payment(
                        merchant.getId(),
                        50000L,
                        "INR",
                        "ORDER-EVENT-002"
                )
        );

        PaymentEvent first = paymentEventRepository.saveAndFlush(
                new PaymentEvent(
                        payment.getId(),
                        null,
                        PaymentStatus.CREATED,
                        "Payment created",
                        "SYSTEM"
                )
        );

        PaymentEvent second = paymentEventRepository.saveAndFlush(
                new PaymentEvent(
                        payment.getId(),
                        PaymentStatus.CREATED,
                        PaymentStatus.AUTHORIZED,
                        "Bank approved payment",
                        "SYSTEM"
                )
        );

        // Give the events different timestamps for a reliable ordering test.
        jdbcTemplate.update(
                "UPDATE payment.payment_events SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2026-12-24T10:00:00Z")),
                first.getId()
        );

        jdbcTemplate.update(
                "UPDATE payment.payment_events SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2026-12-24T10:01:00Z")),
                second.getId()
        );

        List<PaymentEvent> events =
                paymentEventRepository
                        .findByPaymentIdOrderByCreatedAtAsc(payment.getId());

        assertThat(events).hasSize(2);
        assertThat(events.get(0).getId()).isEqualTo(first.getId());
        assertThat(events.get(1).getId()).isEqualTo(second.getId());
    }

    private Merchant createMerchant() {

        Merchant merchant = new Merchant(
                "Payment Event Test Merchant",
                "payment-event-test@example.com",
                200,
                LocalTime.of(18, 0)
        );

        return merchantRepository.saveAndFlush(merchant);
    }
}
