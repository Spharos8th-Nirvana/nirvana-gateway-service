package com.example.gateway.config;

import java.util.Locale;

import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * 서비스 OpenAPI를 받아 공통 accessToken 스킴과 게이트웨이 서버 주소로 바꾼 뒤 통합 UI에 준다.
 * 이 조회는 문서만 가져오며, 클라이언트의 Authorization 을 서비스 호출에서 제거하지 않는다.
 */
@RestController
public class ServiceApiDocsProxyController {

	private final WebClient webClient;
	private final DiscoveryClient discoveryClient;
	private final GatewayOpenApiRewriter openApiRewriter;

	public ServiceApiDocsProxyController(@LoadBalanced WebClient.Builder loadBalancedWebClientBuilder,
			DiscoveryClient discoveryClient) {
		this.webClient = loadBalancedWebClientBuilder.build();
		this.discoveryClient = discoveryClient;
		this.openApiRewriter = new GatewayOpenApiRewriter(JsonMapper.builder().build());
	}

	@GetMapping("/service-docs/{serviceId}/v3/api-docs")
	public Mono<ResponseEntity<String>> apiDocs(@PathVariable String serviceId, ServerWebExchange exchange) {
		String normalized = serviceId.toLowerCase(Locale.ROOT);
		if (!SwaggerCatalog.included(normalized) || !discoveryClient.getServices().stream()
				.anyMatch(service -> service.equalsIgnoreCase(normalized))) {
			return Mono.just(ResponseEntity.notFound().build());
		}
		return webClient.get()
				.uri("http://" + normalized + "/v3/api-docs")
				.retrieve()
				.bodyToMono(String.class)
				.map(body -> ResponseEntity.ok()
						.contentType(MediaType.APPLICATION_JSON)
						.body(openApiRewriter.rewrite(body, origin(exchange), normalized)))
				.onErrorResume(exception -> Mono.just(ResponseEntity.notFound().build()));
	}

	private static String origin(ServerWebExchange exchange) {
		var uri = exchange.getRequest().getURI();
		int port = uri.getPort();
		if (port < 0) {
			return uri.getScheme() + "://" + uri.getHost();
		}
		return uri.getScheme() + "://" + uri.getHost() + ":" + port;
	}
}
