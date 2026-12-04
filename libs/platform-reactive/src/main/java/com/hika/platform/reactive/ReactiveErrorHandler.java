package com.hika.platform.reactive;

import com.hika.platform.core.ApiException;
import com.hika.platform.core.ErrorDetail;
import com.hika.platform.core.HttpErrors;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeoutException;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

public final class ReactiveErrorHandler implements WebExceptionHandler, Ordered {
  private final ReactiveErrors errors;

  public ReactiveErrorHandler(ReactiveErrors errors) {
    this.errors = errors;
  }

  @Override
  public int getOrder() {
    return -2;
  }

  @Override
  public Mono<Void> handle(ServerWebExchange exchange, Throwable exception) {
    if (exchange.getResponse().isCommitted()) {
      return Mono.error(exception);
    }
    String id = errors.correlation(exchange);
    if (exception instanceof ApiException api) {
      return errors.write(exchange, api.status(), HttpErrors.response(api, id));
    }
    if (exception instanceof WebExchangeBindException invalid) {
      var details =
          invalid.getFieldErrors().stream()
              .map(error -> new ErrorDetail(error.getField(), "INVALID_VALUE"))
              .distinct()
              .limit(50)
              .toList();
      return errors.write(exchange, 422, HttpErrors.response(422, id, details));
    }
    return errors.write(exchange, status(exception));
  }

  private static int status(Throwable exception) {
    if (exception instanceof AccessDeniedException) {
      return 403;
    }
    if (exception instanceof AuthenticationException) {
      return 401;
    }
    if (exception instanceof jakarta.validation.ConstraintViolationException) {
      return 422;
    }
    if (exception instanceof ResponseStatusException response) {
      return response.getStatusCode().value();
    }
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof TimeoutException
          || cause instanceof SocketTimeoutException
          || cause instanceof java.net.http.HttpTimeoutException
          || cause instanceof io.netty.handler.timeout.TimeoutException
          || cause instanceof io.netty.channel.ConnectTimeoutException) {
        return 504;
      }
      if (cause instanceof ConnectException) {
        return 503;
      }
    }
    return HttpStatus.INTERNAL_SERVER_ERROR.value();
  }
}
