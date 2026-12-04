package com.example.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class GatewayOpenApiRewriterTest {

	private final JsonMapper objectMapper = JsonMapper.builder().build();
	private final GatewayOpenApiRewriter rewriter = new GatewayOpenApiRewriter(objectMapper);

	@Test
	void bearerSchemesShareAccessTokenAndCallsGoThroughGateway() {
		String spec = """
				{
				  "openapi": "3.0.1",
				  "servers": [{ "url": "http://10.0.0.8:8082" }],
				  "paths": {
				    "/api/v1/auth/login": {
				      "post": {
				        "parameters": [{ "name": "page", "in": "query", "schema": { "type": "integer" } }]
				      }
				    },
				    "/api/v1/boards": {
				      "get": {
				        "security": [{ "bearerAuth": [] }],
				        "parameters": [
				          { "name": "Authorization", "in": "header", "schema": { "type": "string" } },
				          { "name": "X-User-Id", "in": "header", "schema": { "type": "string" } }
				        ]
				      }
				    },
				    "/api/v1/profiles/me": {
				      "parameters": [{ "$ref": "#/components/parameters/AuthorizationHeader" }],
				      "get": {
				        "security": [{ "X-User-Id": [], "X-Account-Type": [] }],
				        "parameters": [{ "name": "X-Internal-Token", "in": "header", "schema": { "type": "string" } }]
				      }
				    }
				  },
				  "components": {
				    "parameters": {
				      "AuthorizationHeader": { "name": "Authorization", "in": "header", "schema": { "type": "string" } }
				    },
				    "securitySchemes": {
				      "bearerAuth": { "type": "http", "scheme": "bearer", "bearerFormat": "JWT" },
				      "X-User-Id": { "type": "apiKey", "in": "header", "name": "X-User-Id" },
				      "X-Account-Type": { "type": "apiKey", "in": "header", "name": "X-Account-Type" }
				    }
				  }
				}
				""";

		JsonNode rewritten = objectMapper.readTree(rewriter.rewrite(spec, "http://localhost:8000", "community-service"));

		assertThat(rewritten.get("servers").get(0).get("url").stringValue()).isEqualTo("http://localhost:8000");
		JsonNode schemes = rewritten.get("components").get("securitySchemes");
		assertThat(schemes.has("bearerAuth")).isFalse();
		assertThat(schemes.get(GatewayOpenApiRewriter.ACCESS_TOKEN_SCHEME).get("scheme").stringValue()).isEqualTo("bearer");
		assertThat(schemes.has("X-User-Id")).isTrue();
		assertThat(schemes.has("X-Account-Type")).isTrue();

		JsonNode login = rewritten.get("paths").get("/community-service/api/v1/auth/login").get("post");
		assertThat(login.has("security")).isFalse();
		assertThat(login.get("parameters").get(0).get("name").stringValue()).isEqualTo("page");

		JsonNode boards = rewritten.get("paths").get("/community-service/api/v1/boards").get("get");
		assertThat(boards.get("security").get(0).has(GatewayOpenApiRewriter.ACCESS_TOKEN_SCHEME)).isTrue();
		assertThat(boards.get("parameters").size()).isEqualTo(1);
		assertThat(boards.get("parameters").get(0).get("name").stringValue()).isEqualTo("X-User-Id");

		JsonNode profile = rewritten.get("paths").get("/community-service/api/v1/profiles/me");
		assertThat(profile.has("parameters")).isFalse();
		JsonNode profileGet = profile.get("get");
		assertThat(profileGet.get("security").get(0).has("X-User-Id")).isTrue();
		assertThat(profileGet.get("security").get(0).has("X-Account-Type")).isTrue();
		assertThat(profileGet.get("security").get(1).has(GatewayOpenApiRewriter.ACCESS_TOKEN_SCHEME)).isTrue();
		assertThat(profileGet.get("parameters").get(0).get("name").stringValue()).isEqualTo("X-Internal-Token");
	}

	@Test
	void invalidDocumentIsLeftUnchanged() {
		assertThat(rewriter.rewrite("not-json", "http://localhost:8000", "auth-service")).isEqualTo("not-json");
		assertThat(rewriter.rewrite("[]", "http://localhost:8000", "auth-service")).isEqualTo("[]");
	}

	@Test
	void rejectsServiceIdThatIsNotAGatewayPathSegment() {
		assertThatThrownBy(() -> rewriter.rewrite("{}", "http://localhost:8000", "../auth"))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
