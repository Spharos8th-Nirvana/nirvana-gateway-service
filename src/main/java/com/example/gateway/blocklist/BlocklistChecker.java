package com.example.gateway.blocklist;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;

import com.example.gateway.auth.AuthenticatedAccount;
import com.example.gateway.config.NirvanaGatewayProperties;

import reactor.core.publisher.Mono;

/**
 * 유효한 토큰이라도 auth가 Redis에 등록한 차단 키가 있으면 막는다 (AUTH-35·39·76).
 * 세 키를 MGET 한 번으로 조회한다. Redis 오류·시간 초과는 에러 신호로 내보내고, 처리는 호출하는 쪽이 정한다.
 */
@Component
public class BlocklistChecker {

	static final String REVOKED_SID = "auth:revoked-sid:";
	static final String BLOCKED_ACCOUNT = "auth:blocked-account:";
	static final String WITHDRAWAL_PENDING = "auth:withdrawal-pending:";

	private final ReactiveStringRedisTemplate redis;
	private final Duration timeout;

	public BlocklistChecker(ReactiveStringRedisTemplate redis, NirvanaGatewayProperties properties) {
		this.redis = redis;
		this.timeout = properties.redis().blocklistTimeout();
	}

	public Mono<BlockStatus> check(AuthenticatedAccount account) {
		List<String> keys = List.of(
				REVOKED_SID + account.sessionId(),
				BLOCKED_ACCOUNT + account.accountId(),
				WITHDRAWAL_PENDING + account.accountId());
		return redis.opsForValue().multiGet(keys)
				.map(BlocklistChecker::toStatus)
				.timeout(timeout);
	}

	private static BlockStatus toStatus(List<String> values) {
		if (values.get(0) != null) {
			return BlockStatus.REVOKED_SESSION;
		}
		if (values.get(1) != null) {
			return BlockStatus.BLOCKED_ACCOUNT;
		}
		if (values.get(2) != null) {
			return BlockStatus.WITHDRAWAL_PENDING;
		}
		return BlockStatus.NONE;
	}
}
