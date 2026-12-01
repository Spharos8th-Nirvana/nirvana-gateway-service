package com.example.gateway;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.TestPropertySource;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 9: gateway.swagger.enabled=false (prod 프로필)이면 Swagger UI, 문서 목록, 문서 프록시가 모두 없다.
 */
@TestPropertySource(properties = "gateway.swagger.enabled=false")
class SwaggerDisabledIntegrationTest extends GatewayIntegrationTestSupport {

	@ParameterizedTest
	@ValueSource(strings = {"/swagger-ui/index.html", "/swagger-services-config",
			"/service-docs/auth-service/v3/api-docs"})
	void Swagger를_끄면_404(String path) {
		client.get().uri(path).exchange().expectStatus().isNotFound();
	}
}
