package com.example.gateway.error;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;

import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * 게이트웨이 오류 응답 {@code {success:false, data:null, error:{code, message, traceId}}}을 쓴다.
 * 예외 처리기와 요청 제한(429) 응답이 같이 쓴다.
 */
@Component
public class ErrorResponseWriter {

	private final JsonMapper jsonMapper;
	private final ObjectProvider<Tracer> tracer;

	public ErrorResponseWriter(JsonMapper jsonMapper, ObjectProvider<Tracer> tracer) {
		this.jsonMapper = jsonMapper;
		this.tracer = tracer;
	}

	public Mono<Void> write(ServerHttpResponse response, GatewayErrorCode code, HttpStatusCode status) {
		byte[] bytes = jsonMapper.writeValueAsBytes(ApiResponse.failure(code.name(), code.message(), currentTraceId()));
		response.setStatusCode(status);
		response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
		response.getHeaders().setContentLength(bytes.length);
		return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
	}

	private String currentTraceId() {
		Tracer current = tracer.getIfAvailable();
		if (current == null) {
			return null;
		}
		TraceContext context = current.currentTraceContext().context();
		return context != null ? context.traceId() : null;
	}
}
