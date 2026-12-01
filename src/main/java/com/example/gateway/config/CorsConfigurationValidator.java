package com.example.gateway.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.cloud.gateway.config.GlobalCorsProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;

/**
 * 기동 시 CORS 설정을 검사한다 (AUTH-97). 하나라도 어기면 기동 실패.
 * <ul>
 *     <li>허용 Origin에 {@code *} 금지 (프론트 주소만 정확히)</li>
 *     <li>{@code allowed-origin-patterns} 금지 (받은 Origin을 그대로 허용하는 효과)</li>
 *     <li>{@code allow-credentials: true} 금지 (쿠키를 쓰지 않음)</li>
 * </ul>
 */
@Component
public class CorsConfigurationValidator implements InitializingBean {

	private final GlobalCorsProperties globalCorsProperties;

	public CorsConfigurationValidator(GlobalCorsProperties globalCorsProperties) {
		this.globalCorsProperties = globalCorsProperties;
	}

	@Override
	public void afterPropertiesSet() {
		validate(globalCorsProperties.getCorsConfigurations());
	}

	static void validate(Map<String, CorsConfiguration> configurations) {
		List<String> violations = new ArrayList<>();
		configurations.forEach((path, config) -> {
			List<String> origins = config.getAllowedOrigins();
			if (origins != null && origins.stream().anyMatch(origin -> origin.contains(CorsConfiguration.ALL))) {
				violations.add("'%s'의 allowed-origins에 *가 있습니다.".formatted(path));
			}
			if (config.getAllowedOriginPatterns() != null && !config.getAllowedOriginPatterns().isEmpty()) {
				violations.add("'%s'에 allowed-origin-patterns를 쓸 수 없습니다.".formatted(path));
			}
			if (Boolean.TRUE.equals(config.getAllowCredentials())) {
				violations.add("'%s'의 allow-credentials는 false여야 합니다.".formatted(path));
			}
		});
		if (!violations.isEmpty()) {
			throw new IllegalStateException("게이트웨이 CORS 설정 오류: " + String.join(" / ", violations));
		}
	}
}
