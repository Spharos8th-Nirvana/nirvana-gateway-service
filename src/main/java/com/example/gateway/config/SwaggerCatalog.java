package com.example.gateway.config;

import java.util.Locale;
import java.util.Set;

/**
 * 통합 Swagger에 올릴 서비스. gateway와 eureka는 문서 대상이 아니다.
 */
final class SwaggerCatalog {

	static final Set<String> EXCLUDED_SERVICES = Set.of("gateway", "eureka");

	private SwaggerCatalog() {
	}

	static boolean included(String service) {
		if (service == null || service.isBlank()) {
			return false;
		}
		return EXCLUDED_SERVICES.stream().noneMatch(excluded -> excluded.equalsIgnoreCase(service));
	}

	static String apiDocsPath(String serviceId) {
		return "/service-docs/" + serviceId.toLowerCase(Locale.ROOT) + "/v3/api-docs";
	}
}
