package com.example.gateway.auth;

import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpMethod;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * {@code "GET /api/v1/temples/**"} 또는 {@code "/api/v1/admin/**"}(모든 메서드) 형식의 경로 규칙.
 */
record AccessRule(HttpMethod method, PathPattern pattern) {

	private static final Set<String> METHODS = Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");

	static AccessRule parse(String rule) {
		String[] parts = rule.trim().split("\\s+");
		try {
			if (parts.length == 1 && parts[0].startsWith("/")) {
				return new AccessRule(null, PathPatternParser.defaultInstance.parse(parts[0]));
			}
			if (parts.length == 2 && METHODS.contains(parts[0].toUpperCase(Locale.ROOT)) && parts[1].startsWith("/")) {
				return new AccessRule(HttpMethod.valueOf(parts[0].toUpperCase(Locale.ROOT)),
						PathPatternParser.defaultInstance.parse(parts[1]));
			}
		}
		catch (RuntimeException e) {
			throw invalid(rule, e);
		}
		throw invalid(rule, null);
	}

	boolean matches(HttpMethod requestMethod, PathContainer path) {
		return (method == null || method.equals(requestMethod)) && pattern.matches(path);
	}

	private static IllegalStateException invalid(String rule, Throwable cause) {
		return new IllegalStateException(
				"gateway.auth 경로 규칙 '%s'의 형식이 틀립니다. \"메서드 /경로\" 또는 \"/경로\"로 적습니다.".formatted(rule), cause);
	}
}
