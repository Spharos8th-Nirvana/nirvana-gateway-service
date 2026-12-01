package com.example.gateway.support;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * 게이트웨이 통합 테스트 베이스.
 * 모든 하위 서비스 이름을 같은 가짜 하위 서비스({@link FakeDownstream})로 보낸다.
 * 액세스 토큰 공개키는 {@link TestJwt}의 키를 쓴다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class GatewayIntegrationTestSupport {

	public static final List<String> DOWNSTREAM_SERVICES = List.of(
			"auth-service",
			"member-service",
			"community-service",
			"program-temple-service",
			"booking-payment-service",
			"media-service",
			"notification-service",
			"guidance-service");

	@LocalServerPort
	protected int port;

	protected WebTestClient client;

	@DynamicPropertySource
	static void downstreamInstances(DynamicPropertyRegistry registry) {
		String uri = FakeDownstream.get().baseUrl();
		for (String service : DOWNSTREAM_SERVICES) {
			registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri", () -> uri);
		}
		registry.add("gateway.jwt.public-keys[0].kid", () -> TestJwt.KID);
		registry.add("gateway.jwt.public-keys[0].public-key", TestJwt::publicKeyPem);
	}

	@BeforeEach
	void setUpClient() {
		client = WebTestClient.bindToServer()
				.baseUrl("http://localhost:" + port)
				.build();
	}
}
