package com.lenshub.repository;

import com.lenshub.model.Device;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceRepository extends JpaRepository<Device, Long> {
  List<Device> findAllByOrderByIdAsc();
}
