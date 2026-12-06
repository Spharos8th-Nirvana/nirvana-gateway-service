package com.example.gateway.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.web.cors.CorsConfiguration;

class CorsConfigurationValidatorTest {

	@Test
	void 프론트_주소만_있으면_통과() {
		CorsConfiguration config = base();
		assertThatCode(() -> CorsConfigurationValidator.validate(Map.of("/api/**", config))).doesNotThrowAnyException();
	}

	@Test
	void 별표_Origin은_기동_실패() {
		CorsConfiguration config = base();
		config.setAllowedOrigins(List.of("http://localhost:3000", "*"));
		assertFails(config, "*");
	}

	@Test
	void origin_patterns는_기동_실패() {
		CorsConfiguration config = base();
		config.setAllowedOriginPatterns(List.of("https://*.example.com"));
		assertFails(config, "allowed-origin-patterns");
	}

	@Test
	void allow_credentials_true는_기동_실패() {
		CorsConfiguration config = base();
		config.setAllowCredentials(true);
		assertFails(config, "allow-credentials");
	}

	private static CorsConfiguration base() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(List.of("http://localhost:3000"));
		config.setAllowCredentials(false);
		return config;
	}

	private static void assertFails(CorsConfiguration config, String message) {
		assertThatThrownBy(() -> CorsConfigurationValidator.validate(Map.of("/api/**", config)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(message);
	}
}
