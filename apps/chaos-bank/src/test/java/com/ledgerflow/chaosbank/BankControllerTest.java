package com.ledgerflow.chaosbank;

import com.ledgerflow.chaosbank.controller.BankController;
import com.ledgerflow.chaosbank.controller.ChaosController;
import com.ledgerflow.chaosbank.dto.AuthorizeRequest;
import com.ledgerflow.chaosbank.dto.BankResponse;
import com.ledgerflow.chaosbank.dto.ChaosConfig;
import com.ledgerflow.chaosbank.dto.ChaosMode;
import com.ledgerflow.chaosbank.service.ChaosConfigService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BankControllerTest {

    @Test
    void authorize_returnsSameResponseForDuplicateIdempotencyKey() {
        ChaosConfigService chaosService = new ChaosConfigService();
        BankController controller = new BankController(chaosService);

        AuthorizeRequest req = new AuthorizeRequest("idem_123", "m_01", 50000L, "INR");

        BankResponse first = controller.authorize(req).getBody();
        BankResponse second = controller.authorize(req).getBody();

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(second.bankRef()).isEqualTo(first.bankRef());
        assertThat(second.status()).isEqualTo("APPROVED");
    }

    @Test
    void authorize_returnsDeclinedWhenChaosModeIsDecline() {
        ChaosConfigService chaosService = new ChaosConfigService();
        ChaosController chaosController = new ChaosController(chaosService);
        chaosController.updateConfig(new ChaosConfig(ChaosMode.DECLINE, 1.0, 5000L));

        BankController bankController = new BankController(chaosService);
        AuthorizeRequest req = new AuthorizeRequest("idem_456", "m_01", 50000L, "INR");

        BankResponse res = bankController.authorize(req).getBody();

        assertThat(res).isNotNull();
        assertThat(res.status()).isEqualTo("DECLINED");
    }

    @Test
    void chaosConfig_rejectsInvalidProbability() {
        ChaosConfigService chaosService = new ChaosConfigService();
        assertThatThrownBy(() -> chaosService.updateConfig(new ChaosConfig(ChaosMode.DECLINE, 1.5, 5000L)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}