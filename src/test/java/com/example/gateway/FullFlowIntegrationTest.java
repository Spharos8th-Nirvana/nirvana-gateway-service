package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 10: 사용자 한 명의 흐름으로 Step 1~9가 함께 동작하는지 확인한다.
 * 단계별 세부 경우는 각 단계 테스트에 있다.
 */
class FullFlowIntegrationTest extends GatewayIntegrationTestSupport {

	private static final String FRONT = "http://localhost:3000";
	private static final String ACCOUNT = "33333333-3333-3333-3333-333333333333";
	private static final String SID = "flow-session";

	@Test
	void 로그인부터_로그아웃까지() {
		// 1. 프론트 preflight (CORS)
		client.options().uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, FRONT)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization")
				.exchange()
				.expectStatus().isOk()
				.expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT);

		// 2. 토큰 없이 보호 경로 → 401 공통 형식 (CORS 헤더 포함)
		client.get().uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, FRONT)
				.exchange()
				.expectStatus().isUnauthorized()
				.expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT)
				.expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");

		// 3. 로그인 (공개 경로, 요청 제한 라우트) → auth로 경로 그대로 전달, 신원 헤더 없음
		client.post().uri("/api/v1/auth/login")
				.header("X-User-Id", "forged")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.path").isEqualTo("/api/v1/auth/login")
				.jsonPath("$.headers['x-user-id']").doesNotExist();

		// 4. 받은 토큰으로 보호 경로 → 하위 서비스에 신원·시크릿, Authorization 없음
		String token = TestJwt.token().subject(ACCOUNT).claim("sid", SID).bearer();
		client.get().uri("/api/v1/bookings?page=2")
				.header(HttpHeaders.AUTHORIZATION, token)
				.header("X-User-Id", "forged")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.path").isEqualTo("/api/v1/bookings")
				.jsonPath("$.query").isEqualTo("page=2")
				.jsonPath("$.headers['authorization']").doesNotExist()
				.jsonPath("$.headers['x-user-id']").isEqualTo(ACCOUNT)
				.jsonPath("$.headers['x-account-type']").isEqualTo("USER")
				.jsonPath("$.headers['x-internal-token']").isEqualTo(INTERNAL_SECRET);

		// 5. USER가 관리자 경로 → 403
		client.get().uri("/api/v1/admin/payments")
				.header(HttpHeaders.AUTHORIZATION, token)
				.exchange()
				.expectStatus().isForbidden();

		// 6. Swagger 문서는 게이트웨이 주소로
		client.get().uri("/service-docs/booking-payment-service/v3/api-docs")
				.exchange()
				.expectStatus().isOk()
				.expectBody().jsonPath("$.servers[0].url").isEqualTo("/");

		// 7. 로그아웃 (auth가 세션 폐기 키 등록) → 같은 토큰은 401, 공개 경로는 익명
		redis.opsForValue().set("auth:revoked-sid:" + SID, "1").block();
		client.get().uri("/api/v1/bookings")
				.header(HttpHeaders.AUTHORIZATION, token)
				.exchange()
				.expectStatus().isUnauthorized();
		client.get().uri("/api/v1/temples/abc")
				.header(HttpHeaders.AUTHORIZATION, token)
				.exchange()
				.expectStatus().isOk()
				.expectBody().jsonPath("$.headers['x-user-id']").doesNotExist();

		// 8. 없는 경로와 내부 경로 → 404
		client.get().uri("/internal/profiles/x").exchange().expectStatus().isNotFound();
	}

	@Test
	void 로그인_연타는_429() {
		for (int i = 0; i < 20; i++) {
			client.post().uri("/api/v1/auth/login").exchange().expectStatus().isOk();
		}
		client.post().uri("/api/v1/auth/login")
				.exchange()
				.expectStatus().isEqualTo(HttpStatus.TOO_MANY_REQUESTS)
				.expectBody().jsonPath("$.error.code").isEqualTo("RATE_LIMITED");
	}
}
