package com.lenshub;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.ExtensionLog;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.ExtensionLogRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RentalApiIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private DeviceRepository deviceRepository;
  @Autowired private RentalRepository rentalRepository;
  @Autowired private ExtensionLogRepository extensionLogRepository;

  private Device cam1; // 300k/day, deposit 1M
  private Device cam2; // 350k/day, deposit 1.2M
  private Device lens1; // 150k/day, deposit 600k
  private Device lens2; // 120k/day, deposit 500k

  @BeforeEach
  void setUp() {
    extensionLogRepository.deleteAll();
    rentalRepository.deleteAll();
    deviceRepository.deleteAll();

    cam1 = saveDevice("Canon EOS R6", DeviceCategory.CAMERA, 300000, 1000000);
    cam2 = saveDevice("Sony A7 IV", DeviceCategory.CAMERA, 350000, 1200000);
    lens1 = saveDevice("Canon RF 24-70mm", DeviceCategory.LENS, 150000, 600000);
    lens2 = saveDevice("Sony FE 85mm", DeviceCategory.LENS, 120000, 500000);
  }

  private Device saveDevice(String name, DeviceCategory category, int rate, int deposit) {
    Device d = new Device();
    d.setName(name);
    d.setCategory(category);
    d.setDailyRate(rate);
    d.setDeposit(deposit);
    return deviceRepository.save(d);
  }

  private Rental saveRental(
      Device device,
      String customer,
      String start,
      String end,
      RentalStatus status,
      int extensionCount,
      int extensionFee,
      int lateFee,
      int damageFee,
      int refundAmount,
      int extraCharge,
      String returnedDate) {
    LocalDate s = LocalDate.parse(start);
    LocalDate e = LocalDate.parse(end);
    int days = (int) (e.toEpochDay() - s.toEpochDay()) + 1;
    Rental r = new Rental();
    r.setDevice(device);
    r.setCustomerName(customer);
    r.setStartDate(s);
    r.setEndDate(e);
    r.setRentalFee(days * device.getDailyRate());
    r.setDeposit(device.getDeposit());
    r.setStatus(status);
    r.setExtensionCount(extensionCount);
    r.setExtensionFee(extensionFee);
    r.setLateFee(lateFee);
    r.setDamageFee(damageFee);
    r.setRefundAmount(refundAmount);
    r.setExtraCharge(extraCharge);
    r.setReturnedDate(returnedDate != null ? LocalDate.parse(returnedDate) : null);
    return rentalRepository.save(r);
  }

  // ==================== 7.1 TESTS: 4.1 FILTERS & PICKUP ====================

  @Test
  void filterByDateIncludesEndDate() throws Exception {
    Rental r1 = saveRental(cam1, "A", "2026-12-19", "2026-12-22", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    saveRental(cam2, "B", "2026-12-23", "2026-12-25", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);

    mockMvc.perform(get("/api/rentals").param("date", "2026-12-22"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals", hasSize(1)))
        .andExpect(jsonPath("$.rentals[0].id").value(r1.getId()));
  }

  @Test
  void filterByInvalidDateReturns400() throws Exception {
    mockMvc.perform(get("/api/rentals").param("date", "2026-02-30"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(get("/api/rentals").param("date", "not-a-date"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void filterByCategoryCameraAndLensAndInvalid() throws Exception {
    saveRental(cam1, "Cam Customer", "2026-12-21", "2026-12-23", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    saveRental(lens1, "Lens Customer", "2026-12-21", "2026-12-23", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);

    mockMvc.perform(get("/api/rentals").param("category", "CAMERA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals", hasSize(1)))
        .andExpect(jsonPath("$.rentals[0].device.category").value("CAMERA"));

    mockMvc.perform(get("/api/rentals").param("category", "LENS"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals", hasSize(1)))
        .andExpect(jsonPath("$.rentals[0].device.category").value("LENS"));

    mockMvc.perform(get("/api/rentals").param("category", "DRONE"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void combinedFiltersCategoryStatusDate() throws Exception {
    saveRental(cam1, "Cam Res", "2026-12-20", "2026-12-22", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    Rental match = saveRental(lens1, "Lens Picked", "2026-12-20", "2026-12-22", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    saveRental(lens2, "Lens Res", "2026-12-20", "2026-12-22", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);

    mockMvc.perform(get("/api/rentals")
            .param("category", "LENS")
            .param("status", "PICKED_UP")
            .param("date", "2026-12-22"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rentals", hasSize(1)))
        .andExpect(jsonPath("$.rentals[0].id").value(match.getId()));
  }

  @Test
  void pickUpSuccessAndErrorCases() throws Exception {
    Rental valid = saveRental(cam1, "Today", "2026-12-21", "2026-12-23", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    Rental future = saveRental(cam2, "Future", "2026-12-24", "2026-12-26", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    Rental alreadyPicked = saveRental(lens1, "Picked", "2026-12-20", "2026-12-22", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);

    mockMvc.perform(post("/api/rentals/{id}/pickup", valid.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rental.status").value("PICKED_UP"));

    mockMvc.perform(post("/api/rentals/{id}/pickup", future.getId()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/rentals/{id}/pickup", alreadyPicked.getId()))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());

    mockMvc.perform(post("/api/rentals/{id}/pickup", 99999L))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());
  }

  // ==================== 7.2 TESTS: 4.2 EXTENSION & HISTORY ====================

  @Test
  void extend1Day3Days5Days7DaysAndVerifyProgressiveFeesAndDbHistory() throws Exception {
    Rental r1 = saveRental(cam1, "Ext1", "2026-12-21", "2026-12-22", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    // +1 day: 300,000
    mockMvc.perform(post("/api/rentals/{id}/extend", r1.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-23\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(300000))
        .andExpect(jsonPath("$.rental.extensionCount").value(1))
        .andExpect(jsonPath("$.history", hasSize(1)));

    // +3 days: 900,000
    mockMvc.perform(post("/api/rentals/{id}/extend", r1.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-26\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(900000))
        .andExpect(jsonPath("$.rental.extensionCount").value(2))
        .andExpect(jsonPath("$.rental.extensionFee").value(1200000))
        .andExpect(jsonPath("$.history", hasSize(2)));

    // 3rd extension blocked -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", r1.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-27\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());

    // Verify DB persistence
    List<ExtensionLog> logs = extensionLogRepository.findByRentalIdOrderByIdAsc(r1.getId());
    assertEquals(2, logs.size());
    assertEquals(1, logs.get(0).getAddedDays());
    assertEquals(3, logs.get(1).getAddedDays());

    // +5 days on cam1 (300k/day): 3*300k + 2*240k = 1,380,000
    Rental r5 = saveRental(cam2, "Ext5", "2026-12-21", "2026-12-22", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    // cam2 = 350k/day -> 3*350k + 2*280k = 1,050,000 + 560,000 = 1,610,000
    mockMvc.perform(post("/api/rentals/{id}/extend", r5.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-27\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(1610000));

    // +7 days on lens1 (150k/day): 3*150k + 4*120k = 450k + 480k = 930,000
    Rental r7 = saveRental(lens1, "Ext7", "2026-12-21", "2026-12-22", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/extend", r7.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-29\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(930000));

    // GET detail returns persisted history
    mockMvc.perform(get("/api/rentals/{id}", r7.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.history", hasSize(1)))
        .andExpect(jsonPath("$.history[0].addedDays").value(7))
        .andExpect(jsonPath("$.history[0].fee").value(930000));
  }

  @Test
  void extendValidationAndConflictRules() throws Exception {
    Rental active = saveRental(lens1, "Active", "2026-12-23", "2026-12-25", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    saveRental(lens1, "NextBooking", "2026-12-28", "2026-12-30", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);
    Rental overdue = saveRental(cam1, "Overdue", "2026-12-16", "2026-12-19", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    Rental cancelled = saveRental(lens2, "Cancelled", "2026-12-22", "2026-12-24", RentalStatus.CANCELLED, 0, 0, 0, 0, 0, 0, null);
    Rental returned = saveRental(cam2, "Returned", "2026-12-10", "2026-12-12", RentalStatus.RETURNED, 0, 0, 0, 0, 1200000, 0, "2026-12-12");

    // +8 days -> 400
    mockMvc.perform(post("/api/rentals/{id}/extend", active.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2027-01-02\"}"))
        .andExpect(status().isBadRequest());

    // invalid date -> 400
    mockMvc.perform(post("/api/rentals/{id}/extend", active.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-02-30\"}"))
        .andExpect(status().isBadRequest());

    // newEndDate <= oldEndDate -> 400
    mockMvc.perform(post("/api/rentals/{id}/extend", active.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-25\"}"))
        .andExpect(status().isBadRequest());

    // overlap boundary: other starts ON newEndDate (2026-12-28) -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", active.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-28\"}"))
        .andExpect(status().isConflict());

    // overlap inside -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", active.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-29\"}"))
        .andExpect(status().isConflict());

    // overdue -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", overdue.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-22\"}"))
        .andExpect(status().isConflict());

    // cancelled -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", cancelled.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-26\"}"))
        .andExpect(status().isConflict());

    // returned -> 409
    mockMvc.perform(post("/api/rentals/{id}/extend", returned.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-15\"}"))
        .andExpect(status().isConflict());
  }

  // ==================== 7.3 TESTS: 4.3 RETURN & SETTLEMENT ====================

  @Test
  void returnOnTimeAndEarlyReturnNoRentalFeeRefund() throws Exception {
    Rental onTime = saveRental(cam1, "OnTime", "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", onTime.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(0))
        .andExpect(jsonPath("$.lateFee").value(0))
        .andExpect(jsonPath("$.damageFee").value(0))
        .andExpect(jsonPath("$.refundAmount").value(1000000))
        .andExpect(jsonPath("$.extraCharge").value(0))
        .andExpect(jsonPath("$.rental.status").value("RETURNED"))
        .andExpect(jsonPath("$.rental.returnedDate").value("2026-12-21"));

    // Early return (TODAY 2026-12-21 < endDate 2026-12-23): rentalFee stays 900,000 (no refund of unused days)
    Rental early = saveRental(cam1, "Early", "2026-12-21", "2026-12-23", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", early.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":0}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(0))
        .andExpect(jsonPath("$.lateFee").value(0))
        .andExpect(jsonPath("$.rental.rentalFee").value(900000))
        .andExpect(jsonPath("$.refundAmount").value(1000000))
        .andExpect(jsonPath("$.extraCharge").value(0));

    // Returned rental cannot be picked up or extended
    mockMvc.perform(post("/api/rentals/{id}/pickup", early.getId()))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/rentals/{id}/extend", early.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newEndDate\":\"2026-12-25\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void returnLate1Day2Days3PlusDaysDepositCapAndDamageFee() throws Exception {
    // 1 day late on cam1 (300k/day, dep 1M): lateFee = 150k
    Rental late1 = saveRental(cam1, "Late1", "2026-12-18", "2026-12-20", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", late1.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(1))
        .andExpect(jsonPath("$.lateFee").value(150000))
        .andExpect(jsonPath("$.refundAmount").value(850000))
        .andExpect(jsonPath("$.extraCharge").value(0));

    // 2 days late on cam1 (300k/day, dep 1M) + damage 80k: lateFee = 300k, total = 380k, refund = 620k
    Rental late2 = saveRental(cam1, "Late2", "2026-12-16", "2026-12-19", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", late2.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":80000}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(2))
        .andExpect(jsonPath("$.lateFee").value(300000))
        .andExpect(jsonPath("$.damageFee").value(80000))
        .andExpect(jsonPath("$.refundAmount").value(620000))
        .andExpect(jsonPath("$.extraCharge").value(0));

    // 3 days late on lens2 (120k/day, dep 500k): 2*60k + 1*120k = 240k
    Rental late3 = saveRental(lens2, "Late3", "2026-12-16", "2026-12-18", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", late3.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(3))
        .andExpect(jsonPath("$.lateFee").value(240000))
        .andExpect(jsonPath("$.refundAmount").value(260000));

    // 5 days late on cam2 (350k/day, dep 1.2M): raw = 2*175k + 3*350k = 1.4M -> capped at 1.2M; + damage 250k -> extraCharge 250k
    Rental capped = saveRental(cam2, "Capped", "2026-12-12", "2026-12-16", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    mockMvc.perform(post("/api/rentals/{id}/return", capped.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":250000}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.lateDays").value(5))
        .andExpect(jsonPath("$.lateFee").value(1200000))
        .andExpect(jsonPath("$.damageFee").value(250000))
        .andExpect(jsonPath("$.refundAmount").value(0))
        .andExpect(jsonPath("$.extraCharge").value(250000));
  }

  @Test
  void returnValidationAndErrorCases() throws Exception {
    Rental picked = saveRental(cam1, "Picked", "2026-12-19", "2026-12-21", RentalStatus.PICKED_UP, 0, 0, 0, 0, 0, 0, null);
    Rental reserved = saveRental(cam2, "Reserved", "2026-12-21", "2026-12-23", RentalStatus.RESERVED, 0, 0, 0, 0, 0, 0, null);

    // Negative damageFee -> 400
    mockMvc.perform(post("/api/rentals/{id}/return", picked.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":-1000}"))
        .andExpect(status().isBadRequest());

    // String damageFee -> 400
    mockMvc.perform(post("/api/rentals/{id}/return", picked.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":\"abc\"}"))
        .andExpect(status().isBadRequest());

    // Decimal damageFee -> 400
    mockMvc.perform(post("/api/rentals/{id}/return", picked.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"damageFee\":12.5}"))
        .andExpect(status().isBadRequest());

    // Reserved rental -> 409
    mockMvc.perform(post("/api/rentals/{id}/return", reserved.getId()))
        .andExpect(status().isConflict());

    // Not found -> 404
    mockMvc.perform(post("/api/rentals/{id}/return", 99999L))
        .andExpect(status().isNotFound());
  }

  // ==================== 7.4 TESTS: RETURN REPORTS ====================

  @Test
  void returnReportWithDataEmptyAndInvalidParams() throws Exception {
    // 2 returned rentals in Dec 2026: 1 on time, 1 late
    saveRental(cam1, "OnTime", "2026-12-08", "2026-12-10", RentalStatus.RETURNED, 0, 0, 0, 0, 1000000, 0, "2026-12-10");
    saveRental(lens2, "Late", "2026-12-13", "2026-12-15", RentalStatus.RETURNED, 1, 120000, 240000, 80000, 180000, 0, "2026-12-18");
    // Revenue = (900,000) + (360,000 + 120,000 + 240,000 + 80,000) = 1,700,000

    mockMvc.perform(get("/api/reports/returns").param("from", "2026-12-01").param("to", "2026-12-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalReturned").value(2))
        .andExpect(jsonPath("$.lateReturned").value(1))
        .andExpect(jsonPath("$.lateRate").value(50))
        .andExpect(jsonPath("$.revenue").value(1700000));

    // Empty range
    mockMvc.perform(get("/api/reports/returns").param("from", "2026-01-01").param("to", "2026-01-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalReturned").value(0))
        .andExpect(jsonPath("$.lateReturned").value(0))
        .andExpect(jsonPath("$.lateRate").value(0))
        .andExpect(jsonPath("$.revenue").value(0));

    // Missing from / to / invalid / from > to -> 400
    mockMvc.perform(get("/api/reports/returns").param("from", "2026-12-01"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/returns").param("to", "2026-12-31"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/returns").param("from", "2026-12-99").param("to", "2026-12-31"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/returns").param("from", "2026-12-31").param("to", "2026-12-01"))
        .andExpect(status().isBadRequest());
  }

  // ==================== 7.5 REGRESSION TESTS ====================

  @Test
  void regressionHealthDevicesCreateAndOverlap() throws Exception {
    mockMvc.perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ok").value(true))
        .andExpect(jsonPath("$.today").value("2026-12-21"));

    mockMvc.perform(get("/api/devices"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.devices", hasSize(4)));

    String body = String.format(
        "{\"deviceId\":%d,\"customerName\":\"Nguyen Van A\",\"startDate\":\"2026-12-24\",\"endDate\":\"2026-12-25\"}",
        cam1.getId());
    mockMvc.perform(post("/api/rentals")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.rental.rentalFee").value(600000))
        .andExpect(jsonPath("$.rental.status").value("RESERVED"));

    // Overlap blocked -> 409
    String overlapBody = String.format(
        "{\"deviceId\":%d,\"customerName\":\"Nguyen Van B\",\"startDate\":\"2026-12-25\",\"endDate\":\"2026-12-26\"}",
        cam1.getId());
    mockMvc.perform(post("/api/rentals")
            .contentType(MediaType.APPLICATION_JSON)
            .content(overlapBody))
        .andExpect(status().isConflict());
  }
}
