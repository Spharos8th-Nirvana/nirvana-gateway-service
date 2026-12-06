package com.example.gateway.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 테스트용 가짜 하위 서비스. 받은 요청(메서드, 경로, 쿼리, 헤더)을 JSON으로 그대로 돌려준다.
 * <pre>
 * { "method": "GET", "path": "/api/v1/...", "query": "a=1", "headers": { "x-user-id": "..." } }
 * </pre>
 * 헤더 이름은 소문자로 바꾸고, 같은 이름이 여러 개면 쉼표로 잇는다.
 * 쿼리 {@code fake-status}로 응답 상태를, {@code fake-delay-ms}로 응답 지연을 정할 수 있다.
 * {@code fake-cors=true}이면 {@code Access-Control-Allow-Origin: *}을 붙인다.
 */
public final class FakeDownstream {

	/** 이 경로는 받은 요청 대신 OpenAPI 문서를 돌려준다 */
	public static final String OPENAPI_PATH = "/v3/api-docs";

	private static FakeDownstream instance;

	private final HttpServer server;

	private FakeDownstream() throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", this::handle);
		server.start();
	}

	public static synchronized FakeDownstream get() {
		if (instance == null) {
			try {
				instance = new FakeDownstream();
			}
			catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}
		return instance;
	}

	public int port() {
		return server.getAddress().getPort();
	}

	public String baseUrl() {
		return "http://localhost:" + port();
	}

	private void handle(HttpExchange exchange) throws IOException {
		exchange.getRequestBody().readAllBytes();

		if (OPENAPI_PATH.equals(exchange.getRequestURI().getRawPath())) {
			// 서비스가 자기 주소를 servers에 넣어 보내는 OpenAPI 문서
			respond(exchange, 200, "{\"openapi\":\"3.1.0\",\"info\":{\"title\":\"fake\",\"version\":\"1\"},"
					+ "\"servers\":[{\"url\":\"http://10.0.0.7:8081\"}],\"paths\":{\"/api/v1/bookings\":{}}}");
			return;
		}

		Map<String, String> headers = new TreeMap<>();
		for (Map.Entry<String, List<String>> entry : exchange.getRequestHeaders().entrySet()) {
			headers.put(entry.getKey().toLowerCase(Locale.ROOT), String.join(",", entry.getValue()));
		}
		StringJoiner headerJson = new StringJoiner(",", "{", "}");
		headers.forEach((name, value) -> headerJson.add(quote(name) + ":" + quote(value)));

		String body = "{\"method\":" + quote(exchange.getRequestMethod())
				+ ",\"path\":" + quote(exchange.getRequestURI().getRawPath())
				+ ",\"query\":" + quote(exchange.getRequestURI().getRawQuery())
				+ ",\"headers\":" + headerJson + "}";
		String query = exchange.getRequestURI().getRawQuery();
		int delayMs = intParam(query, "fake-delay-ms", 0);
		if (delayMs > 0) {
			try {
				Thread.sleep(delayMs);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
		if (query != null && query.contains("fake-cors=true")) {
			// 하위 서비스가 실수로 CORS 헤더를 붙인 경우
			exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
		}
		respond(exchange, intParam(query, "fake-status", 200), body);
	}

	/** 쿼리 파라미터로 응답을 조절한다: {@code fake-status=400}, {@code fake-delay-ms=2000} */
	private static int intParam(String query, String name, int defaultValue) {
		if (query == null) {
			return defaultValue;
		}
		for (String pair : query.split("&")) {
			if (pair.startsWith(name + "=")) {
				return Integer.parseInt(pair.substring(name.length() + 1));
			}
		}
		return defaultValue;
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private static String quote(String value) {
		if (value == null) {
			return "null";
		}
		StringBuilder sb = new StringBuilder("\"");
		for (char c : value.toCharArray()) {
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					}
					else {
						sb.append(c);
					}
				}
			}
		}
		return sb.append('"').toString();
	}
}
