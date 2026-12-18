package com.lenshub.controller;

import com.lenshub.service.RentalService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {
  private final RentalService rentalService;

  public HealthController(RentalService rentalService) {
    this.rentalService = rentalService;
  }

  @GetMapping("/health")
  public Map<String, Object> health() {
    return Map.of("ok", true, "today", rentalService.getToday().toString());
  }
}
