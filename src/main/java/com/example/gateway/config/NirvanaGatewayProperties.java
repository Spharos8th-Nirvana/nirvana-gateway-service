package com.example.gateway.config;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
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

	/**
	 * 액세스 토큰 검증 설정 (Step 4).
	 *
	 * @param issuer     auth 서비스가 넣는 {@code iss}와 같아야 한다
	 * @param publicKeys auth 서명 공개키 목록. 여러 개면 키 교체 기간. 하나도 없으면 기동 실패
	 * @param clockSkew  만료 판정 시 허용하는 시계 차이
	 */
	public record Jwt(
			@NotBlank @DefaultValue("auth-service") String issuer,
			@NotEmpty List<@Valid PublicKey> publicKeys,
			@NotNull @DefaultValue("30s") Duration clockSkew
	) {

		/**
		 * @param kid       JWT 헤더의 kid
		 * @param publicKey X.509 PEM 공개키({@code -----BEGIN PUBLIC KEY-----}). 줄바꿈 대신 {@code \n} 문자열도 허용
		 */
		public record PublicKey(@NotBlank String kid, @NotBlank String publicKey) {

			@Override
			public String toString() {
				return "PublicKey[kid=" + kid + "]";
			}
		}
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
