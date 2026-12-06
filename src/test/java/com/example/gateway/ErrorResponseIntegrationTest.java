package com.example.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.error.GatewayErrorCode;
import com.example.gateway.error.GatewayException;
import com.example.gateway.support.GatewayIntegrationTestSupport;

import reactor.core.publisher.Mono;

/**
 * Step 2: 게이트웨이가 직접 내는 오류는 공통 형식, 하위 서비스 오류는 그대로 전달.
 */
class ErrorResponseIntegrationTest extends GatewayIntegrationTestSupport {

	@TestConfiguration
	static class TestRoutes {

		@Bean
		RouteLocator errorTestRoutes(RouteLocatorBuilder builder) {
			return builder.routes()
					// Eureka(테스트에서는 simple discovery)에 등록되지 않은 서비스
					.route("test-unregistered", r -> r.path("/test/unregistered/**")
							.metadata("target-service", "unregistered-service")
							.uri("lb://unregistered-service"))
					// 인스턴스는 있지만 연결이 안 되는 서비스
					.route("test-connection-refused", r -> r.path("/test/refused/**")
							.metadata("target-service", "refused-service")
							.uri("http://localhost:1"))
					// 이후 Step의 필터처럼 GatewayException을 던짐
					.route("test-gateway-exception", r -> r.path("/test/unauthorized/**")
							.filters(f -> f.filter((exchange, chain) ->
									Mono.error(new GatewayException(GatewayErrorCode.UNAUTHORIZED))))
							.metadata("target-service", "test-service")
							.uri("http://localhost:1"))
					// 예상하지 못한 오류
					.route("test-unexpected", r -> r.path("/test/unexpected/**")
							.filters(f -> f.filter((exchange, chain) ->
									Mono.error(new IllegalStateException("db password=secret-detail"))))
							.metadata("target-service", "test-service")
							.uri("http://localhost:1"))
					.build();
		}
	}

	@Test
	void 없는_경로는_404_공통형식() {
		expectError(client.get().uri("/api/v1/unknown-resource/1").exchange(), 404, "NOT_FOUND");
	}

	@Test
	void internal_경로도_404_공통형식() {
		expectError(client.get().uri("/internal/profiles/x").exchange(), 404, "NOT_FOUND");
	}

	@Test
	void 등록되지_않은_서비스는_503_공통형식() {
		expectError(adminClient.get().uri("/test/unregistered/x").exchange(), 503, "SERVICE_UNAVAILABLE");
	}

	@Test
	void 연결이_안되는_서비스는_503_공통형식() {
		expectError(adminClient.get().uri("/test/refused/x").exchange(), 503, "SERVICE_UNAVAILABLE");
	}

	@Test
	void 응답이_늦는_서비스는_504_공통형식() {
		expectError(adminClient.get().uri("/api/v1/profiles/me?fake-delay-ms=2000").exchange(), 504, "GATEWAY_TIMEOUT");
	}

	@Test
	void GatewayException은_해당_코드로_응답() {
		expectError(adminClient.get().uri("/test/unauthorized/x").exchange(), 401, "UNAUTHORIZED");
	}

	@Test
	void 예상못한_오류는_500이고_내부_메시지와_스택트레이스를_숨긴다() {
		String body = expectError(adminClient.get().uri("/test/unexpected/x").exchange(), 500, "INTERNAL_SERVER_ERROR");
		assertThat(body).doesNotContain("secret-detail", "IllegalStateException", "trace\":", "\tat ");
	}

	@Test
	void 하위서비스의_400_응답은_본문_그대로_전달() {
		adminClient.post().uri("/api/v1/profiles/me?fake-status=400")
				.exchange()
				.expectStatus().isBadRequest()
				.expectBody()
				.jsonPath("$.path").isEqualTo("/api/v1/profiles/me")
				.jsonPath("$.success").doesNotExist();
	}

	/** 공통 오류 형식을 확인하고 본문을 돌려준다. */
	private String expectError(WebTestClient.ResponseSpec response, int status, String code) {
		byte[] body = response
				.expectStatus().isEqualTo(status)
				.expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
				.expectBody()
				.jsonPath("$.success").isEqualTo(false)
				.jsonPath("$.data").isEmpty()
				.jsonPath("$.error.code").isEqualTo(code)
				.jsonPath("$.error.message").isNotEmpty()
				.jsonPath("$.error.traceId").exists()
				.jsonPath("$.error.details").doesNotExist()
				.returnResult()
				.getResponseBody();
		return new String(body, java.nio.charset.StandardCharsets.UTF_8);
	}
}
