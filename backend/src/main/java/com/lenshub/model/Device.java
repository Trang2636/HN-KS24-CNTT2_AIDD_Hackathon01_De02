package com.lenshub.model;

import jakarta.persistence.*;

@Entity
@Table(name = "devices")
public class Device {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private DeviceCategory category;

  @Column(name = "daily_rate", nullable = false)
  private int dailyRate;

  @Column(nullable = false)
  private int deposit;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public String getName() { return name; }
  public void setName(String name) { this.name = name; }

  public DeviceCategory getCategory() { return category; }
  public void setCategory(DeviceCategory category) { this.category = category; }

  public int getDailyRate() { return dailyRate; }
  public void setDailyRate(int dailyRate) { this.dailyRate = dailyRate; }

  public int getDeposit() { return deposit; }
  public void setDeposit(int deposit) { this.deposit = deposit; }
}
