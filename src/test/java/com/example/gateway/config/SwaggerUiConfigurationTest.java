package com.example.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SwaggerUiConfigurationTest {

	@Test
	void initializerKeepsAuthorizeAndSendsStoredBearer() {
		String script = SwaggerUiConfiguration.swaggerInitializerScript();

		assertThat(script).contains("persistAuthorization: true");
		assertThat(script).contains("requestInterceptor: attachSavedAccessToken");
		assertThat(script).contains("window.localStorage.getItem('authorized')");
		assertThat(script).contains("var accessTokenScheme = '" + GatewayOpenApiRewriter.ACCESS_TOKEN_SCHEME + "'");
		assertThat(script).contains("request.headers.Authorization = token");
	}
}
