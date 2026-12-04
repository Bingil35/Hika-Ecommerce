package com.hika.platform.core;

import java.util.List;

public final class HttpErrors {
  private HttpErrors() {}

  public static ErrorResponse response(int status, String correlationId) {
    return response(status, correlationId, List.of());
  }

  public static ErrorResponse response(
      int status, String correlationId, List<ErrorDetail> details) {
    String code =
        switch (status) {
          case 400 -> "BAD_REQUEST";
          case 401 -> "UNAUTHENTICATED";
          case 403 -> "FORBIDDEN";
          case 404 -> "NOT_FOUND";
          case 405 -> "METHOD_NOT_ALLOWED";
          case 409 -> "CONFLICT";
          case 415 -> "UNSUPPORTED_MEDIA_TYPE";
          case 422 -> "VALIDATION_FAILED";
          case 429 -> "RATE_LIMITED";
          case 503 -> "DEPENDENCY_UNAVAILABLE";
          case 504 -> "DEPENDENCY_TIMEOUT";
          default -> status >= 500 ? "INTERNAL_ERROR" : "REQUEST_REJECTED";
        };
    String message =
        switch (status) {
          case 400 -> "The request is malformed.";
          case 401 -> "Authentication is required.";
          case 403 -> "Access is denied.";
          case 404 -> "The resource was not found.";
          case 405 -> "The HTTP method is not allowed.";
          case 409 -> "The request conflicts with the resource state.";
          case 415 -> "The media type is not supported.";
          case 422 -> "The request failed validation.";
          case 429 -> "Too many requests.";
          case 503 -> "A dependency is unavailable.";
          case 504 -> "A dependency timed out.";
          default -> status >= 500 ? "An unexpected error occurred." : "The request was rejected.";
        };
    return new ErrorResponse(code, message, details, correlationId);
  }

  public static ErrorResponse response(ApiException exception, String correlationId) {
    if (exception.status() >= 500) {
      return response(exception.status(), correlationId);
    }
    return new ErrorResponse(exception.code(), exception.getMessage(), List.of(), correlationId);
  }
}
