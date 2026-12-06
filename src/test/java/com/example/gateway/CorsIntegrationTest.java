package com.example.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.example.gateway.support.GatewayIntegrationTestSupport;

/**
 * Step 3: CORS는 프론트 주소만 허용하고, 어떤 응답에도 * 이나 중복 헤더가 없다.
 */
class CorsIntegrationTest extends GatewayIntegrationTestSupport {

	private static final String FRONT = "http://localhost:3000";
	private static final String EVIL = "https://evil.com";

	@Test
	void 허용된_Origin의_preflight는_토큰없이_200() {
		WebTestClient.ResponseSpec response = preflight(FRONT).expectStatus().isOk();
		assertAllowOrigin(response, FRONT);
		response.expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);
	}

	@Test
	void 허용되지_않은_Origin의_preflight는_403이고_허용헤더가_없다() {
		preflight(EVIL)
				.expectStatus().isForbidden()
				.expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
	}

	@Test
	void 허용된_Origin의_실제요청에는_허용헤더가_하나() {
		WebTestClient.ResponseSpec response = adminClient.get().uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, FRONT)
				.exchange()
				.expectStatus().isOk();
		assertAllowOrigin(response, FRONT);
	}

	@Test
	void 하위서비스가_CORS헤더를_붙여도_게이트웨이_값_하나만_남는다() {
		WebTestClient.ResponseSpec response = adminClient.get().uri("/api/v1/bookings?fake-cors=true")
				.header(HttpHeaders.ORIGIN, FRONT)
				.exchange()
				.expectStatus().isOk();
		assertAllowOrigin(response, FRONT);
	}

	@Test
	void 허용되지_않은_Origin의_실제요청은_403() {
		client.get().uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, EVIL)
				.exchange()
				.expectStatus().isForbidden()
				.expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
	}

	@Test
	void 오류응답에도_허용헤더가_하나() {
		WebTestClient.ResponseSpec response = client.get().uri("/api/v1/unknown-resource/1")
				.header(HttpHeaders.ORIGIN, FRONT)
				.exchange()
				.expectStatus().isNotFound();
		assertAllowOrigin(response, FRONT);
	}

	private WebTestClient.ResponseSpec preflight(String origin) {
		return client.method(HttpMethod.OPTIONS).uri("/api/v1/bookings")
				.header(HttpHeaders.ORIGIN, origin)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
				.exchange();
	}

	private static void assertAllowOrigin(WebTestClient.ResponseSpec response, String expected) {
		response.expectHeader().values(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
				values -> assertThat(values).isEqualTo(List.of(expected)));
	}
}
