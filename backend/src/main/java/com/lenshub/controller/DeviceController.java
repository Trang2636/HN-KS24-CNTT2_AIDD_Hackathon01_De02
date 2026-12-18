package com.lenshub.controller;

import com.lenshub.model.Device;
import com.lenshub.service.RentalService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/devices")
public class DeviceController {
  private final RentalService rentalService;

  public DeviceController(RentalService rentalService) {
    this.rentalService = rentalService;
  }

  @GetMapping
  public Map<String, List<Device>> listDevices() {
    return Map.of("devices", rentalService.listDevices());
  }
}
