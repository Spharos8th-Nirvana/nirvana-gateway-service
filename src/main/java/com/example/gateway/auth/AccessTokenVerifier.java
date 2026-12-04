package com.example.gateway.auth;

import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.example.gateway.config.NirvanaGatewayProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * {@code Authorization: Bearer} 액세스 토큰을 검증한다 (AUTH-35·41).
 * RS256 서명(헤더 kid로 공개키 선택), iss, type=access, sub·accountType·jti·sid, exp를 확인한다.
 */
@Component
public class AccessTokenVerifier {

	static final String BEARER_PREFIX = "bearer ";
	static final String CLAIM_ACCOUNT_TYPE = "accountType";
	static final String CLAIM_SESSION_ID = "sid";
	static final String CLAIM_TOKEN_TYPE = "type";
	static final String ACCESS_TOKEN_TYPE = "access";

	private static final String PEM_HEADER = "-----BEGIN PUBLIC KEY-----";
	private static final String PEM_FOOTER = "-----END PUBLIC KEY-----";

	private final String issuer;
	private final Duration clockSkew;
	private final Map<String, JWSVerifier> verifiers;
	private final Clock clock;

	@Autowired
	public AccessTokenVerifier(NirvanaGatewayProperties properties) {
		this(properties.jwt(), Clock.systemUTC());
	}

	AccessTokenVerifier(NirvanaGatewayProperties.Jwt jwt, Clock clock) {
		this.issuer = jwt.issuer();
		this.clockSkew = jwt.clockSkew();
		this.clock = clock;
		Map<String, JWSVerifier> byKid = new HashMap<>();
		for (NirvanaGatewayProperties.Jwt.PublicKey key : jwt.publicKeys()) {
			if (byKid.put(key.kid(), new RSASSAVerifier(parsePublicKey(key))) != null) {
				throw new IllegalStateException("gateway.jwt.public-keys에 kid '%s'가 중복됩니다.".formatted(key.kid()));
			}
		}
		this.verifiers = Map.copyOf(byKid);
	}

	public AccessTokenResult verify(String authorizationHeader) {
		if (authorizationHeader == null) {
			return AccessTokenResult.none();
		}
		if (authorizationHeader.length() <= BEARER_PREFIX.length()
				|| !authorizationHeader.substring(0, BEARER_PREFIX.length()).toLowerCase(Locale.ROOT).equals(BEARER_PREFIX)) {
			return AccessTokenResult.invalid();
		}
		String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
		if (token.isEmpty()) {
			return AccessTokenResult.invalid();
		}

		try {
			SignedJWT jwt = SignedJWT.parse(token);
			if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
				return AccessTokenResult.invalid();
			}
			JWSVerifier verifier = jwt.getHeader().getKeyID() == null ? null : verifiers.get(jwt.getHeader().getKeyID());
			if (verifier == null || !jwt.verify(verifier)) {
				return AccessTokenResult.invalid();
			}
			return checkClaims(jwt.getJWTClaimsSet());
		}
		catch (ParseException | JOSEException | IllegalArgumentException e) {
			return AccessTokenResult.invalid();
		}
	}

	private AccessTokenResult checkClaims(JWTClaimsSet claims) throws ParseException {
		String subject = claims.getSubject();
		String accountType = claims.getStringClaim(CLAIM_ACCOUNT_TYPE);
		String sessionId = claims.getStringClaim(CLAIM_SESSION_ID);
		Date expiresAt = claims.getExpirationTime();
		if (!issuer.equals(claims.getIssuer())
				|| !ACCESS_TOKEN_TYPE.equals(claims.getStringClaim(CLAIM_TOKEN_TYPE))
				|| !StringUtils.hasText(subject)
				|| !StringUtils.hasText(claims.getJWTID())
				|| !StringUtils.hasText(sessionId)
				|| expiresAt == null) {
			return AccessTokenResult.invalid();
		}
		AccountType type;
		try {
			type = AccountType.valueOf(accountType == null ? "" : accountType);
		}
		catch (IllegalArgumentException e) {
			return AccessTokenResult.invalid();
		}
		if (Instant.now(clock).isAfter(expiresAt.toInstant().plus(clockSkew))) {
			return AccessTokenResult.expired();
		}
		return AccessTokenResult.valid(new AuthenticatedAccount(subject, type, sessionId));
	}

	private static RSAPublicKey parsePublicKey(NirvanaGatewayProperties.Jwt.PublicKey key) {
		try {
			String base64 = key.publicKey()
					.replace("\\n", "")
					.replace(PEM_HEADER, "")
					.replace(PEM_FOOTER, "")
					.replaceAll("\\s", "");
			byte[] der = Base64.getDecoder().decode(base64);
			return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
		}
		catch (Exception e) {
			throw new IllegalStateException(
					"gateway.jwt.public-keys의 kid '%s' 공개키를 RSA 공개키(X.509 PEM)로 읽을 수 없습니다.".formatted(key.kid()), e);
		}
	}
}
