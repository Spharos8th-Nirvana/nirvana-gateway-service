package com.example.gateway.auth;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;

import com.example.gateway.config.NirvanaGatewayProperties;

/**
 * 요청 경로가 공개인지, 관리자 전용인지 판정한다. 설정 형식이 틀리면 기동 실패.
 * <ul>
 *     <li>관리자 경로: 공개 목록에 있어도 항상 보호 + ADMIN만</li>
 *     <li>공개 경로: public-paths에 걸리고 protected-overrides에 걸리지 않음</li>
 *     <li>그 밖: 보호 경로</li>
 * </ul>
 */
@Component
public class AccessPolicy {

	public enum Access {
		PUBLIC, PROTECTED, ADMIN
	}

	private final List<AccessRule> publicRules;
	private final List<AccessRule> protectedOverrides;
	private final List<AccessRule> adminRules;

	@Autowired
	public AccessPolicy(NirvanaGatewayProperties properties) {
		this(properties.auth());
	}

	AccessPolicy(NirvanaGatewayProperties.Auth auth) {
		this.publicRules = auth.publicPaths().stream().map(AccessRule::parse).toList();
		this.protectedOverrides = auth.protectedOverrides().stream().map(AccessRule::parse).toList();
		this.adminRules = auth.adminPaths().stream().map(AccessRule::parse).toList();
	}

	public Access decide(HttpMethod method, PathContainer path) {
		if (anyMatch(adminRules, method, path)) {
			return Access.ADMIN;
		}
		if (anyMatch(publicRules, method, path) && !anyMatch(protectedOverrides, method, path)) {
			return Access.PUBLIC;
		}
		return Access.PROTECTED;
	}

	private static boolean anyMatch(List<AccessRule> rules, HttpMethod method, PathContainer path) {
		for (AccessRule rule : rules) {
			if (rule.matches(method, path)) {
				return true;
			}
		}
		return false;
	}
}
