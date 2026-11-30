package com.example.gateway.config;

import jakarta.validation.Valid;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 게이트웨이 자체 설정값 ({@code gateway.*}).
 * <p>
 * Spring Cloud Gateway의 {@code org.springframework.cloud.gateway.config.GatewayProperties}와
 * 이름이 겹치지 않도록 {@code NirvanaGatewayProperties}로 둔다.
 * 하위 항목은 각 Step에서 채운다.
 */
@Validated
@ConfigurationProperties(prefix = "gateway")
public record NirvanaGatewayProperties(
		@Valid @DefaultValue Jwt jwt,
		@Valid @DefaultValue InternalToken internalToken,
		@Valid @DefaultValue Auth auth,
		@Valid @DefaultValue Redis redis,
		@Valid @DefaultValue RateLimit rateLimit
) {

	/** 액세스 토큰 검증 설정 (Step 4). */
	public record Jwt() {
	}

	/** 내부 토큰 발급 설정 (Step 7). */
	public record InternalToken() {
	}

	/** 공개/보호 경로, 관리자 경로 설정 (Step 5). */
	public record Auth() {
	}

	/** Redis 차단 확인 설정 (Step 6). */
	public record Redis() {
	}

	/** 로그인 요청 제한 설정 (Step 8). */
	public record RateLimit() {
	}
}
