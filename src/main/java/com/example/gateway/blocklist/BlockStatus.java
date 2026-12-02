package com.example.gateway.blocklist;

/**
 * Redis 차단 확인 결과. 여러 키가 함께 있으면 위에 있는 것이 우선한다.
 */
public enum BlockStatus {
	/** {@code auth:revoked-sid:{sid}}: 로그아웃·비밀번호 변경 등으로 폐기된 세션 */
	REVOKED_SESSION,
	/** {@code auth:blocked-account:{sub}}: 정지·삭제된 계정 */
	BLOCKED_ACCOUNT,
	/** {@code auth:withdrawal-pending:{sub}}: 탈퇴 신청 후 유예 중 */
	WITHDRAWAL_PENDING,
	/** 차단 없음 */
	NONE
}
