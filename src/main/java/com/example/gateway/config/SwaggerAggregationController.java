package com.example.gateway.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Swagger UI 드롭다운에 넣을 서비스 문서 목록. GET /swagger-services-config
 * 라우트 target-service 중 지금 Eureka에 등록된 서비스만 보여준다. 문서는 {@link ServiceDocsController}가 가져온다.
 */
@RestController
@ConditionalOnProperty(name = "gateway.swagger.enabled", havingValue = "true", matchIfMissing = true)
public class SwaggerAggregationController {

	private final DiscoveryClient discoveryClient;
	private final SwaggerDocsTargets targets;

	public SwaggerAggregationController(DiscoveryClient discoveryClient, SwaggerDocsTargets targets) {
		this.discoveryClient = discoveryClient;
		this.targets = targets;
	}

	@GetMapping("/swagger-services-config")
	public Map<String, Object> swaggerServicesConfig() {
		Set<String> registered = discoveryClient.getServices().stream()
				.map(service -> service.toLowerCase(Locale.ROOT))
				.collect(Collectors.toSet());

		List<Map<String, String>> urls = targets.services().stream()
				.filter(registered::contains)
				.sorted()
				.map(serviceId -> {
					Map<String, String> entry = new LinkedHashMap<>();
					entry.put("name", serviceId);
					entry.put("url", "/service-docs/" + serviceId + "/v3/api-docs");
					return entry;
				})
				.toList();

		Map<String, Object> config = new LinkedHashMap<>();
		config.put("urls", urls);
		config.put("validatorUrl", "");
		if (!urls.isEmpty()) {
			config.put("urls.primaryName", urls.get(0).get("name"));
		}
		return config;
	}
}
