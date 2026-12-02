package com.example.gateway.support;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * 테스트용 액세스 토큰 발급기. RSA 키쌍은 실행할 때마다 새로 만든다(레포에 키 파일 없음).
 * auth 서비스와 같은 형식: iss, sub, accountType, jti, sid, type=access, iat, exp, 헤더 kid.
 */
public final class TestJwt {

	public static final String ISSUER = "auth-service";
	public static final String KID = "test-kid";

	private static final KeyPair KEY_PAIR = generate();
	private static final KeyPair OTHER_KEY_PAIR = generate();

	private TestJwt() {
	}

	/** 게이트웨이 설정에 넣을 공개키 PEM */
	public static String publicKeyPem() {
		return "-----BEGIN PUBLIC KEY-----\n"
				+ Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(KEY_PAIR.getPublic().getEncoded())
				+ "\n-----END PUBLIC KEY-----";
	}

	public static Builder token() {
		return new Builder();
	}

	public static final class Builder {

		private String kid = KID;
		private KeyPair keyPair = KEY_PAIR;
		private final JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
				.issuer(ISSUER)
				.subject(UUID.randomUUID().toString())
				.jwtID(UUID.randomUUID().toString())
				.issueTime(new Date())
				.expirationTime(Date.from(Instant.now().plusSeconds(900)))
				.claim("accountType", "USER")
				.claim("sid", UUID.randomUUID().toString())
				.claim("type", "access");

		public Builder kid(String kid) {
			this.kid = kid;
			return this;
		}

		public Builder signedWithOtherKey() {
			this.keyPair = OTHER_KEY_PAIR;
			return this;
		}

		public Builder subject(String subject) {
			claims.subject(subject);
			return this;
		}

		public Builder expiresAt(Instant expiresAt) {
			claims.expirationTime(expiresAt == null ? null : Date.from(expiresAt));
			return this;
		}

		/** 클레임을 바꾸거나, 값이 null이면 뺀다 */
		public Builder claim(String name, Object value) {
			claims.claim(name, value);
			return this;
		}

		public String build() {
			try {
				SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).build(), claims.build());
				jwt.sign(new RSASSASigner((RSAPrivateKey) keyPair.getPrivate()));
				return jwt.serialize();
			}
			catch (JOSEException e) {
				throw new IllegalStateException(e);
			}
		}

		public String bearer() {
			return "Bearer " + build();
		}
	}

	private static KeyPair generate() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return generator.generateKeyPair();
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
