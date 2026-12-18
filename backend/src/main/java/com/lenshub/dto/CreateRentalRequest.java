package com.lenshub.dto;

public class CreateRentalRequest {
  private Long deviceId;
  private String customerName;
  private String startDate;
  private String endDate;

  public Long getDeviceId() { return deviceId; }
  public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }

  public String getCustomerName() { return customerName; }
  public void setCustomerName(String customerName) { this.customerName = customerName; }

  public String getStartDate() { return startDate; }
  public void setStartDate(String startDate) { this.startDate = startDate; }

  public String getEndDate() { return endDate; }
  public void setEndDate(String endDate) { this.endDate = endDate; }
}
