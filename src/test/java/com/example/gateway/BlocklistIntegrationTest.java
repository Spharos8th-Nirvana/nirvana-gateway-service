package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 6: 유효한 토큰이라도 Redis 차단 키가 있으면 막는다.
 */
class BlocklistIntegrationTest extends GatewayIntegrationTestSupport {

	private static final String ACCOUNT = "11111111-1111-1111-1111-111111111111";
	private static final String SID = "session-1";

	private final String token = TestJwt.token().subject(ACCOUNT).claim("sid", SID).bearer();

	@Test
	void 차단키가_없으면_정상_통과() {
		request(HttpMethod.GET, "/api/v1/bookings").expectStatus().isOk();
	}

	@Test
	void 폐기된_세션은_보호경로_401_공개경로_익명통과() {
		put("auth:revoked-sid:" + SID);

		request(HttpMethod.GET, "/api/v1/bookings")
				.expectStatus().isUnauthorized()
				.expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
		request(HttpMethod.GET, "/api/v1/temples/abc").expectStatus().isOk();
	}

	@Test
	void 다른_세션이_폐기돼도_내_세션은_통과() {
		put("auth:revoked-sid:other-session");
		request(HttpMethod.GET, "/api/v1/bookings").expectStatus().isOk();
	}

	@Test
	void 차단된_계정은_보호경로_401() {
		put("auth:blocked-account:" + ACCOUNT);
		request(HttpMethod.GET, "/api/v1/bookings").expectStatus().isUnauthorized();
		request(HttpMethod.GET, "/api/v1/temples/abc").expectStatus().isOk();
	}

	@Test
	void 탈퇴유예_계정은_허용목록_밖이면_403() {
		put("auth:withdrawal-pending:" + ACCOUNT);

		request(HttpMethod.GET, "/api/v1/bookings")
				.expectStatus().isForbidden()
				.expectBody().jsonPath("$.error.code").isEqualTo("ACCOUNT_WITHDRAWAL_PENDING");
		request(HttpMethod.DELETE, "/api/v1/auth/me/withdrawal").expectStatus().isOk();
		request(HttpMethod.GET, "/api/v1/auth/me").expectStatus().isOk();
		request(HttpMethod.POST, "/api/v1/auth/logout").expectStatus().isOk();
		request(HttpMethod.GET, "/api/v1/temples/abc").expectStatus().isOk();
	}

	@Test
	void 폐기된_세션은_탈퇴유예_허용경로도_401() {
		put("auth:revoked-sid:" + SID);
		put("auth:withdrawal-pending:" + ACCOUNT);
		request(HttpMethod.DELETE, "/api/v1/auth/me/withdrawal").expectStatus().isUnauthorized();
	}

	private void put(String key) {
		redis.opsForValue().set(key, "1").block();
	}

	private WebTestClient.ResponseSpec request(HttpMethod method, String path) {
		return client.method(method).uri(path).header(HttpHeaders.AUTHORIZATION, token).exchange();
	}
}
