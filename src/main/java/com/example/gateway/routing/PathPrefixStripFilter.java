package com.example.gateway.routing;

import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import com.example.gateway.config.NirvanaGatewayProperties;

import reactor.core.publisher.Mono;

/**
 * 프론트가 붙인 경로 접두사({@code gateway.path-prefix}, 기본 {@code /gateway})를 맨 먼저 뗀다.
 * <pre>
 * /gateway/api/v1/boards → /api/v1/boards
 * </pre>
 * 라우팅·CORS·인가 판정보다 앞(WebFilter, 가장 높은 우선순위)에서 떼므로, 그 뒤 설정과 하위 서비스는 접두사를 모른다.
 * 하위 서비스는 지금처럼 {@code /api/v1/...} 전체 경로를 받는다.
 * <ul>
 *     <li>접두사 다음에 {@code /}가 있어야 뗀다. {@code /gateway}, {@code /gatewayx/...}는 그대로 두어 404</li>
 *     <li>한 번만 뗀다. {@code /gateway/gateway/...}는 {@code /gateway/...}가 되어 404</li>
 *     <li>접두사 없는 요청({@code /api/v1/...})도 그대로 받는다. Swagger의 Try it out과 서버 간 호출용</li>
 * </ul>
 * 뗀 뒤 경로가 {@code //...}처럼 정규화되지 않았으면 AuthorizationFilter가 400으로 막는다.
 */
@Component
public class PathPrefixStripFilter implements WebFilter, Ordered {

	public static final int ORDER = Ordered.HIGHEST_PRECEDENCE;

	private final String prefix;

	public PathPrefixStripFilter(NirvanaGatewayProperties properties) {
		this.prefix = properties.pathPrefix();
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
		ServerHttpRequest request = exchange.getRequest();
		String path = request.getPath().value();
		if (!path.startsWith(prefix + "/")) {
			return chain.filter(exchange);
		}
		ServerHttpRequest stripped = request.mutate()
				.path(path.substring(prefix.length()))
				.build();
		return chain.filter(exchange.mutate().request(stripped).build());
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
