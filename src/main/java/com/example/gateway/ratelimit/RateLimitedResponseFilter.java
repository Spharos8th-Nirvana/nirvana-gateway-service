package com.example.gateway.ratelimit;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.error.ErrorResponseWriter;
import com.example.gateway.error.GatewayErrorCode;

import reactor.core.publisher.Mono;

/**
 * RequestRateLimiter는 제한에 걸리면 본문 없이 429로 응답을 끝낸다.
 * 그 응답을 공통 오류 형식 {@code RATE_LIMITED}로 바꾼다. 하위 서비스가 보낸 429 본문은 건드리지 않는다.
 */
@Component
public class RateLimitedResponseFilter implements GlobalFilter, Ordered {

	/** 라우트 필터(RequestRateLimiter)보다 먼저 응답을 감싸야 한다 */
	public static final int ORDER = -150;

	private final ErrorResponseWriter writer;

	public RateLimitedResponseFilter(ErrorResponseWriter writer) {
		this.writer = writer;
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		ServerHttpResponseDecorator response = new ServerHttpResponseDecorator(exchange.getResponse()) {
			@Override
			public Mono<Void> setComplete() {
				if (HttpStatus.TOO_MANY_REQUESTS.equals(getStatusCode()) && !isCommitted()) {
					return writer.write(getDelegate(), GatewayErrorCode.RATE_LIMITED, HttpStatus.TOO_MANY_REQUESTS);
				}
				return super.setComplete();
			}
		};
		return chain.filter(exchange.mutate().response(response).build());
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
