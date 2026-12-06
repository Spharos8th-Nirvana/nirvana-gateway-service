package com.example.gateway.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.cloud.gateway.config.GatewayProperties;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 기동 시 라우트 정의를 검사한다. 하나라도 어기면 기동 실패.
 * <ul>
 *     <li>Path 패턴에 {@code internal}이 들어 있으면 안 된다 ({@code /internal/**}은 바깥에 열지 않음)</li>
 *     <li>모든 라우트에 {@code metadata.target-service}가 있어야 한다 (내부 토큰 aud에 사용)</li>
 * </ul>
 */
@Component
public class RouteDefinitionValidator implements InitializingBean {

	public static final String TARGET_SERVICE_METADATA = "target-service";

	private static final String PATH_PREDICATE = "Path";
	private static final String FORBIDDEN_PATH_KEYWORD = "internal";

	private final GatewayProperties gatewayProperties;

	public RouteDefinitionValidator(GatewayProperties gatewayProperties) {
		this.gatewayProperties = gatewayProperties;
	}

	@Override
	public void afterPropertiesSet() {
		validate(gatewayProperties.getRoutes());
	}

	static void validate(List<RouteDefinition> routes) {
		List<String> violations = new ArrayList<>();
		for (RouteDefinition route : routes) {
			Object targetService = route.getMetadata().get(TARGET_SERVICE_METADATA);
			if (!(targetService instanceof String name) || !StringUtils.hasText(name)) {
				violations.add("라우트 '%s'에 metadata.%s가 없습니다.".formatted(route.getId(), TARGET_SERVICE_METADATA));
			}
			for (PredicateDefinition predicate : route.getPredicates()) {
				if (!PATH_PREDICATE.equalsIgnoreCase(predicate.getName())) {
					continue;
				}
				for (String pattern : predicate.getArgs().values()) {
					if (pattern != null && pattern.toLowerCase(Locale.ROOT).contains(FORBIDDEN_PATH_KEYWORD)) {
						violations.add("라우트 '%s'의 Path '%s'에 '%s'이 들어 있습니다."
								.formatted(route.getId(), pattern, FORBIDDEN_PATH_KEYWORD));
					}
				}
			}
		}
		if (!violations.isEmpty()) {
			throw new IllegalStateException("게이트웨이 라우트 설정 오류: " + String.join(" / ", violations));
		}
	}
}
