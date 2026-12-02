package com.example.gateway.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DownstreamIdentityFilterTest {

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"   "})
	void 시크릿이_없으면_기동_실패(String secret) {
		assertThatThrownBy(() -> DownstreamIdentityFilter.validSecret(secret))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("설정되지 않았습니다");
	}

	@Test
	void 시크릿이_짧으면_기동_실패하고_값은_메시지에_없다() {
		String shortSecret = "short-secret-value";
		assertThatThrownBy(() -> DownstreamIdentityFilter.validSecret(shortSecret))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32자 이상")
				.message().doesNotContain(shortSecret);
	}

	@Test
	void 시크릿이_32자_이상이면_통과() {
		String secret = "a".repeat(32);
		assertThat(DownstreamIdentityFilter.validSecret(secret)).isEqualTo(secret);
	}
}
