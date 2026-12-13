package com.example.gateway;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 1: 리소스별 라우팅. 경로를 바꾸지 않고 전달하며 /internal/** 은 열리지 않는다.
 */
class RoutingIntegrationTest extends GatewayIntegrationTestSupport {

	@Test
	void 서비스이름_접두사_internal_경로는_404() {
		client.get().uri("/member-service/internal/profiles/x")
				.exchange()
				.expectStatus().isNotFound();
	}

	@Test
	void 최상위_internal_경로는_404() {
		client.get().uri("/internal/anything")
				.exchange()
				.expectStatus().isNotFound();
	}

	@Test
	void 예전_서비스이름_접두사_라우트는_없다() {
		client.get().uri("/member-service/api/v1/profiles/me")
				.exchange()
				.expectStatus().isNotFound();
	}

	static Stream<Arguments> routedPaths() {
		return Stream.of(
				Arguments.of("POST", "/api/v1/auth/login"),
				Arguments.of("POST", "/api/v1/auth/operators/login"),
				Arguments.of("POST", "/api/v1/auth/admins/login"),
				Arguments.of("GET", "/api/v1/auth/me"),
				Arguments.of("GET", "/api/v1/admin/members"),
				Arguments.of("GET", "/api/v1/admin/members/8b1e6f2a-3c4d-4e5f-9a0b-1c2d3e4f5a6b"),
				Arguments.of("PATCH", "/api/v1/admin/members/8b1e6f2a-3c4d-4e5f-9a0b-1c2d3e4f5a6b/restriction"),
				Arguments.of("GET", "/api/v1/profiles/me"),
				Arguments.of("GET", "/api/v1/favorites"),
				Arguments.of("GET", "/api/v1/temple-staff/1"),
				Arguments.of("GET", "/api/v1/boards/1/posts"),
				Arguments.of("GET", "/api/v1/admin/reports/3"),
				Arguments.of("GET", "/api/v1/temples/abc"),
				Arguments.of("GET", "/api/v1/passports/me/stamps"),
				Arguments.of("GET", "/api/v1/admin/business-verifications"),
				Arguments.of("GET", "/api/v1/bookings/10"),
				Arguments.of("GET", "/api/v1/admin/payment-refunds"),
				Arguments.of("GET", "/api/v1/admin/admin-accounts"),
				Arguments.of("GET", "/api/v1/media/5"),
				Arguments.of("GET", "/api/v1/admin/media/5"),
				Arguments.of("GET", "/api/v1/notifications"),
				Arguments.of("PATCH", "/api/v1/notification-settings"),
				Arguments.of("GET", "/api/v1/admin/notification-templates/1"),
				Arguments.of("GET", "/api/v1/admin/notification-deliveries"),
				Arguments.of("GET", "/api/v1/inquiry-rooms/1"),
				Arguments.of("POST", "/api/v1/payments/webhooks/toss"),
				Arguments.of("POST", "/api/v1/payments/webhooks/toss/deposits"));
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("routedPaths")
	void 라우트_경로는_변경없이_하위서비스로_전달된다(String method, String path) {
		adminClient.method(org.springframework.http.HttpMethod.valueOf(method))
				.uri(path + "?page=1")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.method").isEqualTo(method)
				.jsonPath("$.path").isEqualTo(path)
				.jsonPath("$.query").isEqualTo("page=1");
	}

	@Test
	void 등록되지_않은_리소스는_404() {
		client.get().uri("/api/v1/unknown-resource/1")
				.exchange()
				.expectStatus().isNotFound();
	}
}
