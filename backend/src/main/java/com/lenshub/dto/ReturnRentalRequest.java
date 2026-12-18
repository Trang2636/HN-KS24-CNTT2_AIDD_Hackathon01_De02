package com.lenshub.dto;

import com.fasterxml.jackson.databind.JsonNode;

public class ReturnRentalRequest {
  private JsonNode damageFee;

  public JsonNode getDamageFee() {
    return damageFee;
  }

  public void setDamageFee(JsonNode damageFee) {
    this.damageFee = damageFee;
  }
}
