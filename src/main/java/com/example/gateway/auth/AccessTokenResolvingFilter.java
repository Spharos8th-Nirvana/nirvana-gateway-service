package com.example.gateway.auth;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Authorization 헤더를 검증해 결과를 exchange 속성 {@link AccessTokenResult#ATTRIBUTE}에 저장한다.
 * 이 필터는 요청을 막지 않는다. 막을지는 AuthorizationFilter가 정한다.
 */
@Component
public class AccessTokenResolvingFilter implements GlobalFilter, Ordered {

	public static final int ORDER = -190;

	private final AccessTokenVerifier verifier;

	public AccessTokenResolvingFilter(AccessTokenVerifier verifier) {
		this.verifier = verifier;
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
		exchange.getAttributes().put(AccessTokenResult.ATTRIBUTE, verifier.verify(authorization));
		return chain.filter(exchange);
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
