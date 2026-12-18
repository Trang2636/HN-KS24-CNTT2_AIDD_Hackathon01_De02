package com.lenshub.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(
    name = "extension_logs",
    indexes = {
      @Index(name = "idx_extension_logs_rental_id", columnList = "rental_id")
    })
public class ExtensionLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "rental_id", nullable = false)
  private Long rentalId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(
      name = "rental_id",
      nullable = false,
      insertable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "fk_extension_logs_rental"))
  @JsonIgnore
  private Rental rental;

  @Column(name = "old_end_date", nullable = false)
  private LocalDate oldEndDate;

  @Column(name = "new_end_date", nullable = false)
  private LocalDate newEndDate;

  @Column(name = "added_days", nullable = false)
  private int addedDays;

  @Column(nullable = false)
  private int fee;

  @Column(name = "created_at", nullable = false)
  private LocalDate createdAt;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getRentalId() { return rentalId; }
  public void setRentalId(Long rentalId) { this.rentalId = rentalId; }

  public Rental getRental() { return rental; }
  public void setRental(Rental rental) { this.rental = rental; }

  public LocalDate getOldEndDate() { return oldEndDate; }
  public void setOldEndDate(LocalDate oldEndDate) { this.oldEndDate = oldEndDate; }

  public LocalDate getNewEndDate() { return newEndDate; }
  public void setNewEndDate(LocalDate newEndDate) { this.newEndDate = newEndDate; }

  public int getAddedDays() { return addedDays; }
  public void setAddedDays(int addedDays) { this.addedDays = addedDays; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDate createdAt) { this.createdAt = createdAt; }
}
