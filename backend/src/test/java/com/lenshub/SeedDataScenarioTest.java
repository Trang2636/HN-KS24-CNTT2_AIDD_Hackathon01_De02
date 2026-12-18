package com.lenshub;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SeedDataScenarioTest {

  @Autowired private TestRestTemplate rest;
  @Autowired private DataSource dataSource;

  @BeforeEach
  void loadInitSqlSeed() throws Exception {
    try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement()) {
      st.execute("SET REFERENTIAL_INTEGRITY FALSE");
      st.execute("TRUNCATE TABLE extension_logs");
      st.execute("TRUNCATE TABLE rentals");
      st.execute("TRUNCATE TABLE devices");
      st.execute("SET REFERENTIAL_INTEGRITY TRUE");

      String sql = Files.readString(Path.of("../database/init.sql"));
      int insertStart = sql.indexOf("INSERT INTO devices");
      String inserts = sql.substring(insertStart);
      for (String stmt : inserts.split(";")) {
        String trimmed = stmt.trim();
        if (!trimmed.isEmpty()) {
          st.execute(trimmed);
        }
      }
    }
  }

  private ResponseEntity<String> postJson(String url, String json) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(json, headers), String.class);
  }

  @Test
  void verifyAllExamScenariosAgainstInitSqlSeed() {
    // === 4.1 ===
    ResponseEntity<String> r41_date = rest.getForEntity("/api/rentals?date=2026-12-22", String.class);
    assertEquals(HttpStatus.OK, r41_date.getStatusCode());
    assertTrue(r41_date.getBody().contains("\"id\":3"));
    assertTrue(r41_date.getBody().contains("\"id\":6"));
    System.out.println("EVIDENCE_4.1_DATE_2026-12-22=" + r41_date.getStatusCode().value() + " " + r41_date.getBody());

    ResponseEntity<String> r41_badDate = rest.getForEntity("/api/rentals?date=2026-02-30", String.class);
    assertEquals(HttpStatus.BAD_REQUEST, r41_badDate.getStatusCode());
    System.out.println("EVIDENCE_4.1_BAD_DATE=" + r41_badDate.getStatusCode().value() + " " + r41_badDate.getBody());

    ResponseEntity<String> r41_badCat = rest.getForEntity("/api/rentals?category=DRONE", String.class);
    assertEquals(HttpStatus.BAD_REQUEST, r41_badCat.getStatusCode());
    System.out.println("EVIDENCE_4.1_BAD_CAT=" + r41_badCat.getStatusCode().value() + " " + r41_badCat.getBody());

    ResponseEntity<String> r41_combo = rest.getForEntity("/api/rentals?category=LENS&status=PICKED_UP&date=2026-12-22", String.class);
    assertEquals(HttpStatus.OK, r41_combo.getStatusCode());
    System.out.println("EVIDENCE_4.1_COMBO=" + r41_combo.getStatusCode().value() + " " + r41_combo.getBody());

    ResponseEntity<String> r41_pickupOk = rest.postForEntity("/api/rentals/1/pickup", null, String.class);
    assertEquals(HttpStatus.OK, r41_pickupOk.getStatusCode());
    System.out.println("EVIDENCE_4.1_PICKUP_1=" + r41_pickupOk.getStatusCode().value() + " " + r41_pickupOk.getBody());

    ResponseEntity<String> r41_pickupEarly = rest.postForEntity("/api/rentals/2/pickup", null, String.class);
    assertEquals(HttpStatus.CONFLICT, r41_pickupEarly.getStatusCode());
    System.out.println("EVIDENCE_4.1_PICKUP_2=" + r41_pickupEarly.getStatusCode().value() + " " + r41_pickupEarly.getBody());

    ResponseEntity<String> r41_pickup404 = rest.postForEntity("/api/rentals/9999/pickup", null, String.class);
    assertEquals(HttpStatus.NOT_FOUND, r41_pickup404.getStatusCode());
    System.out.println("EVIDENCE_4.1_PICKUP_9999=" + r41_pickup404.getStatusCode().value() + " " + r41_pickup404.getBody());

    // === 4.2 ===
    // +2 days on rental #3 (250k/day, end=12-22 -> 12-24): fee = 500,000
    ResponseEntity<String> r42_ext2 = postJson("/api/rentals/3/extend", "{\"newEndDate\":\"2026-12-24\"}");
    assertEquals(HttpStatus.OK, r42_ext2.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_3_2DAYS=" + r42_ext2.getStatusCode().value() + " " + r42_ext2.getBody());

    // +5 days on rental #1 (300k/day, end=12-23 -> 12-28): fee = 3*300k + 2*240k = 1,380,000
    ResponseEntity<String> r42_ext5 = postJson("/api/rentals/1/extend", "{\"newEndDate\":\"2026-12-28\"}");
    assertEquals(HttpStatus.OK, r42_ext5.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_1_5DAYS=" + r42_ext5.getStatusCode().value() + " " + r42_ext5.getBody());

    // Conflict boundary: rental #4 (dev 4, 12-23..12-25) -> 12-28 (rental #5 starts 12-28) -> 409
    ResponseEntity<String> r42_conflict = postJson("/api/rentals/4/extend", "{\"newEndDate\":\"2026-12-28\"}");
    assertEquals(HttpStatus.CONFLICT, r42_conflict.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_4_CONFLICT=" + r42_conflict.getStatusCode().value() + " " + r42_conflict.getBody());

    // 3rd extension on rental #9 (extension_count=2) -> 409
    ResponseEntity<String> r42_third = postJson("/api/rentals/9/extend", "{\"newEndDate\":\"2026-12-30\"}");
    assertEquals(HttpStatus.CONFLICT, r42_third.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_9_THIRD=" + r42_third.getStatusCode().value() + " " + r42_third.getBody());

    // Invalid newEndDate -> 400
    ResponseEntity<String> r42_badDate = postJson("/api/rentals/6/extend", "{\"newEndDate\":\"2026-02-30\"}");
    assertEquals(HttpStatus.BAD_REQUEST, r42_badDate.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_6_BADDATE=" + r42_badDate.getStatusCode().value() + " " + r42_badDate.getBody());

    // Overdue rental #10 (end=12-19 < 12-21) -> 409
    ResponseEntity<String> r42_overdue = postJson("/api/rentals/10/extend", "{\"newEndDate\":\"2026-12-22\"}");
    assertEquals(HttpStatus.CONFLICT, r42_overdue.getStatusCode());
    System.out.println("EVIDENCE_4.2_EXT_10_OVERDUE=" + r42_overdue.getStatusCode().value() + " " + r42_overdue.getBody());

    // View history of rental #1
    ResponseEntity<String> r42_hist = rest.getForEntity("/api/rentals/1", String.class);
    assertEquals(HttpStatus.OK, r42_hist.getStatusCode());
    System.out.println("EVIDENCE_4.2_HISTORY_1=" + r42_hist.getStatusCode().value() + " " + r42_hist.getBody());

    // === 4.3 ===
    // Report on initial seed before new returns (5 returned, 3 late, 60%, revenue 4,280,000)
    ResponseEntity<String> r43_repInitial = rest.getForEntity("/api/reports/returns?from=2026-12-01&to=2026-12-31", String.class);
    assertEquals(HttpStatus.OK, r43_repInitial.getStatusCode());
    System.out.println("EVIDENCE_4.3_REPORT_INITIAL=" + r43_repInitial.getStatusCode().value() + " " + r43_repInitial.getBody());

    // Report invalid params (from > to) -> 400
    ResponseEntity<String> r43_repBad = rest.getForEntity("/api/reports/returns?from=2026-12-31&to=2026-12-01", String.class);
    assertEquals(HttpStatus.BAD_REQUEST, r43_repBad.getStatusCode());
    System.out.println("EVIDENCE_4.3_REPORT_BAD=" + r43_repBad.getStatusCode().value() + " " + r43_repBad.getBody());

    // Late 2 days: rental #10 (end=12-19, rate=300k, dep=1M) + damageFee=80,000 -> lateFee=300k, refund=620k
    ResponseEntity<String> r43_late2 = postJson("/api/rentals/10/return", "{\"damageFee\":80000}");
    assertEquals(HttpStatus.OK, r43_late2.getStatusCode());
    System.out.println("EVIDENCE_4.3_RETURN_10_LATE2=" + r43_late2.getStatusCode().value() + " " + r43_late2.getBody());

    // Late 5 days (capped at deposit 1.2M) + damageFee=250,000: rental #11 -> lateFee=1.2M, refund=0, extraCharge=250k
    ResponseEntity<String> r43_late5 = postJson("/api/rentals/11/return", "{\"damageFee\":250000}");
    assertEquals(HttpStatus.OK, r43_late5.getStatusCode());
    System.out.println("EVIDENCE_4.3_RETURN_11_CAPPED=" + r43_late5.getStatusCode().value() + " " + r43_late5.getBody());

    // Early return: rental #6 (end=12-22 > 12-21, rentalFee=360k, dep=500k) -> no rentalFee refund, lateFee=0, refund=500k
    ResponseEntity<String> r43_early = postJson("/api/rentals/6/return", "{}");
    assertEquals(HttpStatus.OK, r43_early.getStatusCode());
    System.out.println("EVIDENCE_4.3_RETURN_6_EARLY=" + r43_early.getStatusCode().value() + " " + r43_early.getBody());

    // Invalid damageFee (-50000) -> 400
    ResponseEntity<String> r43_badDmg = postJson("/api/rentals/7/return", "{\"damageFee\":-50000}");
    assertEquals(HttpStatus.BAD_REQUEST, r43_badDmg.getStatusCode());
    System.out.println("EVIDENCE_4.3_RETURN_7_BADDMG=" + r43_badDmg.getStatusCode().value() + " " + r43_badDmg.getBody());

    // Return RESERVED rental #2 -> 409
    ResponseEntity<String> r43_notPicked = postJson("/api/rentals/2/return", "{}");
    assertEquals(HttpStatus.CONFLICT, r43_notPicked.getStatusCode());
    System.out.println("EVIDENCE_4.3_RETURN_2_RESERVED=" + r43_notPicked.getStatusCode().value() + " " + r43_notPicked.getBody());
  }
}
