package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.timesheet.IntegrationTest;
import io.rosterbill.timesheet.security.TokenIssuer;
import io.rosterbill.timesheet.staff.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks that the queries the service really sends still use the indexes made for them. The
 * transaction holds enough rows for PostgreSQL to prefer an index, and is rolled back afterwards.
 */
@IntegrationTest
@Transactional
class ShiftIndexTest {

  private static final String SUPERVISOR = "00000000-0000-7000-8000-000000000001";
  private static final String EMPLOYEE = "00000000-0000-7000-8000-000000000100";

  @Autowired private MockMvcTester mvc;
  @Autowired private TokenIssuer tokens;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void addTwentyThousandShiftsOfWhichFewAreWaiting() {
    jdbc.sql(
            """
            CREATE FUNCTION pg_temp.id(n bigint) RETURNS uuid IMMUTABLE LANGUAGE sql AS
              $$ SELECT ('00000000-0000-7000-8000-' || lpad(n::text, 12, '0'))::uuid $$;
            INSERT INTO client SELECT pg_temp.id(1), 'Index test';
            INSERT INTO staff
            SELECT pg_temp.id(n), 'index-test-' || n || '@example.com', 'Person ' || n, 'none',
                   CASE n WHEN 1 THEN 'SUPERVISOR' ELSE 'EMPLOYEE' END, 'Asia/Manila'
            FROM (SELECT 1 UNION SELECT generate_series(100, 299)) AS people (n);
            INSERT INTO assignment
            SELECT pg_temp.id(n), pg_temp.id(n), pg_temp.id(1), pg_temp.id(1)
            FROM generate_series(100, 299) AS n;
            INSERT INTO shift (id, assignment_id, staff_id, starts_at, ends_at, status,
                               submitted_at, decided_by, decided_at, version)
            SELECT gen_random_uuid(), pg_temp.id(n), pg_temp.id(n),
                   start, start + interval '8 hours',
                   CASE WHEN day = 100 THEN 'SUBMITTED' ELSE 'APPROVED' END, start,
                   CASE WHEN day < 100 THEN pg_temp.id(1) END,
                   CASE WHEN day < 100 THEN start END, 0
            FROM generate_series(1, 100) AS day, generate_series(100, 299) AS n,
                 LATERAL (SELECT timestamptz '2025-01-01Z' + day * interval '1 day') AS t (start);
            ANALYZE shift, assignment, staff, client;
            """)
        .update();
  }

  @Test
  void theApprovalQueueUsesThePendingIndex() {
    list("?status=SUBMITTED", SUPERVISOR, Role.SUPERVISOR);

    assertThat(scansOf("shift_pending")).isPositive();
  }

  @Test
  void aPersonsHistoryUsesTheHistoryIndex() {
    list("", EMPLOYEE, Role.EMPLOYEE);

    assertThat(scansOf("shift_history")).isPositive();
  }

  private void list(String query, String staffId, Role role) {
    String token = tokens.issue(staffId, role).getTokenValue();
    assertThat(mvc.get().uri("/api/shifts" + query).header("Authorization", "Bearer " + token))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.items.length()")
        .isEqualTo(50);
  }

  /** Counts scans in this transaction only. */
  private int scansOf(String index) {
    return jdbc.sql("SELECT pg_stat_get_xact_numscans(?::regclass)")
        .param(index)
        .query(Integer.class)
        .single();
  }
}
