
package com.ledgerflow.core.payment;

import com.ledgerflow.core.merchant.Merchant;
import com.ledgerflow.core.merchant.MerchantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(
        replace = AutoConfigureTestDatabase.Replace.NONE
)
class PaymentRepositoryTest {

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Test
    void shouldSaveAndRetrievePayment() {

        // Create a merchant for the payment.
        Merchant merchant = new Merchant(
                "Payment Test Merchant",
                "payment-test@example.com",
                200,
                LocalTime.of(18, 0)
        );

        Merchant savedMerchant = merchantRepository.save(merchant);

        // Create a payment using the saved merchant ID.
        Payment payment = new Payment(
                savedMerchant.getId(),
                50000L,
                "INR",
                "ORDER-TEST-001"
        );

        // Save the payment.
        Payment savedPayment = paymentRepository.save(payment);

        // Retrieve the payment using its generated ID.
        var retrievedPayment = paymentRepository.findById(
                savedPayment.getId()
        );

        // Verify the saved data.
        assertThat(retrievedPayment).isPresent();
        assertThat(retrievedPayment.get().getMerchantId())
                .isEqualTo(savedMerchant.getId());
        assertThat(retrievedPayment.get().getAmountMinor())
                .isEqualTo(50000L);
        assertThat(retrievedPayment.get().getCurrency())
                .isEqualTo("INR");
        assertThat(retrievedPayment.get().getStatus())
                .isEqualTo(PaymentStatus.CREATED);
    }

    @Test
    void shouldRejectPaymentWithZeroAmount() {

        Merchant merchant = merchantRepository.save(
                new Merchant(
                        "Zero Amount Test",
                        "zero-test@example.com",
                        200,
                        LocalTime.of(18, 0)
                )
        );

        Payment payment = new Payment(
                merchant.getId(),
                0L,
                "INR",
                "ORDER-ZERO"
        );

        paymentRepository.save(payment);

        assertThatThrownBy(() -> paymentRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectPaymentWithNegativeAmount() {

        Merchant merchant = merchantRepository.save(
                new Merchant(
                        "Negative Amount Test",
                        "negative-test@example.com",
                        200,
                        LocalTime.of(18, 0)
                )
        );

        Payment payment = new Payment(
                merchant.getId(),
                -500L,
                "INR",
                "ORDER-NEGATIVE"
        );

        paymentRepository.save(payment);

        assertThatThrownBy(() -> paymentRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectPaymentForNonExistingMerchant() {

        UUID nonExistingMerchantId = UUID.randomUUID();

        Payment payment = new Payment(
                nonExistingMerchantId,
                50000L,
                "INR",
                "ORDER-INVALID-MERCHANT"
        );

        paymentRepository.save(payment);

        assertThatThrownBy(() -> paymentRepository.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
