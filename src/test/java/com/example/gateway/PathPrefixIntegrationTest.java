package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * 프론트가 붙인 /gateway 접두사를 떼고, 그 뒤는 접두사 없는 요청과 똑같이 처리한다 (PathPrefixStripFilter).
 */
class PathPrefixIntegrationTest extends GatewayIntegrationTestSupport {

	@Test
	void 접두사를_떼고_하위서비스에는_api_v1_경로로_전달한다() {
		adminClient.get().uri("/gateway/api/v1/bookings/10?page=1")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.path").isEqualTo("/api/v1/bookings/10")
				.jsonPath("$.query").isEqualTo("page=1");
	}

	@Test
	void 접두사_없는_요청도_그대로_받는다() {
		adminClient.get().uri("/api/v1/bookings/10")
				.exchange()
				.expectStatus().isOk()
				.expectBody().jsonPath("$.path").isEqualTo("/api/v1/bookings/10");
	}

	@Test
	void 접두사를_뗀_경로로_공개경로를_판정한다() {
		client.get().uri("/gateway/api/v1/temples/abc")
				.exchange()
				.expectStatus().isOk();
	}

	@Test
	void 접두사를_뗀_경로로_보호경로를_판정한다() {
		client.get().uri("/gateway/api/v1/bookings")
				.exchange()
				.expectStatus().isUnauthorized();
	}

	@Test
	void 접두사를_뗀_경로로_관리자경로를_판정한다() {
		client.get().uri("/gateway/api/v1/admin/reports/3")
				.header(HttpHeaders.AUTHORIZATION, TestJwt.token().bearer())
				.exchange()
				.expectStatus().isForbidden();
	}

	@Test
	void 접두사가_붙은_preflight도_CORS를_처리한다() {
		client.method(HttpMethod.OPTIONS).uri("/gateway/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, "http://localhost:3000")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
				.exchange()
				.expectStatus().isOk()
				.expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"/gateway",                          // 접두사만
			"/gatewayx/api/v1/bookings",         // 접두사와 이름만 겹침
			"/gateway/gateway/api/v1/bookings",  // 한 번만 뗀다
			"/gateway/internal/anything",        // 떼도 internal은 열리지 않는다
			"/gateway/member-service/internal/profiles/x"})
	void 접두사를_정확히_한번만_떼고_나머지는_404(String path) {
		adminClient.get().uri(path)
				.exchange()
				.expectStatus().isNotFound();
	}
}
