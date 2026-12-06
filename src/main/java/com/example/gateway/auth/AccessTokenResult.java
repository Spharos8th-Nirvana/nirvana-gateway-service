package com.example.gateway.auth;

import java.util.Objects;

/**
 * 액세스 토큰 검증 결과. 토큰 해석 필터가 exchange 속성 {@link #ATTRIBUTE}에 저장한다.
 * 막을지 말지는 여기서 정하지 않는다 (AuthorizationFilter).
 */
public record AccessTokenResult(Status status, AuthenticatedAccount account) {

	public static final String ATTRIBUTE = AccessTokenResult.class.getName();

	private static final AccessTokenResult NONE = new AccessTokenResult(Status.NONE, null);
	private static final AccessTokenResult INVALID = new AccessTokenResult(Status.INVALID, null);
	private static final AccessTokenResult EXPIRED = new AccessTokenResult(Status.EXPIRED, null);

	public enum Status {
		/** Authorization 헤더 없음 */
		NONE,
		/** 형식·서명·클레임이 틀림 */
		INVALID,
		/** 서명·클레임은 맞지만 만료됨 */
		EXPIRED,
		/** 정상. {@link #account()}가 있다 */
		VALID
	}

	public static AccessTokenResult none() {
		return NONE;
	}

	public static AccessTokenResult invalid() {
		return INVALID;
	}

	public static AccessTokenResult expired() {
		return EXPIRED;
	}

	public static AccessTokenResult valid(AuthenticatedAccount account) {
		return new AccessTokenResult(Status.VALID, Objects.requireNonNull(account));
	}
}
