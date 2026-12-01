package com.example.gateway.error;

/**
 * 게이트웨이 필터가 요청을 막을 때 던지는 예외. {@link GatewayErrorWebExceptionHandler}가 공통 형식으로 바꾼다.
 */
public class GatewayException extends RuntimeException {

	private final GatewayErrorCode errorCode;

	public GatewayException(GatewayErrorCode errorCode) {
		super(errorCode.name());
		this.errorCode = errorCode;
	}

	public GatewayException(GatewayErrorCode errorCode, Throwable cause) {
		super(errorCode.name(), cause);
		this.errorCode = errorCode;
	}

	public GatewayErrorCode errorCode() {
		return errorCode;
	}
}
