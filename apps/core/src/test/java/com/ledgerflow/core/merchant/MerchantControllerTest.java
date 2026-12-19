
package com.ledgerflow.core.merchant;

import com.ledgerflow.core.SecurityConfig;
import com.ledgerflow.core.security.JwtService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.springframework.http.MediaType;
import org.mockito.Mockito;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ledgerflow.core.apikey.ApiKeyRepository;
import com.ledgerflow.core.merchant.MerchantRepository;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MerchantController.class)
@Import(SecurityConfig.class)
class MerchantControllerTest {


    @MockitoBean
    private ApiKeyRepository apiKeyRepository;

    @MockitoBean
    private MerchantRepository merchantRepository;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private MerchantService merchantService;

    @Test
    void unauthenticatedUserShouldReceive401() throws Exception {

        mockMvc.perform(get("/admin/merchants"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "MERCHANT_USER")
    void merchantUserShouldReceive403() throws Exception {

        mockMvc.perform(get("/admin/merchants"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_ADMIN")
    void platformAdminShouldReceive200() throws Exception {

        mockMvc.perform(get("/admin/merchants"))
                .andExpect(status().isOk());
    }


    @Test
    void unauthenticatedUserShouldNotCreateMerchant() throws Exception {

        mockMvc.perform(post("/admin/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "name": "Test Merchant",
                                "email": "merchant@example.com",
                                "feeBps": 200,
                                "settlementCutoff": "18:00:00"
                            }
                            """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "MERCHANT_USER")
    void merchantUserShouldNotCreateMerchant() throws Exception {

        mockMvc.perform(post("/admin/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "name": "Test Merchant",
                                "email": "merchant@example.com",
                                "feeBps": 200,
                                "settlementCutoff": "18:00:00"
                            }
                            """))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_ADMIN")
    void platformAdminShouldCreateMerchant() throws Exception {

        Merchant merchant = Mockito.mock(Merchant.class);

        Mockito.when(merchantService.createMerchant(
                "Test Merchant",
                "merchant@example.com",
                200,
                java.time.LocalTime.of(18, 0)
        )).thenReturn(merchant);

        mockMvc.perform(post("/admin/merchants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "name": "Test Merchant",
                                "email": "merchant@example.com",
                                "feeBps": 200,
                                "settlementCutoff": "18:00:00"
                            }
                            """))
                .andExpect(status().isCreated());
    }

}
