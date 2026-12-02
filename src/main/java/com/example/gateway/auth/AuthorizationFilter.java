package com.example.gateway.auth;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.example.gateway.auth.AccessPolicy.Access;
import com.example.gateway.auth.AccessTokenResult.Status;
import com.example.gateway.blocklist.BlockStatus;
import com.example.gateway.blocklist.BlocklistChecker;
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
 * <p>
 * 토큰이 VALID이면 Redis 차단 키를 확인한다 (BlocklistChecker).
 * <pre>
 * 결과                 | 보호·관리자 경로                              | 공개 경로
 * revoked-sid          | 401 UNAUTHORIZED                              | 익명으로 통과
 * blocked-account      | 401 UNAUTHORIZED                              | 익명으로 통과
 * withdrawal-pending   | 허용 목록 아니면 403 ACCOUNT_WITHDRAWAL_PENDING | 익명으로 통과
 * Redis 실패·시간 초과 | 503 SERVICE_UNAVAILABLE                       | 익명으로 통과
 * </pre>
 */
@Component
public class AuthorizationFilter implements GlobalFilter, Ordered {

	public static final int ORDER = -170;

	private final AccessPolicy accessPolicy;
	private final BlocklistChecker blocklistChecker;

	public AuthorizationFilter(AccessPolicy accessPolicy, BlocklistChecker blocklistChecker) {
		this.accessPolicy = accessPolicy;
		this.blocklistChecker = blocklistChecker;
	}

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		RequestPath path = exchange.getRequest().getPath();
		if (!isNormalized(path.pathWithinApplication())) {
			// 판정 경로와 하위 서비스가 해석하는 경로가 달라지는 것을 막는다 (/a/../b, //, %2F 등)
			return Mono.error(new GatewayException(GatewayErrorCode.INVALID_REQUEST));
		}

		HttpMethod method = exchange.getRequest().getMethod();
		Access access = accessPolicy.decide(method, path.pathWithinApplication());
		AccessTokenResult token = exchange.getAttributeOrDefault(AccessTokenResult.ATTRIBUTE, AccessTokenResult.none());

		if (token.status() != Status.VALID) {
			return access == Access.PUBLIC
					? passAnonymously(exchange, chain)
					: Mono.error(new GatewayException(GatewayErrorCode.UNAUTHORIZED));
		}

		if (access == Access.PUBLIC) {
			// 공개 경로는 차단됐거나 Redis를 못 읽으면 신원 없이 통과
			return blocklistChecker.check(token.account())
					.onErrorReturn(BlockStatus.REVOKED_SESSION)
					.flatMap(status -> status == BlockStatus.NONE
							? chain.filter(exchange)
							: passAnonymously(exchange, chain));
		}

		return blocklistChecker.check(token.account())
				.onErrorMap(e -> !(e instanceof GatewayException),
						e -> new GatewayException(GatewayErrorCode.SERVICE_UNAVAILABLE, e))
				.flatMap(status -> switch (status) {
					case REVOKED_SESSION, BLOCKED_ACCOUNT -> Mono.error(new GatewayException(GatewayErrorCode.UNAUTHORIZED));
					case WITHDRAWAL_PENDING -> accessPolicy.isWithdrawalPendingAllowed(method, path.pathWithinApplication())
							? authorize(access, token, exchange, chain)
							: Mono.error(new GatewayException(GatewayErrorCode.ACCOUNT_WITHDRAWAL_PENDING));
					case NONE -> authorize(access, token, exchange, chain);
				});
	}

	private static Mono<Void> authorize(Access access, AccessTokenResult token, ServerWebExchange exchange,
			GatewayFilterChain chain) {
		if (access == Access.ADMIN && token.account().accountType() != AccountType.ADMIN) {
			return Mono.error(new GatewayException(GatewayErrorCode.FORBIDDEN));
		}
		return chain.filter(exchange);
	}

	private static Mono<Void> passAnonymously(ServerWebExchange exchange, GatewayFilterChain chain) {
		exchange.getAttributes().put(AccessTokenResult.ATTRIBUTE, AccessTokenResult.none());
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
