package com.lenshub.service;

import com.lenshub.dto.CreateRentalRequest;
import com.lenshub.exception.ApiException;
import com.lenshub.model.Device;
import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import com.lenshub.repository.DeviceRepository;
import com.lenshub.repository.RentalRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class RentalService {
  public static final int MAX_RENTAL_DAYS = 14;
  private static final List<RentalStatus> ACTIVE_STATUSES = List.of(RentalStatus.RESERVED, RentalStatus.PICKED_UP);

  private final RentalRepository rentalRepository;
  private final DeviceRepository deviceRepository;
  private final String configuredToday;

  public RentalService(
      RentalRepository rentalRepository,
      DeviceRepository deviceRepository,
      @Value("${lenshub.today:2026-12-21}") String configuredToday) {
    this.rentalRepository = rentalRepository;
    this.deviceRepository = deviceRepository;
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

  public List<Rental> listRentals(String statusFilter, String dateFilter) {
    RentalStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = RentalStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    List<Rental> rentals = rentalRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final RentalStatus targetStatus = status;
      rentals = rentals.stream().filter(r -> r.getStatus() == targetStatus).toList();
    }
    if (dateFilter != null && !dateFilter.isEmpty()) {
      final LocalDate targetDate = LocalDate.parse(dateFilter);
      rentals = rentals.stream()
          .filter(r -> !r.getStartDate().isAfter(targetDate) && r.getEndDate().isAfter(targetDate))
          .toList();
    }
    return rentals;
  }

  private boolean hasConflict(Long deviceId, LocalDate start, LocalDate end) {
    return rentalRepository.findByDeviceIdAndStatusIn(deviceId, ACTIVE_STATUSES).stream()
        .anyMatch(other -> periodsOverlap(start, end, other.getStartDate(), other.getEndDate()));
  }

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
    if (hasConflict(device.getId(), startDate, endDate)) {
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
}
