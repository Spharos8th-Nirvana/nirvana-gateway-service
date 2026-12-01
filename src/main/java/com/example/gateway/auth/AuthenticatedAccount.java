package com.example.gateway.auth;

/**
 * 검증된 액세스 토큰에서 꺼낸 신원.
 *
 * @param accountId   {@code sub}: 계정 UUID (하위 서비스에 X-User-Id로 전달)
 * @param accountType {@code accountType}
 * @param sessionId   {@code sid}: 로그아웃·비밀번호 변경 시 폐기 확인용 (Step 6)
 */
public record AuthenticatedAccount(String accountId, AccountType accountType, String sessionId) {
}
