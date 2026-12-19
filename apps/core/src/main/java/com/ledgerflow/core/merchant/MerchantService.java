
package com.ledgerflow.core.merchant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;

@Service
public class MerchantService {

    private final MerchantRepository merchantRepository;

    public MerchantService(MerchantRepository merchantRepository) {
        this.merchantRepository = merchantRepository;
    }

    @Transactional
    public Merchant createMerchant(
            String name,
            String email,
            int feeBps,
            LocalTime settlementCutoff) {

        Merchant merchant = new Merchant(
                name,
                email,
                feeBps,
                settlementCutoff
        );

        merchant.setStatus(MerchantStatus.PENDING);

        return merchantRepository.save(merchant);
    }

    @Transactional(readOnly = true)
    public List<Merchant> getAllMerchants() {
        return merchantRepository.findAll();
    }
}
