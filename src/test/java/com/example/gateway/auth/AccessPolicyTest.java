package com.example.gateway.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;

import com.example.gateway.auth.AccessPolicy.Access;
import com.example.gateway.config.NirvanaGatewayProperties;

class AccessPolicyTest {

	private final AccessPolicy policy = new AccessPolicy(new NirvanaGatewayProperties.Auth(
			List.of("GET /api/v1/temples/**", "post  /api/v1/auth/login", "/api/v1/admin/notices/**"),
			List.of("GET /api/v1/temples/me"),
			List.of("/api/v1/admin/**"),
			List.of("DELETE /api/v1/auth/me/withdrawal")));

	@Test
	void 공개_보호_관리자_판정() {
		assertThat(decide(HttpMethod.GET, "/api/v1/temples/abc")).isEqualTo(Access.PUBLIC);
		assertThat(decide(HttpMethod.GET, "/api/v1/temples")).isEqualTo(Access.PUBLIC);
		assertThat(decide(HttpMethod.POST, "/api/v1/temples")).isEqualTo(Access.PROTECTED);
		assertThat(decide(HttpMethod.GET, "/api/v1/temples/me")).isEqualTo(Access.PROTECTED);
		assertThat(decide(HttpMethod.POST, "/api/v1/auth/login")).isEqualTo(Access.PUBLIC);
		assertThat(decide(HttpMethod.GET, "/api/v1/bookings")).isEqualTo(Access.PROTECTED);
	}

	@Test
	void 관리자경로는_공개목록에_있어도_관리자() {
		assertThat(decide(HttpMethod.GET, "/api/v1/admin/notices/1")).isEqualTo(Access.ADMIN);
	}

	@Test
	void 탈퇴유예_허용경로() {
		assertThat(policy.isWithdrawalPendingAllowed(HttpMethod.DELETE, PathContainer.parsePath("/api/v1/auth/me/withdrawal"))).isTrue();
		assertThat(policy.isWithdrawalPendingAllowed(HttpMethod.GET, PathContainer.parsePath("/api/v1/bookings"))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {"GET", "GET api/v1/x", "FETCH /api/v1/x", "GET /a /b", "/api/{bad"})
	void 규칙_형식이_틀리면_기동_실패(String rule) {
		assertThatThrownBy(() -> new AccessPolicy(new NirvanaGatewayProperties.Auth(List.of(rule), List.of(), List.of(), List.of())))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(rule);
	}

	@ParameterizedTest
	@ValueSource(strings = {"/a/../b", "/a/./b", "/a//b", "/a/%2e%2e/b", "/a/b%2Fc", "/a/b%5Cc"})
	void 정규화되지_않은_경로(String path) {
		assertThat(AuthorizationFilter.isNormalized(PathContainer.parsePath(path))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {"/", "/api/v1/temples/abc", "/api/v1/temples/abc/", "/a/b;c=1"})
	void 정규화된_경로(String path) {
		assertThat(AuthorizationFilter.isNormalized(PathContainer.parsePath(path))).isTrue();
	}

	private Access decide(HttpMethod method, String path) {
		return policy.decide(method, PathContainer.parsePath(path));
	}
}
