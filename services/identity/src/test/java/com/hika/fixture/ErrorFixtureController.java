package com.hika.fixture;

import com.hika.platform.core.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/__test/errors")
public class ErrorFixtureController {
  public record Input(@NotBlank String name) {}

  @PostMapping("/validate")
  public Input validate(@Valid @RequestBody Input input) {
    return input;
  }

  @GetMapping("/domain")
  public void domain() {
    throw new ApiException(409, "VERSION_CONFLICT", "The resource version changed.");
  }

  @GetMapping("/dependency")
  public void dependency() {
    throw new ApiException(503, "PROVIDER_FAILURE", "synthetic-secret-provider-payload");
  }

  @GetMapping("/unexpected")
  public void unexpected() {
    throw new IllegalStateException("synthetic-secret-provider-payload");
  }
}
