package com.opensw.library.support;

import java.util.Map;
import org.testcontainers.mysql.MySQLContainer;

/** 모든 테스트(그리고 멀티 서버 테스트의 각 서버)가 공유하는 단일 MySQL 컨테이너. */
public final class MySqlContainerSupport {

	public static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.4")
			.withDatabaseName("library")
			.withUsername("library")
			.withPassword("library")
			.withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci",
					"--max-connections=500");

	static {
		MYSQL.start();
	}

	private MySqlContainerSupport() {
	}

	public static Map<String, Object> datasourceProperties() {
		return Map.of(
				"spring.datasource.url", MYSQL.getJdbcUrl(),
				"spring.datasource.username", MYSQL.getUsername(),
				"spring.datasource.password", MYSQL.getPassword());
	}
}
