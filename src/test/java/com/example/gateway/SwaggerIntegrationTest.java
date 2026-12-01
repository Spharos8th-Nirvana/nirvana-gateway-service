package com.example.gateway;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 9: Swagger 통합. 문서는 라우트 target-service만 게이트웨이 주소로 가져온다.
 */
class SwaggerIntegrationTest extends GatewayIntegrationTestSupport {

	@Test
	void 서비스_목록은_라우트_대상이면서_등록된_서비스() {
		client.get().uri("/swagger-services-config")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.urls.length()").isEqualTo(DOWNSTREAM_SERVICES.size())
				.jsonPath("$.urls[?(@.name == 'auth-service')].url").isEqualTo("/service-docs/auth-service/v3/api-docs")
				.jsonPath("$.urls[?(@.name == 'eureka')]").isEmpty();
	}

	@Test
	void 서비스_문서는_servers를_게이트웨이로_바꿔서_돌려준다() {
		client.get().uri("/service-docs/booking-payment-service/v3/api-docs")
				.exchange()
				.expectStatus().isOk()
				.expectBody()
				.jsonPath("$.openapi").isEqualTo("3.1.0")
				.jsonPath("$.paths['/api/v1/bookings']").exists()
				.jsonPath("$.servers.length()").isEqualTo(1)
				.jsonPath("$.servers[0].url").isEqualTo("/");
	}

	@ParameterizedTest
	@ValueSource(strings = {"eureka", "config-service", "unknown-service"})
	void 라우트_대상이_아닌_서비스는_404(String serviceId) {
		client.get().uri("/service-docs/" + serviceId + "/v3/api-docs")
				.exchange()
				.expectStatus().isNotFound()
				.expectBody().jsonPath("$.error.code").isEqualTo("NOT_FOUND");
	}

	@Test
	void Swagger_UI가_열린다() {
		client.get().uri("/swagger-ui/index.html").exchange().expectStatus().isOk();
		client.get().uri("/swagger-ui/swagger-initializer.js")
				.exchange()
				.expectStatus().isOk()
				.expectBody(String.class).value(body -> org.assertj.core.api.Assertions.assertThat(body)
						.contains("/swagger-services-config", "persistAuthorization: true"));
	}

	@Test
	void Swagger와_문서는_토큰없이_열리지만_API_호출은_인증을_거친다() {
		client.get().uri("/service-docs/member-service/v3/api-docs").exchange().expectStatus().isOk();
		client.get().uri("/api/v1/bookings").exchange().expectStatus().isUnauthorized();
	}
}
