package com.example.gateway.auth;

import java.util.List;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * 클라이언트가 보낸 신원·내부 인증 헤더를 조건 없이 지운다 (AUTH-36).
 * 게이트웨이가 검증한 값만 하위 서비스에 가도록, 이 헤더들은 DownstreamIdentityFilter가 다시 붙인다.
 * Authorization은 다음 필터({@link AccessTokenResolvingFilter})가 읽으므로 지우지 않는다.
 */
@Component
public class IdentityHeaderSanitizingFilter implements GlobalFilter, Ordered {

	public static final int ORDER = -200;

	public static final String USER_ID = "X-User-Id";
	public static final String ACCOUNT_TYPE = "X-Account-Type";
	public static final String INTERNAL_TOKEN = "X-Internal-Token";
	/** JWT sid. auth가 비밀번호 변경(AUTH-74) 때 요청한 브라우저 세션을 알아내는 데 쓴다 */
	public static final String SESSION_ID = "X-Session-Id";

	static final List<String> IDENTITY_HEADERS = List.of(USER_ID, ACCOUNT_TYPE, INTERNAL_TOKEN, SESSION_ID);

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		ServerHttpRequest request = exchange.getRequest().mutate()
				.headers(headers -> IDENTITY_HEADERS.forEach(headers::remove))
				.build();
		return chain.filter(exchange.mutate().request(request).build());
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
