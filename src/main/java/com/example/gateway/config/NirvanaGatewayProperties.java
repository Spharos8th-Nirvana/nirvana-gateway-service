package com.example.gateway.config;

import java.time.Duration;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * 게이트웨이 자체 설정값 ({@code gateway.*}).
 * <p>
 * Spring Cloud Gateway의 {@code org.springframework.cloud.gateway.config.GatewayProperties}와
 * 이름이 겹치지 않도록 {@code NirvanaGatewayProperties}로 둔다.
 * 하위 항목은 각 Step에서 채운다.
 *
 * @param pathPrefix 프론트가 게이트웨이를 부를 때 경로 앞에 붙이는 접두사. 요청이 들어오자마자 떼고 처리한다
 *                   ({@code /gateway/api/v1/boards} → {@code /api/v1/boards}). {@code /소문자·숫자·하이픈} 한 단계만 허용
 */
@Validated
@ConfigurationProperties(prefix = "gateway")
public record NirvanaGatewayProperties(
		@NotBlank @Pattern(regexp = "/[a-z0-9-]+") @DefaultValue("/gateway") String pathPrefix,
		@Valid @DefaultValue Jwt jwt,
		@Valid @DefaultValue InternalToken internalToken,
		@Valid @DefaultValue Auth auth,
		@Valid @DefaultValue Redis redis,
		@Valid @DefaultValue RateLimit rateLimit
) {

	/**
	 * 액세스 토큰 검증 설정.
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

	/**
	 * 하위 서비스로 보내는 내부 인증 설정 (결정 34: 공유 시크릿).
	 *
	 * @param secret 모든 서비스가 같은 값을 갖는 공유 시크릿. {@code X-Internal-Token} 헤더 값.
	 *               없거나 32자 미만이면 기동 실패. 검사는 값이 로그에 찍히지 않도록 DownstreamIdentityFilter에서 한다
	 */
	public record InternalToken(String secret) {

		@Override
		public String toString() {
			return "InternalToken[secret=****]";
		}
	}

	/**
	 * 공개/보호 경로, 관리자 경로 설정. 각 항목은 {@code "메서드 경로패턴"} 또는 {@code "경로패턴"}(모든 메서드).
	 *
	 * @param publicPaths        토큰 없이 통과하는 경로. 여기 없으면 보호 경로
	 * @param protectedOverrides 공개 경로 패턴에 걸리지만 보호해야 하는 경로 (예: GET /api/v1/temples/me)
	 * @param adminPaths         ADMIN만 통과하는 경로. 공개 경로보다 우선
	 * @param withdrawalPendingAllowed 탈퇴 유예 계정이 쓸 수 있는 보호 경로. 그 밖은 403 ACCOUNT_WITHDRAWAL_PENDING
	 */
	public record Auth(
			@DefaultValue List<@NotBlank String> publicPaths,
			@DefaultValue List<@NotBlank String> protectedOverrides,
			@DefaultValue List<@NotBlank String> adminPaths,
			@DefaultValue List<@NotBlank String> withdrawalPendingAllowed
	) {
	}

	/**
	 * Redis 차단 확인 설정.
	 *
	 * @param blocklistTimeout 차단 확인 조회 제한 시간. 넘기면 보호 경로는 503
	 */
	public record Redis(@NotNull @DefaultValue("500ms") Duration blocklistTimeout) {
	}

	/**
	 * 로그인 요청 제한 설정.
	 *
	 * @param clientIp 요청 제한에 쓸 클라이언트 IP를 고르는 방법
	 */
	public record RateLimit(@NotNull @DefaultValue("x-forwarded-for-1") ClientIp clientIp) {

		public enum ClientIp {
			/** 연결된 주소. 앞단 프록시가 없을 때 */
			REMOTE_ADDRESS,
			/**
			 * 프록시 1단(운영 ALB)이 X-Forwarded-For 맨 뒤에 붙인 주소. 헤더가 없으면 연결된 주소.
			 * 첫 값은 클라이언트가 위조할 수 있어 쓰지 않는다.
			 */
			X_FORWARDED_FOR_1
		}
	}
}
