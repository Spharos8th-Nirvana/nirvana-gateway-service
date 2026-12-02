package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 7: 하위 서비스에는 Authorization 없이 게이트웨이가 붙인 신원 헤더와 공유 시크릿만 간다.
 */
class DownstreamIdentityIntegrationTest extends GatewayIntegrationTestSupport {

	private static final String ACCOUNT = "22222222-2222-2222-2222-222222222222";
	private static final String SID = "44444444-4444-4444-4444-444444444444";

	@Test
	void 로그인한_요청에는_토큰의_신원과_세션ID와_시크릿이_붙고_Authorization은_없다() {
		String token = TestJwt.token().subject(ACCOUNT).claim("accountType", "OPERATOR").claim("sid", SID).bearer();

		send(HttpMethod.GET, "/api/v1/bookings", token)
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['authorization']").doesNotExist()
				.jsonPath("$.headers['x-user-id']").isEqualTo(ACCOUNT)
				.jsonPath("$.headers['x-account-type']").isEqualTo("OPERATOR")
				.jsonPath("$.headers['x-session-id']").isEqualTo(SID)
				.jsonPath("$.headers['x-internal-token']").isEqualTo(INTERNAL_SECRET);
	}

	@Test
	void 클라이언트가_보낸_신원헤더는_토큰_값으로_바뀐다() {
		client.get().uri("/api/v1/bookings")
				.header(HttpHeaders.AUTHORIZATION, TestJwt.token().subject(ACCOUNT).claim("sid", SID).bearer())
				.header("X-User-Id", "someone-else")
				.header("X-Account-Type", "ADMIN")
				.header("X-Internal-Token", "forged")
				.header("X-Session-Id", "other-session")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-user-id']").isEqualTo(ACCOUNT)
				.jsonPath("$.headers['x-account-type']").isEqualTo("USER")
				.jsonPath("$.headers['x-session-id']").isEqualTo(SID)
				.jsonPath("$.headers['x-internal-token']").isEqualTo(INTERNAL_SECRET);
	}

	@Test
	void 익명_요청에는_신원_헤더가_모두_없다() {
		send(HttpMethod.GET, "/api/v1/temples/abc", null)
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-user-id']").doesNotExist()
				.jsonPath("$.headers['x-account-type']").doesNotExist()
				.jsonPath("$.headers['x-session-id']").doesNotExist()
				.jsonPath("$.headers['x-internal-token']").doesNotExist();
	}

	@Test
	void 공개경로에_잘못된_토큰을_보내도_헤더없이_익명으로_간다() {
		send(HttpMethod.GET, "/api/v1/temples/abc", "Bearer garbage")
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['authorization']").doesNotExist()
				.jsonPath("$.headers['x-user-id']").doesNotExist()
				.jsonPath("$.headers['x-internal-token']").doesNotExist();
	}

	@Test
	void 공개경로에_유효한_토큰을_보내면_신원을_유지한다() {
		send(HttpMethod.GET, "/api/v1/temples/abc", TestJwt.token().subject(ACCOUNT).bearer())
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-user-id']").isEqualTo(ACCOUNT)
				.jsonPath("$.headers['x-internal-token']").isEqualTo(INTERNAL_SECRET);
	}

	@Test
	void 공개경로에서_폐기된_세션은_헤더없이_익명으로_간다() {
		redis.opsForValue().set("auth:revoked-sid:s-9", "1").block();
		send(HttpMethod.GET, "/api/v1/temples/abc", TestJwt.token().subject(ACCOUNT).claim("sid", "s-9").bearer())
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-user-id']").doesNotExist()
				.jsonPath("$.headers['x-session-id']").doesNotExist()
				.jsonPath("$.headers['x-internal-token']").doesNotExist();
	}

	@Test
	void 로그인_라우트를_거친_익명_요청에도_헤더가_없다() {
		send(HttpMethod.POST, "/api/v1/auth/login", null)
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-internal-token']").doesNotExist();
	}

	private WebTestClient.ResponseSpec send(HttpMethod method, String path, String authorization) {
		WebTestClient.RequestBodySpec spec = client.method(method).uri(path);
		if (authorization != null) {
			spec.header(HttpHeaders.AUTHORIZATION, authorization);
		}
		return spec.exchange();
	}
}
