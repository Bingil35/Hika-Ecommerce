package com.hika.platform.servlet;

import com.hika.platform.core.ApiException;
import com.hika.platform.core.ErrorDetail;
import com.hika.platform.core.ErrorResponse;
import com.hika.platform.core.HttpErrors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.SocketTimeoutException;
import java.util.List;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public final class ServletErrorAdvice {
  private final ServletErrors errors;

  public ServletErrorAdvice(ServletErrors errors) {
    this.errors = errors;
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handle(Exception exception, HttpServletRequest request) {
    String id = errors.correlation(request);
    int status;
    ErrorResponse body;
    HttpHeaders headers = new HttpHeaders();
    if (exception instanceof ApiException api) {
      status = api.status();
      body = HttpErrors.response(api, id);
    } else if (exception instanceof MethodArgumentNotValidException invalid) {
      status = 422;
      List<ErrorDetail> details =
          invalid.getBindingResult().getFieldErrors().stream()
              .map(error -> new ErrorDetail(error.getField(), "INVALID_VALUE"))
              .distinct()
              .limit(50)
              .toList();
      body = HttpErrors.response(status, id, details);
    } else if (exception instanceof ConstraintViolationException) {
      status = 422;
      body = HttpErrors.response(status, id);
    } else {
      if (exception instanceof HttpMessageNotReadableException
          || exception instanceof MethodArgumentTypeMismatchException) {
        status = 400;
      } else if (exception instanceof AccessDeniedException) {
        status = 403;
      } else if (exception instanceof AuthenticationException) {
        status = 401;
      } else if (exception instanceof ResourceAccessException) {
        status = hasTimeout(exception) ? 504 : 503;
      } else if (exception instanceof ErrorResponseException web) {
        status = web.getStatusCode().value();
        headers.putAll(web.getHeaders());
      } else if (exception
          instanceof org.springframework.web.servlet.resource.NoResourceFoundException) {
        status = 404;
      } else if (exception
          instanceof org.springframework.web.HttpRequestMethodNotSupportedException method) {
        status = 405;
        headers.setAllow(
            method.getSupportedHttpMethods() == null
                ? java.util.Set.of()
                : method.getSupportedHttpMethods());
      } else if (exception
          instanceof org.springframework.web.bind.MissingServletRequestParameterException) {
        status = 400;
      } else if (exception instanceof org.springframework.web.HttpMediaTypeNotSupportedException) {
        status = 415;
      } else {
        status = 500;
      }
      body = HttpErrors.response(status, id);
    }
    headers.set(com.hika.platform.core.CorrelationIds.HEADER, id);
    return new ResponseEntity<>(
        body, headers, org.springframework.http.HttpStatusCode.valueOf(status));
  }

  private static boolean hasTimeout(Throwable exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof SocketTimeoutException
          || cause instanceof java.net.http.HttpTimeoutException) {
        return true;
      }
    }
    return false;
  }
}
