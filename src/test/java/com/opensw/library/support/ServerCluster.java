package com.opensw.library.support;

import com.opensw.library.LibraryApplication;
import com.opensw.library.loan.strategy.LoanStrategyType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * 같은 MySQL 을 바라보는 애플리케이션 서버 N 대를 한 JVM 안에 별도 컨텍스트로 띄운다.
 * 각 서버는 자신만의 빈(=자신만의 synchronized 락)·커넥션 풀·톰캣을 가지므로 실제 다중 서버 배포와 같은 조건이다.
 */
public final class ServerCluster implements AutoCloseable {

	private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"([A-Z_]+)\"");

	private final List<ConfigurableApplicationContext> contexts = new ArrayList<>();
	private final List<RestClient> clients = new ArrayList<>();

	private ServerCluster() {
	}

	public static ServerCluster start(int servers, LoanStrategyType strategy) {
		ServerCluster cluster = new ServerCluster();
		for (int i = 0; i < servers; i++) {
			Map<String, Object> properties = new HashMap<>(MySqlContainerSupport.datasourceProperties());
			properties.put("server.port", 0);
			properties.put("library.loan.strategy", strategy.name());
			properties.put("spring.datasource.hikari.maximum-pool-size", 30);
			properties.put("spring.main.banner-mode", "off");
			properties.put("logging.level.root", "WARN");
			// properties() 는 기본값이라 application.yml 에 덮인다. 커맨드라인 인자로 넘겨 우선순위를 높인다.
			String[] args = properties.entrySet().stream()
					.map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
					.toArray(String[]::new);
			ConfigurableApplicationContext context = new SpringApplicationBuilder(LibraryApplication.class).run(args);
			cluster.contexts.add(context);
			cluster.clients.add(RestClient.builder()
					.baseUrl("http://localhost:" + context.getEnvironment().getProperty("local.server.port"))
					.defaultStatusHandler(status -> true, (request, response) -> {
					})
					.build());
		}
		return cluster;
	}

	public int size() {
		return clients.size();
	}

	/** i 번째 요청은 (i % 서버 수) 번 서버로 보낸다 (라운드 로빈 로드밸런서 흉내). 성공이면 null, 실패면 에러 코드. */
	public String borrow(int requestIndex, long memberId, long bookId) {
		return post(requestIndex, "/api/loans", Map.of("memberId", memberId, "bookId", bookId), 201);
	}

	public String returnBook(int requestIndex, long loanId) {
		return post(requestIndex, "/api/loans/" + loanId + "/return", null, 200);
	}

	private String post(int requestIndex, String uri, Object body, int expectedStatus) {
		RestClient client = clients.get(requestIndex % clients.size());
		RestClient.RequestBodySpec spec = client.post().uri(uri).contentType(MediaType.APPLICATION_JSON);
		if (body != null) {
			spec.body(body);
		}
		return spec.exchange((request, response) -> {
			if (response.getStatusCode().value() == expectedStatus) {
				return null;
			}
			String payload = new String(response.getBody().readAllBytes());
			Matcher matcher = ERROR_CODE.matcher(payload);
			return matcher.find() ? matcher.group(1) : "HTTP_" + response.getStatusCode().value();
		});
	}

	@Override
	public void close() {
		contexts.forEach(ConfigurableApplicationContext::close);
	}
}
