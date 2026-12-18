package com.lenshub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.dto.ReturnReportResponse;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.DeviceCategory;
import com.lenshub.model.ExtensionLog;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.ExtensionLogRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  public static final int MAX_EXTENSION_COUNT = 2;
  public static final int MAX_ADDED_DAYS = 7;
  public static final int FULL_PRICE_ADDED_DAYS = 3;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final ExtensionLogRepository extensionLogRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      ExtensionLogRepository extensionLogRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
    this.extensionLogRepository = extensionLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** Both periods include their first and last day. */
  public static boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
    return !startA.isAfter(endB) && !startB.isAfter(endA);
  }

  public List<Device> listDevices() {
    return deviceRepository.findAllByOrderByIdAsc();
  }

  public List<Rental> listRentals(String statusFilter, String categoryFilter, String dateFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    DeviceCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try {
        category = DeviceCategory.valueOf(categoryFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category filter");
      }
    }
    LocalDate targetDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      targetDate = parseStrictDate(dateFilter, "date");
    }

    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (category != null) {
      final DeviceCategory targetCategory = category;
      rentals = rentals.stream().filter(r -> r.getDevice().getCategory() == targetCategory).toList();
    }
    if (targetDate != null) {
      final LocalDate filterDate = targetDate;
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(filterDate) && !r.getEndDate().isBefore(filterDate))
          .toList();
    }
    return rentals;
  }

  private Rental findRental(Long rentalId) {
    return rentalRepository.findById(rentalId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Rental not found"));
  }

  private boolean hasConflict(Long deviceId, Long ignoredRentalId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .filter(other -> ignoredRentalId == null || !other.getId().equals(ignoredRentalId))
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

  @Transactional
  public Rental createRental(CreateRentalRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getDeviceId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deviceId is required");
    }
    Device device = deviceRepository.findById(request.getDeviceId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found"));
    LocalDate startDate = parseStrictDate(request.getStartDate(), "startDate");
    LocalDate endDate = parseStrictDate(request.getEndDate(), "endDate");
    if (startDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startDate cannot be in the past");
    }
    if (endDate.isBefore(startDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "endDate cannot be before startDate");
    }
    long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
    if (days > MAX_RENTAL_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A rental lasts at most 14 days");
    }
    if (hasConflict(device.getId(), null, startDate, endDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is already rented in this period");
    }

    Rental rental = new Rental();
    rental.setDevice(device);
    rental.setCustomerName(request.getCustomerName().trim());
    rental.setStartDate(startDate);
    rental.setEndDate(endDate);
    rental.setRentalFee((int) days * device.getDailyRate());
    rental.setDeposit(device.getDeposit());
    rental.setStatus(RentalStatus.RESERVED);
    return rentalRepository.save(rental);
  }

  @Transactional
  public Rental pickUpRental(Long rentalId) {
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.RESERVED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED rentals can be picked up");
    }
    LocalDate today = getToday();
    if (today.isBefore(rental.getStartDate()) || today.isAfter(rental.getEndDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Pick-up is only allowed during the rental period");
    }
    rental.setStatus(RentalStatus.PICKED_UP);
    return rentalRepository.save(rental);
  }

  public Map<String, Object> getRentalDetail(Long rentalId) {
    Rental rental = findRental(rentalId);
    List<ExtensionLog> history = extensionLogRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", rental, "history", history);
  }

  @Transactional
  public Map<String, Object> extendRental(Long rentalId, String rawNewEndDate) {
    LocalDate newEndDate = parseStrictDate(rawNewEndDate, "newEndDate");
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.RESERVED && rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only RESERVED or PICKED_UP rentals can be extended");
    }
    LocalDate oldEndDate = rental.getEndDate();
    if (!newEndDate.isAfter(oldEndDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newEndDate must be after the current endDate");
    }
    int addedDays = (int) ChronoUnit.DAYS.between(oldEndDate, newEndDate);
    if (addedDays > MAX_ADDED_DAYS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "One extension adds at most 7 days");
    }
    LocalDate today = getToday();
    if (oldEndDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Rental is overdue; return it instead of extending");
    }
    if (rental.getExtensionCount() >= MAX_EXTENSION_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum extension limit (2) reached");
    }
    if (hasConflict(rental.getDevice().getId(), rental.getId(), oldEndDate.plusDays(1), newEndDate)) {
      throw new ApiException(HttpStatus.CONFLICT, "Device is booked by another rental in the extra days");
    }

    int dailyRate = rental.getDevice().getDailyRate();
    int fullPriceDays = Math.min(addedDays, FULL_PRICE_ADDED_DAYS);
    int discountedDays = Math.max(0, addedDays - FULL_PRICE_ADDED_DAYS);
    int discountedDailyRate = (int) Math.round(dailyRate * 0.8);
    int fee = fullPriceDays * dailyRate + discountedDays * discountedDailyRate;

    rental.setEndDate(newEndDate);
    rental.setExtensionCount(rental.getExtensionCount() + 1);
    rental.setExtensionFee(rental.getExtensionFee() + fee);
    Rental saved = rentalRepository.save(rental);

    ExtensionLog log = new ExtensionLog();
    log.setRentalId(rentalId);
    log.setOldEndDate(oldEndDate);
    log.setNewEndDate(newEndDate);
    log.setAddedDays(addedDays);
    log.setFee(fee);
    log.setCreatedAt(today);
    extensionLogRepository.save(log);

    List<ExtensionLog> history = extensionLogRepository.findByRentalIdOrderByIdAsc(rentalId);
    return Map.of("rental", saved, "fee", fee, "history", history);
  }

  private int parseDamageFee(JsonNode rawDamageFee) {
    if (rawDamageFee == null || rawDamageFee.isNull()) {
      return 0;
    }
    if (!rawDamageFee.isIntegralNumber() || !rawDamageFee.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    int value = rawDamageFee.asInt();
    if (value < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "damageFee must be a non-negative integer");
    }
    return value;
  }

  @Transactional
  public Map<String, Object> returnRental(Long rentalId, JsonNode rawDamageFee) {
    int damageFee = parseDamageFee(rawDamageFee);
    Rental rental = findRental(rentalId);
    if (rental.getStatus() != RentalStatus.PICKED_UP) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PICKED_UP rentals can be returned");
    }

    LocalDate today = getToday();
    long lateDays = Math.max(0, ChronoUnit.DAYS.between(rental.getEndDate(), today));
    int dailyRate = rental.getDevice().getDailyRate();
    long halfRateDays = Math.min(lateDays, 2);
    long fullRateDays = Math.max(0, lateDays - 2);
    long halfDailyRate = Math.round(dailyRate * 0.5);
    long rawLateFee = halfRateDays * halfDailyRate + fullRateDays * dailyRate;
    int lateFee = (int) Math.min(rawLateFee, rental.getDeposit());

    long totalCharge = (long) lateFee + damageFee;
    int refundAmount = (int) Math.max(0, rental.getDeposit() - totalCharge);
    int extraCharge = (int) Math.max(0, totalCharge - rental.getDeposit());

    rental.setLateFee(lateFee);
    rental.setDamageFee(damageFee);
    rental.setRefundAmount(refundAmount);
    rental.setExtraCharge(extraCharge);
    rental.setStatus(RentalStatus.RETURNED);
    rental.setReturnedDate(today);
    Rental saved = rentalRepository.save(rental);

    return Map.of(
        "rental", saved,
        "lateDays", lateDays,
        "lateFee", lateFee,
        "damageFee", damageFee,
        "refundAmount", refundAmount,
        "extraCharge", extraCharge);
  }

  public ReturnReportResponse getReturnReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from cannot be after to");
    }

    List<Rental> returnedRentals =
        rentalRepository.findByStatusAndReturnedDateBetween(RentalStatus.RETURNED, from, to);
    int totalReturned = returnedRentals.size();
    int lateReturned = (int) returnedRentals.stream()
        .filter(r -> r.getReturnedDate() != null && r.getReturnedDate().isAfter(r.getEndDate()))
        .count();
    int lateRate = totalReturned == 0
        ? 0
        : (int) Math.round((lateReturned * 100.0) / totalReturned);
    long revenue = returnedRentals.stream()
        .mapToLong(r -> (long) r.getRentalFee() + r.getExtensionFee() + r.getLateFee() + r.getDamageFee())
        .sum();

    return new ReturnReportResponse(
        from.toString(),
        to.toString(),
        totalReturned,
        lateReturned,
        lateRate,
        revenue);
  }
}
