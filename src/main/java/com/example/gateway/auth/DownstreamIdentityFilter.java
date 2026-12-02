package com.example.gateway.auth;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.auth.AccessTokenResult.Status;
import com.example.gateway.config.NirvanaGatewayProperties;

import reactor.core.publisher.Mono;

/**
 * 하위 서비스로 넘길 헤더를 정리한다 (AUTH-36, 12/01 결정 34: 공유 시크릿).
 * <ul>
 *     <li>모든 요청에서 {@code Authorization}을 지운다. 하위 서비스는 액세스 토큰을 보지 않는다.</li>
 *     <li>인증·차단 확인을 통과한 요청에만 {@code X-User-Id}, {@code X-Account-Type}, {@code X-Internal-Token}(공유 시크릿),
 *     {@code X-Session-Id}(JWT sid)를 붙인다.</li>
 *     <li>익명 요청(공개 경로)에는 네 헤더가 모두 없다. 클라이언트가 보낸 값은 {@link IdentityHeaderSanitizingFilter}가 이미 지웠다.</li>
 * </ul>
 */
@Component
public class DownstreamIdentityFilter implements GlobalFilter, Ordered {

	public static final int ORDER = -160;

	static final int MIN_SECRET_LENGTH = 32;

	private final String secret;

	public DownstreamIdentityFilter(NirvanaGatewayProperties properties) {
		this.secret = validSecret(properties.internalToken().secret());
	}

	/** 없거나 짧으면 기동 실패. 메시지에 값은 넣지 않는다 */
	static String validSecret(String secret) {
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("gateway.internal-token.secret(INTERNAL_TOKEN_SECRET)이 설정되지 않았습니다.");
		}
		if (secret.length() < MIN_SECRET_LENGTH) {
			throw new IllegalStateException(
					"gateway.internal-token.secret(INTERNAL_TOKEN_SECRET)은 %d자 이상이어야 합니다.".formatted(MIN_SECRET_LENGTH));
		}
		return secret;
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		AccessTokenResult token = exchange.getAttributeOrDefault(AccessTokenResult.ATTRIBUTE, AccessTokenResult.none());
		ServerHttpRequest request = exchange.getRequest().mutate()
				.headers(headers -> {
					headers.remove(HttpHeaders.AUTHORIZATION);
					if (token.status() == Status.VALID) {
						AuthenticatedAccount account = token.account();
						headers.set(IdentityHeaderSanitizingFilter.USER_ID, account.accountId());
						headers.set(IdentityHeaderSanitizingFilter.ACCOUNT_TYPE, account.accountType().name());
						headers.set(IdentityHeaderSanitizingFilter.INTERNAL_TOKEN, secret);
						headers.set(IdentityHeaderSanitizingFilter.SESSION_ID, account.sessionId());
					}
				})
				.build();
		return chain.filter(exchange.mutate().request(request).build());
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
