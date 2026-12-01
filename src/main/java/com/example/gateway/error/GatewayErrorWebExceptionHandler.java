package com.example.gateway.error;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * 게이트웨이에서 생긴 오류를 {@code {success:false, data:null, error:{code, message, traceId}}}로 응답한다.
 * Spring 기본 처리기(-1)보다 먼저 실행된다.
 * 하위 서비스가 보낸 오류 응답은 예외가 아니므로 여기를 거치지 않고 그대로 전달된다.
 */
@Component
@Order(-3)
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);

	private final JsonMapper jsonMapper;
	private final ObjectProvider<Tracer> tracer;

	public GatewayErrorWebExceptionHandler(JsonMapper jsonMapper, ObjectProvider<Tracer> tracer) {
		this.jsonMapper = jsonMapper;
		this.tracer = tracer;
	}

	@Override
	public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
		ServerHttpResponse response = exchange.getResponse();
		if (response.isCommitted()) {
			return Mono.error(ex);
		}

		ErrorResolution resolved = resolve(ex);
		log(exchange, resolved, ex);

		ApiResponse<Void> body = ApiResponse.failure(resolved.code().name(), resolved.code().message(), currentTraceId());
		byte[] bytes = jsonMapper.writeValueAsBytes(body);

		response.setStatusCode(resolved.status());
		response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
		response.getHeaders().setContentLength(bytes.length);
		DataBuffer buffer = response.bufferFactory().wrap(bytes);
		return response.writeWith(Mono.just(buffer));
	}

	/** 예외(원인 포함)를 오류 코드와 응답 상태로 바꾼다. */
	static ErrorResolution resolve(Throwable ex) {
		for (Throwable t = ex; t != null; t = t.getCause()) {
			if (t instanceof GatewayException ge) {
				return ErrorResolution.of(ge.errorCode());
			}
			if (t instanceof ResponseStatusException rse) {
				// 라우트 없음 404, 인스턴스 없음 503, 응답 시간 초과 504 등
				return fromStatus(rse.getStatusCode());
			}
			if (t instanceof TimeoutException) {
				return ErrorResolution.of(GatewayErrorCode.GATEWAY_TIMEOUT);
			}
			if (t instanceof ConnectException) {
				// 인스턴스는 있지만 연결이 안 됨(서비스 다운, 연결 시간 초과)
				return ErrorResolution.of(GatewayErrorCode.SERVICE_UNAVAILABLE);
			}
		}
		return ErrorResolution.of(GatewayErrorCode.INTERNAL_SERVER_ERROR);
	}

	private static ErrorResolution fromStatus(HttpStatusCode status) {
		return switch (status.value()) {
			case 401 -> ErrorResolution.of(GatewayErrorCode.UNAUTHORIZED);
			case 403 -> ErrorResolution.of(GatewayErrorCode.FORBIDDEN);
			case 404 -> ErrorResolution.of(GatewayErrorCode.NOT_FOUND);
			case 429 -> ErrorResolution.of(GatewayErrorCode.RATE_LIMITED);
			case 503 -> ErrorResolution.of(GatewayErrorCode.SERVICE_UNAVAILABLE);
			case 504 -> ErrorResolution.of(GatewayErrorCode.GATEWAY_TIMEOUT);
			// 명세: 위에 없는 4xx(405·413·415 등)는 상태코드를 유지하고 INVALID_REQUEST
			default -> status.is4xxClientError()
					? new ErrorResolution(GatewayErrorCode.INVALID_REQUEST, status)
					: ErrorResolution.of(GatewayErrorCode.INTERNAL_SERVER_ERROR);
		};
	}

	private void log(ServerWebExchange exchange, ErrorResolution resolved, Throwable ex) {
		String request = exchange.getRequest().getMethod() + " " + exchange.getRequest().getPath().value();
		if (resolved.code() == GatewayErrorCode.INTERNAL_SERVER_ERROR) {
			log.error("게이트웨이 처리 중 예상하지 못한 오류: {}", request, ex);
		}
		else if (resolved.status().is5xxServerError()) {
			log.warn("{} -> {} ({})", request, resolved.code(), ex.toString());
		}
		else {
			log.debug("{} -> {} ({})", request, resolved.code(), ex.toString());
		}
	}

	private String currentTraceId() {
		Tracer current = tracer.getIfAvailable();
		if (current == null) {
			return null;
		}
		TraceContext context = current.currentTraceContext().context();
		return context != null ? context.traceId() : null;
	}

	record ErrorResolution(GatewayErrorCode code, HttpStatusCode status) {

		static ErrorResolution of(GatewayErrorCode code) {
			return new ErrorResolution(code, code.status());
		}
	}
}
