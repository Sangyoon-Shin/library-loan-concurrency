package com.opensw.library.common;

import com.opensw.library.loan.strategy.LoanStrategyType;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "library")
public record LibraryProperties(Loan loan, Catalog catalog) {

	public record Loan(LoanStrategyType strategy, int periodDays, int maxPerMember) {
	}

	public record Catalog(int defaultQuantity, Kakao kakao) {
	}

	public record Kakao(String baseUrl, String restApiKey) {
	}
}
