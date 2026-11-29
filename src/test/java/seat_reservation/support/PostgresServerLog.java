package seat_reservation.support;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.testcontainers.postgresql.PostgreSQLContainer;

public class PostgresServerLog implements ServerLog {

	private static final Pattern PROCESS = Pattern.compile("[Pp]rocess (\\d+)");
	
	private static final Pattern LINE_HEAD = Pattern.compile("\\d{4}-\\d{2}-\\d{2} \\S+ \\S+ \\[(\\d+)\\] ");
	
	private static final String LINE_PREFIX = "%m [%p] %e ";
	
	private final PostgreSQLContainer container;
	
	public PostgresServerLog(PostgreSQLContainer container) {
		this.container = container;
	}
	
	public static String[] command() {
		return new String[] {
				"postgres",
				"-c", "fsync=off",
				
				// 서버가 받은 SQL을 전부 로그로 남기는 설정
				"-c", "log_statement=all",
				
				// 줄마다 밀리초 시각과 프로세스 번호를 붙인다
				"-c", "log_line_prefix=" + LINE_PREFIX
		};
	}
	
	@Override
	public int position() {
		return container.getLogs().length();
	}

	@Override
	public String since(int position) {
		return container.getLogs().substring(position);
	}

	@Override
	public boolean hasReport(String log, DBMSError error) {
		return log.contains("] " + error.sqlState() + " ");
	}

	@Override
	public Set<String> sessionsOf(Throwable failure) {
		Set<String> pids = new LinkedHashSet<>();
		
		for (Throwable t = failure; t != null; t = t.getCause()) {
			if (t instanceof SQLException && t.getMessage() != null) {
				Matcher m = PROCESS.matcher(t.getMessage());
				while (m.find()) {
					pids.add(m.group(1));
				}
			}
		}
		
		return pids;
	}

	@Override
	public String linesOf(String log, Set<String> sessions) {
		if (sessions.isEmpty()) {
			return log;
		}
		
		StringBuilder sb = new StringBuilder();
		boolean keep = false;
		
		for (String line : log.lines().toList()) {
			Matcher head = LINE_HEAD.matcher(line);
			if (head.lookingAt()) {
				keep = sessions.contains(head.group(1));
			}
			
			if (keep) {
				sb.append(line).append('\n');
			}
		}
		
		return sb.toString();
	}

}
