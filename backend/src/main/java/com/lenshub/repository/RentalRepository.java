package com.lenshub.repository;

import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalRepository extends JpaRepository<Rental, Long> {
  List<Rental> findAllByOrderByIdAsc();

  List<Rental> findByDeviceIdAndStatusIn(Long deviceId, List<RentalStatus> statuses);
}
