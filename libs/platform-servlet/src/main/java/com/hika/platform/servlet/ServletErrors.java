package com.hika.platform.servlet;

import com.hika.platform.core.CorrelationIds;
import com.hika.platform.core.ErrorResponse;
import com.hika.platform.core.HttpErrors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

public final class ServletErrors {
  private final JsonMapper mapper;

  public ServletErrors(JsonMapper mapper) {
    this.mapper = mapper;
  }

  public String correlation(HttpServletRequest request) {
    Object value = request.getAttribute(CorrelationIds.ATTRIBUTE);
    if (value instanceof String text && CorrelationIds.isValid(text)) {
      return text;
    }
    String id = CorrelationIds.resolve(List.of());
    request.setAttribute(CorrelationIds.ATTRIBUTE, id);
    return id;
  }

  public void write(HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException {
    if (response.isCommitted()) {
      return;
    }
    String id = correlation(request);
    ErrorResponse body = HttpErrors.response(status, id);
    response.setStatus(status);
    response.setHeader(CorrelationIds.HEADER, id);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.getOutputStream().write(mapper.writeValueAsBytes(body));
  }
}
