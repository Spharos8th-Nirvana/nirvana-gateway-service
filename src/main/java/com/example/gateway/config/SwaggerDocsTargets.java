package com.example.gateway.config;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.cloud.gateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

/**
 * Swagger 문서를 가져와도 되는 서비스 목록. 라우트의 {@code metadata.target-service}에 있는 이름만 허용한다.
 * 그래서 eureka·config 같은 내부 서비스나 임의의 이름으로 문서를 요청할 수 없다.
 */
@Component
public class SwaggerDocsTargets {

	private final Set<String> services;

	public SwaggerDocsTargets(GatewayProperties gatewayProperties) {
		Set<String> names = new LinkedHashSet<>();
		gatewayProperties.getRoutes().forEach(route -> {
			if (route.getMetadata().get(RouteDefinitionValidator.TARGET_SERVICE_METADATA) instanceof String name) {
				names.add(name.toLowerCase(Locale.ROOT));
			}
		});
		this.services = Set.copyOf(names);
	}

	public boolean contains(String serviceId) {
		return serviceId != null && services.contains(serviceId.toLowerCase(Locale.ROOT));
	}

	public Set<String> services() {
		return services;
	}
}
