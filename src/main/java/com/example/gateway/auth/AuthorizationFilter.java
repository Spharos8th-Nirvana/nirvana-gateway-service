package com.example.gateway.auth;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.auth.AccessPolicy.Access;
import com.example.gateway.auth.AccessTokenResult.Status;
import com.example.gateway.error.GatewayErrorCode;
import com.example.gateway.error.GatewayException;

import reactor.core.publisher.Mono;

/**
 * 공개/보호 판정과 관리자 인가 (AUTH-35).
 * <pre>
 * 토큰 상태                  | 보호 경로        | 공개 경로
 * NONE / INVALID / EXPIRED  | 401 UNAUTHORIZED | 익명으로 통과 (신원 비움)
 * VALID                     | 통과             | 통과 (신원 유지)
 * </pre>
 * 관리자 경로는 보호 경로이면서 ADMIN이 아니면 403 FORBIDDEN. 세부 권한(내 예약인지, 사찰 역할 등)은 각 서비스가 판단한다.
 */
@Component
public class AuthorizationFilter implements GlobalFilter, Ordered {

	public static final int ORDER = -170;

	private final AccessPolicy accessPolicy;

	public AuthorizationFilter(AccessPolicy accessPolicy) {
		this.accessPolicy = accessPolicy;
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		RequestPath path = exchange.getRequest().getPath();
		if (!isNormalized(path.pathWithinApplication())) {
			// 판정 경로와 하위 서비스가 해석하는 경로가 달라지는 것을 막는다 (/a/../b, //, %2F 등)
			return Mono.error(new GatewayException(GatewayErrorCode.INVALID_REQUEST));
		}

		Access access = accessPolicy.decide(exchange.getRequest().getMethod(), path.pathWithinApplication());
		AccessTokenResult token = exchange.getAttributeOrDefault(AccessTokenResult.ATTRIBUTE, AccessTokenResult.none());

		if (token.status() != Status.VALID) {
			if (access == Access.PUBLIC) {
				exchange.getAttributes().put(AccessTokenResult.ATTRIBUTE, AccessTokenResult.none());
				return chain.filter(exchange);
			}
			return Mono.error(new GatewayException(GatewayErrorCode.UNAUTHORIZED));
		}
		if (access == Access.ADMIN && token.account().accountType() != AccountType.ADMIN) {
			return Mono.error(new GatewayException(GatewayErrorCode.FORBIDDEN));
		}
		return chain.filter(exchange);
	}

	/** 빈 세그먼트(//), ., .., 인코딩된 / 나 \ 가 없는 경로인지 */
	static boolean isNormalized(PathContainer path) {
		PathContainer.Element previous = null;
		for (PathContainer.Element element : path.elements()) {
			if (element instanceof PathContainer.PathSegment segment) {
				String value = segment.valueToMatch();
				if (value.isEmpty() || value.equals(".") || value.equals("..")
						|| value.indexOf('/') >= 0 || value.indexOf('\\') >= 0) {
					return false;
				}
			}
			else if (previous instanceof PathContainer.Separator) {
				return false;
			}
			previous = element;
		}
		return true;
	}

	@Override
	public int getOrder() {
		return ORDER;
	}
}
