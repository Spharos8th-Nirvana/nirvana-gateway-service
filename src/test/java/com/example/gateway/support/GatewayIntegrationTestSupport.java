package com.example.gateway.support;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 게이트웨이 통합 테스트 베이스.
 * <ul>
 *     <li>모든 하위 서비스 이름을 같은 가짜 하위 서비스({@link FakeDownstream})로 보낸다.</li>
 *     <li>액세스 토큰 공개키는 {@link TestJwt}의 키를 쓴다.</li>
 *     <li>Redis는 Testcontainers로 한 번 띄워 모든 테스트가 같이 쓴다(Docker 필요). 테스트마다 비운다.</li>
 * </ul>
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

	/** 테스트용 공유 시크릿 (X-Internal-Token) */
	public static final String INTERNAL_SECRET = "test-internal-secret-0123456789abcdef";

	@SuppressWarnings("resource")
	protected static final GenericContainer<?> REDIS =
			new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

	static {
		REDIS.start();
	}

	@LocalServerPort
	protected int port;

	@Autowired
	protected ReactiveStringRedisTemplate redis;

	/** 토큰 없는 클라이언트 */
	protected WebTestClient client;

	/** 유효한 ADMIN 토큰을 기본으로 붙이는 클라이언트. 인증과 상관없는 동작(라우팅, 오류 형식 등)을 볼 때 쓴다 */
	protected WebTestClient adminClient;

	@DynamicPropertySource
	static void downstreamInstances(DynamicPropertyRegistry registry) {
		String uri = FakeDownstream.get().baseUrl();
		for (String service : DOWNSTREAM_SERVICES) {
			registry.add("spring.cloud.discovery.client.simple.instances." + service + "[0].uri", () -> uri);
		}
		registry.add("gateway.jwt.public-keys[0].kid", () -> TestJwt.KID);
		registry.add("gateway.jwt.public-keys[0].public-key", TestJwt::publicKeyPem);
		registry.add("gateway.internal-token.secret", () -> INTERNAL_SECRET);
		registry.add("spring.data.redis.host", REDIS::getHost);
		registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
	}

	@BeforeEach
	void setUpClient() {
		client = WebTestClient.bindToServer()
				.baseUrl("http://localhost:" + port)
				.build();
		adminClient = client.mutate()
				.defaultHeader(HttpHeaders.AUTHORIZATION, TestJwt.token().claim("accountType", "ADMIN").bearer())
				.build();
	}

	@BeforeEach
	protected void flushRedis() {
		redis.execute(connection -> connection.serverCommands().flushAll()).blockLast();
	}
}
