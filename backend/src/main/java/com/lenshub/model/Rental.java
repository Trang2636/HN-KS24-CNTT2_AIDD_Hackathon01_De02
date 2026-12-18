package com.lenshub.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "rentals")
public class Rental {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "device_id", nullable = false)
  private Device device;

  @Column(name = "customer_name", nullable = false, length = 100)
  private String customerName;

  @Column(name = "start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "end_date", nullable = false)
  private LocalDate endDate;

  @Column(name = "rental_fee", nullable = false)
  private int rentalFee;

  @Column(nullable = false)
  private int deposit;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private RentalStatus status = RentalStatus.RESERVED;

  @Column(name = "extension_count", nullable = false)
  private int extensionCount = 0;

  @Column(name = "extension_fee", nullable = false)
  private int extensionFee = 0;

  @Column(name = "late_fee", nullable = false)
  private int lateFee = 0;

  @Column(name = "damage_fee", nullable = false)
  private int damageFee = 0;

  @Column(name = "refund_amount", nullable = false)
  private int refundAmount = 0;

  @Column(name = "extra_charge", nullable = false)
  private int extraCharge = 0;

  @Column(name = "returned_date")
  private LocalDate returnedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Device getDevice() { return device; }
  public void setDevice(Device device) { this.device = device; }

  public String getCustomerName() { return customerName; }
  public void setCustomerName(String customerName) { this.customerName = customerName; }

  public LocalDate getStartDate() { return startDate; }
  public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

  public LocalDate getEndDate() { return endDate; }
  public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

  public int getRentalFee() { return rentalFee; }
  public void setRentalFee(int rentalFee) { this.rentalFee = rentalFee; }

  public int getDeposit() { return deposit; }
  public void setDeposit(int deposit) { this.deposit = deposit; }

  public RentalStatus getStatus() { return status; }
  public void setStatus(RentalStatus status) { this.status = status; }

  public int getExtensionCount() { return extensionCount; }
  public void setExtensionCount(int extensionCount) { this.extensionCount = extensionCount; }

  public int getExtensionFee() { return extensionFee; }
  public void setExtensionFee(int extensionFee) { this.extensionFee = extensionFee; }

  public int getLateFee() { return lateFee; }
  public void setLateFee(int lateFee) { this.lateFee = lateFee; }

  public int getDamageFee() { return damageFee; }
  public void setDamageFee(int damageFee) { this.damageFee = damageFee; }

  public int getRefundAmount() { return refundAmount; }
  public void setRefundAmount(int refundAmount) { this.refundAmount = refundAmount; }

  public int getExtraCharge() { return extraCharge; }
  public void setExtraCharge(int extraCharge) { this.extraCharge = extraCharge; }

  public LocalDate getReturnedDate() { return returnedDate; }
  public void setReturnedDate(LocalDate returnedDate) { this.returnedDate = returnedDate; }
}
