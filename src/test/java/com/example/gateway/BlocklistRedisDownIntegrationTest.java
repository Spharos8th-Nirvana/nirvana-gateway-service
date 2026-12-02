package com.example.gateway;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.example.gateway.support.GatewayIntegrationTestSupport;
import com.example.gateway.support.TestJwt;

/**
 * Step 6: Redis를 읽을 수 없으면 보호 경로는 503, 공개 경로는 익명 통과.
 * 공용 Redis 컨테이너를 테스트 동안 일시정지해서 응답 없음(시간 초과)을 만든다.
 */
class BlocklistRedisDownIntegrationTest extends GatewayIntegrationTestSupport {

	@BeforeEach
	void pauseRedis() {
		REDIS.getDockerClient().pauseContainerCmd(REDIS.getContainerId()).exec();
	}

	@AfterEach
	void unpauseRedis() {
		REDIS.getDockerClient().unpauseContainerCmd(REDIS.getContainerId()).exec();
	}

	@Test
	void Redis_장애시_보호경로는_503() {
		client.get().uri("/api/v1/bookings")
				.header(HttpHeaders.AUTHORIZATION, TestJwt.token().bearer())
				.exchange()
				.expectStatus().isEqualTo(503)
				.expectBody().jsonPath("$.error.code").isEqualTo("SERVICE_UNAVAILABLE");
	}

	@Test
	void Redis_장애시_공개경로는_익명통과() {
		client.get().uri("/api/v1/temples/abc")
				.header(HttpHeaders.AUTHORIZATION, TestJwt.token().bearer())
				.exchange()
				.expectStatus().isOk();
	}

	@Test
	void Redis_장애시_로그인_요청제한은_통과하고_오래_기다리지_않는다() {
		client.mutate().responseTimeout(java.time.Duration.ofSeconds(5)).build()
				.post().uri("/api/v1/auth/login")
				.exchange()
				.expectStatus().isOk();
	}

	@Test
	void 토큰이_없는_공개경로는_Redis를_읽지_않는다() {
		client.get().uri("/api/v1/temples/abc").exchange().expectStatus().isOk();
	}
}
