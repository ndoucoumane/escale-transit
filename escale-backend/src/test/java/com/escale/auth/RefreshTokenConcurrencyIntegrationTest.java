package com.escale.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.escale.support.AbstractIntegrationTest;
import com.escale.support.AuthTestClient.Tokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Plusieurs onglets rafraîchissent simultanément avec le même jeton : un seul doit réussir
 * (rotation atomique en base), sans que la session soit révoquée pour autant.
 */
class RefreshTokenConcurrencyIntegrationTest extends AbstractIntegrationTest {

    private static final int CONCURRENT_REQUESTS = 8;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void concurrentRefreshWithSameTokenSucceedsExactlyOnce() throws Exception {
        data.user("agent@escale.test", "TRANSIT_AGENT");
        Tokens tokens = auth.login(mockMvc, "agent@escale.test");

        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS)) {
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                Callable<Integer> refresh = () -> {
                    start.await();
                    return mockMvc.perform(post("/api/v1/auth/refresh").cookie(tokens.refreshCookie()))
                            .andReturn().getResponse().getStatus();
                };
                results.add(executor.submit(refresh));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            assertThat(statuses).filteredOn(code -> code == 200).hasSize(1);
            assertThat(statuses).filteredOn(code -> code == 401).hasSize(CONCURRENT_REQUESTS - 1);
        }

        assertThat(jdbcTemplate.queryForObject("select count(*) from auth_session where revoked_at is null", Integer.class))
                .as("la session survit aux requêtes concurrentes légitimes")
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select count(*) from refresh_token where consumed_at is null", Integer.class))
                .as("un seul nouveau jeton émis")
                .isEqualTo(1);
    }
}
