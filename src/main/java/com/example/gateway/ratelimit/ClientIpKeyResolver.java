package com.example.gateway.ratelimit;

import java.net.InetSocketAddress;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.config.NirvanaGatewayProperties;
import com.example.gateway.config.NirvanaGatewayProperties.RateLimit.ClientIp;

import reactor.core.publisher.Mono;

/**
 * 로그인 요청 제한(RequestRateLimiter)의 키: 클라이언트 IP.
 * 판별 방법은 {@code gateway.rate-limit.client-ip}로 고른다 (기본: 프록시 1단의 X-Forwarded-For 마지막 값).
 */
@Component("clientIpKeyResolver")
public class ClientIpKeyResolver implements KeyResolver {

	static final String UNKNOWN = "unknown";

	private final RemoteAddressResolver resolver;

	public ClientIpKeyResolver(NirvanaGatewayProperties properties) {
		this.resolver = properties.rateLimit().clientIp() == ClientIp.X_FORWARDED_FOR_1
				? XForwardedRemoteAddressResolver.maxTrustedIndex(1)
				: new RemoteAddressResolver() {
				};
	}

	@Override
	public Mono<String> resolve(ServerWebExchange exchange) {
		InetSocketAddress address = resolver.resolve(exchange);
		if (address == null || address.getAddress() == null) {
			return Mono.just(address == null ? UNKNOWN : address.getHostString());
		}
		return Mono.just(address.getAddress().getHostAddress());
	}
}
