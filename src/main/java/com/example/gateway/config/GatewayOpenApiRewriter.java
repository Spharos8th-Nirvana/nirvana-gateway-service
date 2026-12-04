package com.example.gateway.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 서비스 문서를 게이트웨이 입구 기준으로 맞춘다.
 * 서비스마다 다른 bearer 이름이면 드롭다운을 바꿀 때 Authorize 값이 끊기므로,
 * http bearer 와 Authorization 헤더 스킴은 하나의 accessToken 으로 모은다.
 * X-User-Id, X-Account-Type, X-Internal-Token 은 게이트웨이가 만들어 넣지 않으므로 문서에 그대로 둔다.
 * 호출 주소는 게이트웨이이고, 경로 앞에 서비스 아이디를 붙여 discovery locator 가 해당 서비스로 넘기게 한다.
 */
final class GatewayOpenApiRewriter {

	static final String ACCESS_TOKEN_SCHEME = "accessToken";

	private static final Pattern SERVICE_ID = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");
	private static final Set<String> METHODS = Set.of(
			"get", "post", "put", "patch", "delete", "head", "options", "trace");

	private final ObjectMapper objectMapper;

	GatewayOpenApiRewriter(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	String rewrite(String body, String gatewayOrigin, String serviceId) {
		if (serviceId == null || !SERVICE_ID.matcher(serviceId).matches()) {
			throw new IllegalArgumentException("serviceId");
		}
		try {
			JsonNode root = objectMapper.readTree(body);
			if (!(root instanceof ObjectNode document)) {
				return body;
			}
			replaceServer(document, gatewayOrigin);
			unifyBearerScheme(document);
			rewritePaths(document);
			prefixPaths(document, serviceId);
			return objectMapper.writeValueAsString(document);
		}
		catch (RuntimeException exception) {
			return body;
		}
	}

	private void replaceServer(ObjectNode document, String gatewayOrigin) {
		ArrayNode servers = objectMapper.createArrayNode();
		ObjectNode server = objectMapper.createObjectNode();
		server.put("url", gatewayOrigin);
		server.put("description", "게이트웨이. Authorize에 넣은 Authorization을 서비스에 그대로 전달한다.");
		servers.add(server);
		document.set("servers", servers);
	}

	private void unifyBearerScheme(ObjectNode document) {
		ObjectNode components = document.withObject("components");
		ObjectNode schemes = components.withObject("securitySchemes");
		List<String> bearerNames = new ArrayList<>();
		schemes.properties().forEach(entry -> {
			if (isSharedBearer(entry.getKey(), entry.getValue())) {
				bearerNames.add(entry.getKey());
			}
		});
		for (String name : bearerNames) {
			if (!ACCESS_TOKEN_SCHEME.equals(name)) {
				schemes.remove(name);
				renameSecurityKey(document, name, ACCESS_TOKEN_SCHEME);
			}
		}
		ObjectNode scheme = schemes.putObject(ACCESS_TOKEN_SCHEME);
		scheme.put("type", "http");
		scheme.put("scheme", "bearer");
		scheme.put("bearerFormat", "JWT");
		scheme.put("description", "Authorize에 넣은 액세스 토큰. Bearer 접두어 없이 값만 넣는다. 서비스를 바꿔도 이 이름으로 유지된다.");
	}

	private static boolean isSharedBearer(String name, JsonNode scheme) {
		if (ACCESS_TOKEN_SCHEME.equals(name)) {
			return true;
		}
		if (!(scheme instanceof ObjectNode object)) {
			return false;
		}
		String type = text(object, "type");
		if ("http".equalsIgnoreCase(type) && "bearer".equalsIgnoreCase(text(object, "scheme"))) {
			return true;
		}
		return "apiKey".equalsIgnoreCase(type)
				&& "header".equalsIgnoreCase(text(object, "in"))
				&& "authorization".equalsIgnoreCase(text(object, "name"));
	}

	private void renameSecurityKey(ObjectNode document, String from, String to) {
		renameSecurityArray(document.get("security"), from, to);
		JsonNode paths = document.get("paths");
		if (!(paths instanceof ObjectNode pathItems)) {
			return;
		}
		pathItems.properties().forEach(pathEntry -> {
			if (!(pathEntry.getValue() instanceof ObjectNode path)) {
				return;
			}
			renameSecurityArray(path.get("security"), from, to);
			path.properties().forEach(operationEntry -> {
				if (!METHODS.contains(operationEntry.getKey())
						|| !(operationEntry.getValue() instanceof ObjectNode operation)) {
					return;
				}
				renameSecurityArray(operation.get("security"), from, to);
			});
		});
	}

	private static void renameSecurityArray(JsonNode security, String from, String to) {
		if (!(security instanceof ArrayNode requirements)) {
			return;
		}
		for (JsonNode requirement : requirements) {
			if (!(requirement instanceof ObjectNode object) || !object.has(from)) {
				continue;
			}
			JsonNode scopes = object.remove(from);
			if (scopes != null && !object.has(to)) {
				object.set(to, scopes);
			}
		}
	}

	private void rewritePaths(ObjectNode document) {
		JsonNode paths = document.get("paths");
		if (!(paths instanceof ObjectNode pathItems)) {
			return;
		}
		pathItems.properties().forEach(entry -> rewritePath(document, entry.getValue()));
	}

	private void rewritePath(ObjectNode document, JsonNode pathItem) {
		if (!(pathItem instanceof ObjectNode path)) {
			return;
		}
		path.remove("servers");
		boolean pathNeedsToken = removeAuthorizationParameters(document, path);
		path.properties().forEach(entry -> {
			if (!METHODS.contains(entry.getKey()) || !(entry.getValue() instanceof ObjectNode operation)) {
				return;
			}
			operation.remove("servers");
			boolean operationNeedsToken = removeAuthorizationParameters(document, operation);
			if (pathNeedsToken || operationNeedsToken) {
				requireAccessToken(operation);
			}
		});
	}

	private boolean removeAuthorizationParameters(ObjectNode document, ObjectNode node) {
		JsonNode parameters = node.get("parameters");
		if (!(parameters instanceof ArrayNode originals) || originals.isEmpty()) {
			return false;
		}
		ArrayNode kept = objectMapper.createArrayNode();
		boolean removed = false;
		for (JsonNode parameter : originals) {
			if (isAuthorizationHeader(document, parameter)) {
				removed = true;
			}
			else {
				kept.add(parameter);
			}
		}
		if (kept.isEmpty()) {
			node.remove("parameters");
		}
		else {
			node.set("parameters", kept);
		}
		return removed;
	}

	private boolean isAuthorizationHeader(ObjectNode document, JsonNode parameter) {
		JsonNode resolved = resolve(document, parameter);
		if (resolved == null || !resolved.isObject()) {
			return false;
		}
		if (!"header".equalsIgnoreCase(text(resolved, "in"))) {
			return false;
		}
		String name = text(resolved, "name");
		return name != null && "authorization".equals(name.toLowerCase(Locale.ROOT));
	}

	private JsonNode resolve(ObjectNode document, JsonNode parameter) {
		String ref = text(parameter, "$ref");
		if (ref == null || !ref.startsWith("#/")) {
			return parameter;
		}
		JsonNode current = document;
		for (String token : ref.substring(2).split("/")) {
			if (current == null) {
				return null;
			}
			current = current.get(token.replace("~1", "/").replace("~0", "~"));
		}
		return current;
	}

	private void requireAccessToken(ObjectNode operation) {
		ArrayNode security = operation.withArray("security");
		for (JsonNode requirement : security) {
			if (requirement.has(ACCESS_TOKEN_SCHEME)) {
				return;
			}
		}
		ObjectNode requirement = security.addObject();
		requirement.putArray(ACCESS_TOKEN_SCHEME);
	}

	private void prefixPaths(ObjectNode document, String serviceId) {
		JsonNode paths = document.get("paths");
		if (!(paths instanceof ObjectNode pathItems)) {
			return;
		}
		String prefix = "/" + serviceId;
		ObjectNode rewritten = objectMapper.createObjectNode();
		pathItems.properties().forEach(entry -> {
			String path = entry.getKey();
			if (path.equals(prefix) || path.startsWith(prefix + "/")) {
				rewritten.set(path, entry.getValue());
			}
			else if (path.startsWith("/")) {
				rewritten.set(prefix + path, entry.getValue());
			}
			else {
				rewritten.set(prefix + "/" + path, entry.getValue());
			}
		});
		document.set("paths", rewritten);
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		if (value == null || value.isNull() || !value.isString()) {
			return null;
		}
		String text = value.stringValue();
		return text.isBlank() ? null : text;
	}
}
