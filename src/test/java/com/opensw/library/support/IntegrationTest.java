package com.opensw.library.support;

import com.opensw.library.loan.strategy.LoanStrategy;
import com.opensw.library.loan.strategy.LoanStrategyType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestFixtures.class)
public abstract class IntegrationTest {

	@Autowired
	protected TestFixtures fixtures;

	@Autowired
	private List<LoanStrategy> strategies;

	@Autowired
	private Environment environment;

	@DynamicPropertySource
	static void mysql(DynamicPropertyRegistry registry) {
		MySqlContainerSupport.datasourceProperties().forEach((key, value) -> registry.add(key, () -> value));
		registry.add("spring.datasource.hikari.maximum-pool-size", () -> "30");
	}

	@BeforeEach
	void cleanDatabase() {
		fixtures.truncateAll();
	}

	protected LoanStrategy strategy(LoanStrategyType type) {
		return strategies.stream().filter(candidate -> candidate.type() == type).findFirst().orElseThrow();
	}

	/** 4xx/5xx 에도 예외를 던지지 않는 클라이언트. 상태 코드를 직접 검증한다. */
	protected RestClient api() {
		return RestClient.builder()
				.baseUrl("http://localhost:" + environment.getProperty("local.server.port"))
				.defaultStatusHandler(status -> true, (request, response) -> {
				})
				.build();
	}
}
