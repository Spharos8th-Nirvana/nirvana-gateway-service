package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 8: client-ip: remote-address 이면 X-Forwarded-For를 무시하고 연결 주소로 센다.
 */
@TestPropertySource(properties = "gateway.rate-limit.client-ip=remote-address")
class LoginRateLimitRemoteAddressIntegrationTest extends GatewayIntegrationTestSupport {

	@Test
	void X_Forwarded_For를_바꿔_보내도_같은_IP로_센다() {
		for (int i = 1; i <= 20; i++) {
			client.post().uri("/api/v1/auth/login")
					.header("X-Forwarded-For", "9.9.9." + i)
					.exchange()
					.expectStatus().isOk();
		}
		client.post().uri("/api/v1/auth/login")
				.header("X-Forwarded-For", "7.7.7.7")
				.exchange()
				.expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
				.expectBody().jsonPath("$.error.code").isEqualTo("RATE_LIMITED");
	}
}
