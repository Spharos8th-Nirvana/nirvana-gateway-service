package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 8: 로그인 3종은 IP당 1분 20회 (기본 IP 판별: X-Forwarded-For 마지막 값).
 */
class LoginRateLimitIntegrationTest extends GatewayIntegrationTestSupport {

	@Test
	void 같은_IP로_21번째_로그인은_429_RATE_LIMITED() {
		for (int i = 1; i <= 20; i++) {
			login("/api/v1/auth/login", "1.1.1.1").expectStatus().isOk();
		}
		login("/api/v1/auth/login", "1.1.1.1")
				.expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
				.expectBody()
				.jsonPath("$.success").isEqualTo(false)
				.jsonPath("$.error.code").isEqualTo("RATE_LIMITED");
	}

	@Test
	void 제한_후_3초가_지나면_다시_1번_통과() throws InterruptedException {
		for (int i = 1; i <= 20; i++) {
			login("/api/v1/auth/login", "1.1.1.1").expectStatus().isOk();
		}
		login("/api/v1/auth/login", "1.1.1.1").expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

		Thread.sleep(3_100);

		login("/api/v1/auth/login", "1.1.1.1").expectStatus().isOk();
		login("/api/v1/auth/login", "1.1.1.1").expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	void 로그인_3종은_같은_IP의_횟수를_함께_센다() {
		String[] paths = {"/api/v1/auth/login", "/api/v1/auth/operators/login", "/api/v1/auth/admins/login"};
		for (int i = 0; i < 20; i++) {
			login(paths[i % 3], "1.1.1.1").expectStatus().isOk();
		}
		login("/api/v1/auth/admins/login", "1.1.1.1").expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	void 다른_IP는_따로_센다() {
		for (int i = 1; i <= 20; i++) {
			login("/api/v1/auth/login", "1.1.1.1").expectStatus().isOk();
		}
		login("/api/v1/auth/login", "2.2.2.2").expectStatus().isOk();
	}

	@Test
	void X_Forwarded_For_앞쪽을_바꿔도_마지막_값으로_센다() {
		for (int i = 1; i <= 20; i++) {
			login("/api/v1/auth/login", "9.9.9." + i + ", 1.1.1.1").expectStatus().isOk();
		}
		login("/api/v1/auth/login", "8.8.8.8, 1.1.1.1").expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
	}

	@Test
	void 로그인이_아닌_경로는_제한이_없다() {
		for (int i = 1; i <= 25; i++) {
			client.post().uri("/api/v1/auth/signup")
					.header("X-Forwarded-For", "1.1.1.1")
					.exchange()
					.expectStatus().isOk();
		}
	}

	private WebTestClient.ResponseSpec login(String path, String forwardedFor) {
		return client.post().uri(path).header("X-Forwarded-For", forwardedFor).exchange();
	}
}
