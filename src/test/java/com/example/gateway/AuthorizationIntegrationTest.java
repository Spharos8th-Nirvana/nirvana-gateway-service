package com.example.gateway;

import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 5: 공개/보호 판정과 관리자 인가.
 */
class AuthorizationIntegrationTest extends GatewayIntegrationTestSupport {

	/** 유효하지 않은 Authorization 헤더 (null = 헤더 없음) */
	static Stream<Arguments> badTokens() {
		return Stream.of(
				Arguments.of("헤더 없음", null),
				Arguments.of("형식 오류", "Basic abc"),
				Arguments.of("위조", TestJwt.token().signedWithOtherKey().bearer()),
				Arguments.of("만료", TestJwt.token().expiresAt(Instant.now().minusSeconds(3600)).bearer()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("badTokens")
	void 보호경로는_유효한_토큰이_없으면_401(String name, String authorization) {
		request(HttpMethod.GET, "/api/v1/bookings", authorization)
				.expectStatus().isUnauthorized()
				.expectBody().jsonPath("$.error.code").isEqualTo("UNAUTHORIZED");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("badTokens")
	void 공개경로는_유효한_토큰이_없어도_익명으로_통과(String name, String authorization) {
		request(HttpMethod.GET, "/api/v1/temples/abc", authorization)
				.expectStatus().isOk();
	}

	@Test
	void 보호경로는_유효한_토큰이면_통과() {
		request(HttpMethod.GET, "/api/v1/bookings", TestJwt.token().bearer()).expectStatus().isOk();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/temples/me", "/api/v1/temples/me/programs",
			"/api/v1/temples/me/programs/p1/schedules", "/api/v1/temples/approval-requests/me",
			"/api/v1/temples/t1/cancellation-policy", "/api/v1/temples/t1/stamp-designs",
			"/api/v1/posts/me", "/api/v1/reviews/me", "/api/v1/reviews/written",
			"/api/v1/temple-board-tabs/t1/manage"})
	void 공개패턴에_걸려도_override_경로는_토큰없으면_401(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isUnauthorized();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/temples", "/api/v1/temples/t1", "/api/v1/reviews"})
	void override_옆의_공개_조회는_토큰없이_통과(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isOk();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/bookings/availability", "/api/v1/bookings/quote"})
	void 예약_잔여석과_예약정보_조회는_토큰없이_통과(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isOk();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/bookings/me", "/api/v1/bookings/availability/extra"})
	void 공개된_예약_조회_외의_예약경로는_토큰없으면_401(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isUnauthorized();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/temple-board-tabs/1", "/api/v1/temple-board-tabs/1/posts"})
	void 사찰_게시판_조회는_토큰없이_통과(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isOk();
	}

	@Test
	void 사찰_게시판도_조회_외의_메서드는_토큰없으면_401() {
		request(HttpMethod.POST, "/api/v1/temple-board-tabs/1", null).expectStatus().isUnauthorized();
	}

	@Test
	void 공개경로도_메서드가_다르면_보호() {
		request(HttpMethod.POST, "/api/v1/temples", null).expectStatus().isUnauthorized();
	}

	@ParameterizedTest
	@ValueSource(strings = {"USER", "OPERATOR"})
	void 관리자경로는_ADMIN이_아니면_403(String accountType) {
		request(HttpMethod.GET, "/api/v1/admin/payment-refunds", TestJwt.token().claim("accountType", accountType).bearer())
				.expectStatus().isForbidden()
				.expectBody().jsonPath("$.error.code").isEqualTo("FORBIDDEN");
	}

	@Test
	void 관리자경로는_ADMIN이면_통과() {
		request(HttpMethod.GET, "/api/v1/admin/payment-refunds", TestJwt.token().claim("accountType", "ADMIN").bearer())
				.expectStatus().isOk();
	}

	@Test
	void 관리자경로는_토큰이_없으면_401() {
		request(HttpMethod.GET, "/api/v1/admin/payment-refunds", null).expectStatus().isUnauthorized();
	}

	@Test
	void access가_만료돼도_로그아웃과_재발급은_통과() {
		String expired = TestJwt.token().expiresAt(Instant.now().minusSeconds(3600)).bearer();
		request(HttpMethod.POST, "/api/v1/auth/logout", expired).expectStatus().isOk();
		request(HttpMethod.POST, "/api/v1/auth/token/refresh", expired).expectStatus().isOk();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/auth/login", "/api/v1/auth/signup/email-verification/send",
			"/api/v1/auth/signup/email-verification/verify", "/api/v1/auth/operators/signup",
			"/api/v1/auth/social/kakao/callback", "/api/v1/payments/webhooks/toss",
			"/api/v1/payments/webhooks/toss/deposits"})
	void 공개_POST_경로는_토큰없이_통과(String path) {
		request(HttpMethod.POST, path, null).expectStatus().isOk();
	}

	@Test
	void 여권_조회는_토큰없으면_401() {
		request(HttpMethod.GET, "/api/v1/passports/me", null).expectStatus().isUnauthorized();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/auth/operators/signup",
			"/api/v1/auth/operators/signup/87c8c8c9-0472-4d72-a279-d34bad798cdc/extra"})
	void 가입_상태_단건_외_조회는_액세스_토큰이_필요하다(String path) {
		request(HttpMethod.GET, path, null).expectStatus().isUnauthorized();
	}

	@Test
	void CORS_preflight는_토큰없이도_401이_아니다() {
		client.method(HttpMethod.OPTIONS).uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, "http://localhost:3000")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization")
				.exchange()
				.expectStatus().isOk();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/api/v1/temples/../bookings", "/api/v1/temples/%2e%2e/bookings",
			"/api/v1/temples/abc%2F..%2F..%2Fbookings", "/api/v1/temples//me"})
	void 정규화되지_않은_경로는_400(String path) {
		client.get().uri(java.net.URI.create("http://localhost:" + port + path))
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody().jsonPath("$.error.code").isEqualTo("INVALID_REQUEST");
	}

	private WebTestClient.ResponseSpec request(HttpMethod method, String path, String authorization) {
		WebTestClient.RequestBodySpec spec = client.method(method).uri(path);
		if (authorization != null) {
			spec.header(HttpHeaders.AUTHORIZATION, authorization);
		}
		return spec.exchange();
	}
}
