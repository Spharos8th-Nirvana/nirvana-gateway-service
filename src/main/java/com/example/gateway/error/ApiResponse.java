package com.example.gateway.error;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 팀 공통 응답 형식 {@code {success, data, error}}. 게이트웨이는 실패 응답만 직접 만든다.
 * 서비스별로 따로 두는 클래스이므로 JSON 모양은 auth·member 서비스와 같게 유지한다.
 */
public record ApiResponse<T>(boolean success, T data, ApiError error) {

	public static ApiResponse<Void> failure(String code, String message, String traceId) {
		return new ApiResponse<>(false, null, new ApiError(code, message, traceId, List.of()));
	}

	public record ApiError(String code, String message, String traceId,
			@JsonInclude(JsonInclude.Include.NON_EMPTY) List<ErrorDetail> details) {
	}

	public record ErrorDetail(String field, String reason) {
	}
}
