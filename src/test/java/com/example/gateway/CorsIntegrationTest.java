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
	private static final String SIGNUP_STATUS_PATH =
			"/api/v1/auth/operators/signup/87c8c8c9-0472-4d72-a279-d34bad798cdc";
	private static final String SIGNUP_STATUS_HEADER = "X-Signup-Status-Token";

	@Test
	void 가입_상태_조회_preflight는_가입_상태_토큰_헤더를_허용한다() {
		WebTestClient.ResponseSpec response = client.method(HttpMethod.OPTIONS)
				.uri("/gateway" + SIGNUP_STATUS_PATH)
				.header(HttpHeaders.ORIGIN, FRONT)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, SIGNUP_STATUS_HEADER)
				.exchange()
				.expectStatus().isOk()
				.expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, SIGNUP_STATUS_HEADER);
		assertAllowOrigin(response, FRONT);
	}

	@Test
	void 가입_상태_조회는_액세스_토큰_없이_가입_상태_토큰을_전달한다() {
		String statusToken = "5cd980de-da6e-49f0-96bf-82e21a30c49a";
		WebTestClient.ResponseSpec response = client.get().uri("/gateway" + SIGNUP_STATUS_PATH)
				.header(HttpHeaders.ORIGIN, FRONT)
				.header(SIGNUP_STATUS_HEADER, statusToken)
				.exchange()
				.expectStatus().isOk();
		assertAllowOrigin(response, FRONT);
		response.expectBody()
				.jsonPath("$.path").isEqualTo(SIGNUP_STATUS_PATH)
				.jsonPath("$.headers['x-signup-status-token']").isEqualTo(statusToken);
	}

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
