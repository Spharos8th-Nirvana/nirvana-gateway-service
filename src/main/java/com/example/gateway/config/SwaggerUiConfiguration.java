package com.example.gateway.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.webjars.WebJarVersionLocator;

import java.net.URI;

/**
 * Gateway에서 /swagger-ui/index.html 로 통합 문서를 제공한다.
 * webjars 기본 initializer(Petstore) 대신 Eureka 기반 설정을 주입한다.
 * Authorize 값은 localStorage에 남고, 서비스를 바꿔도 같은 accessToken 스킴으로 요청에 붙는다.
 */
@Configuration
@ConditionalOnProperty(name = "gateway.swagger.enabled", havingValue = "true", matchIfMissing = true)
public class SwaggerUiConfiguration {

	private static final String SWAGGER_UI_WEBJAR = "swagger-ui";

	@Bean
	public RouterFunction<ServerResponse> swaggerUiRoutes() {
		WebJarVersionLocator locator = new WebJarVersionLocator();
		String version = locator.version(SWAGGER_UI_WEBJAR);
		if (version == null || version.isBlank()) {
			throw new IllegalStateException("classpath에서 swagger-ui webjar를 찾을 수 없습니다.");
		}

		ClassPathResource swaggerUiLocation = new ClassPathResource(
				"META-INF/resources/webjars/swagger-ui/" + version + "/");

		String initializer = swaggerInitializerScript();

		return RouterFunctions.route()
				.GET("/swagger-ui/swagger-initializer.js",
						request -> ServerResponse.ok()
								.contentType(MediaType.valueOf("text/javascript"))
								.bodyValue(initializer))
				.GET("/swagger-ui.html",
						request -> ServerResponse.temporaryRedirect(URI.create("/swagger-ui/index.html")).build())
				.GET("/swagger-ui",
						request -> ServerResponse.temporaryRedirect(URI.create("/swagger-ui/index.html")).build())
				.resources("/swagger-ui/**", swaggerUiLocation)
				.build();
	}

	static String swaggerInitializerScript() {
		String scheme = GatewayOpenApiRewriter.ACCESS_TOKEN_SCHEME;
		return """
				window.onload = function() {
				  var accessTokenScheme = '%s';

				  function attachSavedAccessToken(request) {
				    try {
				      var url = new URL(request.url, window.location.href);
				      if (url.origin !== window.location.origin || !url.pathname.startsWith('/api/v1/')) {
				        return request;
				      }
				      var raw = window.localStorage.getItem('authorized');
				      if (!raw) {
				        return request;
				      }
				      var saved = JSON.parse(raw);
				      var entry = saved && saved[accessTokenScheme];
				      var token = '';
				      if (typeof entry === 'string') {
				        token = entry.trim();
				      } else if (entry && typeof entry.value === 'string') {
				        token = entry.value.trim();
				      }
				      if (!token) {
				        return request;
				      }
				      request.headers = request.headers || {};
				      if (request.headers.Authorization || request.headers.authorization) {
				        return request;
				      }
				      if (token.toLowerCase().indexOf('bearer ') !== 0) {
				        token = 'Bearer ' + token;
				      }
				      request.headers.Authorization = token;
				    } catch (ignore) {
				    }
				    return request;
				  }

				  fetch('/swagger-services-config')
				    .then(function(response) { return response.json(); })
				    .then(function(config) {
				      var options = {
				        dom_id: '#swagger-ui',
				        deepLinking: true,
				        presets: [
				          SwaggerUIBundle.presets.apis,
				          SwaggerUIStandalonePreset
				        ],
				        plugins: [
				          SwaggerUIBundle.plugins.DownloadUrl
				        ],
				        layout: 'StandaloneLayout',
				        persistAuthorization: true,
				        requestInterceptor: attachSavedAccessToken,
				        validatorUrl: null
				      };

				      if (config.urls && config.urls.length > 0) {
				        options.urls = config.urls;
				        options['urls.primaryName'] = config.urls[0].name;
				      }

				      window.ui = SwaggerUIBundle(options);
				    })
				    .catch(function(error) {
				      console.error('Failed to load swagger services config', error);
				      window.ui = SwaggerUIBundle({
				        dom_id: '#swagger-ui',
				        deepLinking: true,
				        presets: [
				          SwaggerUIBundle.presets.apis,
				          SwaggerUIStandalonePreset
				        ],
				        plugins: [
				          SwaggerUIBundle.plugins.DownloadUrl
				        ],
				        layout: 'StandaloneLayout',
				        validatorUrl: null,
				        spec: {
				          openapi: '3.0.0',
				          info: {
				            title: 'No services registered',
				            description: 'Eureka에 등록된 서비스가 없습니다. 서비스 기동 후 새로고침하세요.',
				            version: '0.0.0'
				          },
				          paths: {}
				        }
				      });
				    });
				};
				""".formatted(scheme);
	}
}
