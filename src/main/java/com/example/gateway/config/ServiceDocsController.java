package com.example.gateway.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.client.loadbalancer.reactive.LoadBalancedExchangeFilterFunction;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;

import com.example.gateway.error.GatewayErrorCode;
import com.example.gateway.error.GatewayException;

import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 각 서비스의 OpenAPI 문서를 게이트웨이 주소로 대신 가져온다.
 * {@code GET /service-docs/{serviceId}/v3/api-docs} → {@code http://{serviceId}/v3/api-docs} (Eureka 로드밸런싱)
 * <ul>
 *     <li>라우트의 target-service에 없는 이름은 404</li>
 *     <li>문서의 {@code servers}를 게이트웨이({@code /})로 바꿔서, Swagger "Try it out"이 게이트웨이(인증 필터)를 거치게 한다</li>
 *     <li>서비스가 없거나 응답하지 않으면 503</li>
 * </ul>
 */
@RestController
@ConditionalOnProperty(name = "gateway.swagger.enabled", havingValue = "true", matchIfMissing = true)
public class ServiceDocsController {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	private final SwaggerDocsTargets targets;
	private final WebClient webClient;
	private final JsonMapper jsonMapper;

	public ServiceDocsController(SwaggerDocsTargets targets, LoadBalancedExchangeFilterFunction loadBalancer,
			JsonMapper jsonMapper) {
		this.targets = targets;
		this.webClient = WebClient.builder().filter(loadBalancer).build();
		this.jsonMapper = jsonMapper;
	}

	@GetMapping(value = "/service-docs/{serviceId}/v3/api-docs", produces = MediaType.APPLICATION_JSON_VALUE)
	public Mono<String> apiDocs(@PathVariable String serviceId) {
		if (!targets.contains(serviceId)) {
			return Mono.error(new GatewayException(GatewayErrorCode.NOT_FOUND));
		}
		return webClient.get()
				.uri("http://{serviceId}/v3/api-docs", serviceId)
				.accept(MediaType.APPLICATION_JSON)
				.retrieve()
				.bodyToMono(String.class)
				.timeout(TIMEOUT)
				.map(this::pointServersToGateway)
				.onErrorMap(e -> !(e instanceof GatewayException),
						e -> new GatewayException(GatewayErrorCode.SERVICE_UNAVAILABLE, e));
	}

	private String pointServersToGateway(String json) {
		ObjectNode doc = (ObjectNode) jsonMapper.readTree(json);
		doc.set("servers", jsonMapper.valueToTree(List.of(Map.of("url", "/"))));
		return jsonMapper.writeValueAsString(doc);
	}
}
