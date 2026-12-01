package com.example.gateway.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.gateway.auth.AccessTokenResult.Status;
import com.example.gateway.config.NirvanaGatewayProperties.Jwt;
import com.example.gateway.support.TestJwt;

class AccessTokenVerifierTest {

	private final AccessTokenVerifier verifier = verifier(TestJwt.publicKeyPem());

	@Test
	void 헤더_없음은_NONE() {
		assertThat(verifier.verify(null).status()).isEqualTo(Status.NONE);
	}

	@ParameterizedTest
	@ValueSource(strings = {"Basic abc", "Bearer ", "Bearer    ", "Bearer", "", "Bearer not-a-jwt"})
	void 형식이_틀리면_INVALID(String header) {
		assertThat(verifier.verify(header).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void 정상_토큰은_VALID와_신원() {
		String token = TestJwt.token().subject("acc-1").claim("accountType", "ADMIN").claim("sid", "s-1").build();

		AccessTokenResult result = verifier.verify("Bearer " + token);

		assertThat(result.status()).isEqualTo(Status.VALID);
		assertThat(result.account()).isEqualTo(new AuthenticatedAccount("acc-1", AccountType.ADMIN, "s-1"));
	}

	@Test
	void Bearer는_대소문자를_가리지_않는다() {
		assertThat(verifier.verify("bEaReR " + TestJwt.token().build()).status()).isEqualTo(Status.VALID);
	}

	@Test
	void 다른_키로_서명하면_INVALID() {
		assertThat(verifier.verify(TestJwt.token().signedWithOtherKey().bearer()).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void 모르는_kid는_INVALID() {
		assertThat(verifier.verify(TestJwt.token().kid("unknown").bearer()).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void iss가_다르면_INVALID() {
		assertThat(verifier.verify(TestJwt.token().claim("iss", "evil").bearer()).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void refresh_토큰은_INVALID() {
		assertThat(verifier.verify(TestJwt.token().claim("type", "refresh").bearer()).status()).isEqualTo(Status.INVALID);
	}

	@ParameterizedTest
	@ValueSource(strings = {"sub", "accountType", "jti", "sid", "type", "exp"})
	void 필수_클레임이_없으면_INVALID(String claim) {
		assertThat(verifier.verify(TestJwt.token().claim(claim, null).bearer()).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void 모르는_accountType은_INVALID() {
		assertThat(verifier.verify(TestJwt.token().claim("accountType", "ROOT").bearer()).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void 만료되면_EXPIRED() {
		String token = TestJwt.token().expiresAt(Instant.now().minusSeconds(31)).bearer();
		assertThat(verifier.verify(token).status()).isEqualTo(Status.EXPIRED);
	}

	@Test
	void 시계차이_30초_이내면_VALID() {
		String token = TestJwt.token().expiresAt(Instant.now().minusSeconds(20)).bearer();
		assertThat(verifier.verify(token).status()).isEqualTo(Status.VALID);
	}

	@Test
	void 만료됐어도_서명이_틀리면_INVALID() {
		String token = TestJwt.token().signedWithOtherKey().expiresAt(Instant.now().minusSeconds(3600)).bearer();
		assertThat(verifier.verify(token).status()).isEqualTo(Status.INVALID);
	}

	@Test
	void 줄바꿈을_문자열_n으로_쓴_PEM도_읽는다() {
		AccessTokenVerifier oneLine = verifier(TestJwt.publicKeyPem().replace("\n", "\\n"));
		assertThat(oneLine.verify(TestJwt.token().bearer()).status()).isEqualTo(Status.VALID);
	}

	@Test
	void PEM이_틀리면_기동_실패() {
		assertThatThrownBy(() -> verifier("-----BEGIN PUBLIC KEY-----\nnot-base64!!\n-----END PUBLIC KEY-----"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining(TestJwt.KID);
	}

	private static AccessTokenVerifier verifier(String pem) {
		Jwt jwt = new Jwt(TestJwt.ISSUER, List.of(new Jwt.PublicKey(TestJwt.KID, pem)), Duration.ofSeconds(30));
		return new AccessTokenVerifier(jwt, Clock.systemUTC());
	}
}
