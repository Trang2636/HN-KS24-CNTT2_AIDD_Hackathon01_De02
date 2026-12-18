package com.lenshub.repository;

import com.lenshub.model.ExtensionLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExtensionLogRepository extends JpaRepository<ExtensionLog, Long> {
  List<ExtensionLog> findByRentalIdOrderByIdAsc(Long rentalId);
}
