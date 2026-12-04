package com.hika.platform.core;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record ErrorResponse(
    String code,
    String message,
    List<ErrorDetail> details,
    @JsonProperty("correlation_id") String correlationId) {
  public ErrorResponse {
    details = List.copyOf(details);
  }
}
