package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;

import com.example.gateway.auth.AccessTokenResult;
import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 4: 클라이언트가 보낸 신원 헤더는 지우고, 토큰 검증 결과는 저장만 한다(막지 않음).
 */
class IdentityHeaderIntegrationTest extends GatewayIntegrationTestSupport {

	@TestConfiguration
	static class TestRoutes {

		/** 저장된 검증 결과를 X-Test-Token-Status 헤더로 하위 서비스에 보여주는 테스트 라우트 */
		@Bean
		RouteLocator tokenResultRoute(RouteLocatorBuilder builder) {
			return builder.routes()
					.route("test-token-result", r -> r.path("/test/token/**")
							.filters(f -> f.filter((exchange, chain) -> {
								AccessTokenResult result = exchange.getAttribute(AccessTokenResult.ATTRIBUTE);
								String value = result.status() + (result.account() == null ? "" : ":" + result.account().accountId());
								return chain.filter(exchange.mutate()
										.request(exchange.getRequest().mutate().header("X-Test-Token-Status", value).build())
										.build());
							}))
							.metadata("target-service", "test-service")
							.uri(com.example.gateway.support.FakeDownstream.get().baseUrl()))
					.build();
		}
	}

	@Test
	void 클라이언트가_보낸_신원헤더는_하위서비스에_도착하지_않는다() {
		client.get().uri("/api/v1/profiles/me")
				.header("X-User-Id", "someone-else")
				.header("x-account-type", "ADMIN")
				.header("X-Internal-Token", "forged")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-user-id']").doesNotExist()
				.jsonPath("$.headers['x-account-type']").doesNotExist()
				.jsonPath("$.headers['x-internal-token']").doesNotExist();
	}

	@Test
	void 잘못된_토큰이어도_이_단계에서는_막지_않는다() {
		client.get().uri("/api/v1/profiles/me")
				.header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
				.exchange()
				.expectStatus().isOk();
	}

	@Test
	void 정상_토큰의_검증결과가_저장된다() {
		client.get().uri("/test/token/x")
				.header(HttpHeaders.AUTHORIZATION, TestJwt.token().subject("acc-42").bearer())
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-test-token-status']").isEqualTo("VALID:acc-42");
	}

	@Test
	void 토큰이_없으면_NONE이_저장된다() {
		client.get().uri("/test/token/x")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.headers['x-test-token-status']").isEqualTo("NONE");
	}
}
