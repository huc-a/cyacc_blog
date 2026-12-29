package cn.caiya.common;

import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.*;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Only successful public reads opt in. Spring Security protects the other responses. */
@RestControllerAdvice
public class PublicCachePolicy implements ResponseBodyAdvice<Object> {
  @Override
  public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
    return true;
  }

  @Override
  public Object beforeBodyWrite(
      Object body,
      MethodParameter method,
      MediaType mediaType,
      Class<? extends HttpMessageConverter<?>> converter,
      ServerHttpRequest request,
      ServerHttpResponse response) {
    if ((request.getMethod() == HttpMethod.GET || request.getMethod() == HttpMethod.HEAD)
        && request.getURI().getPath().startsWith("/api/public/")
        && response instanceof ServletServerHttpResponse servlet
        && servlet.getServletResponse().getStatus() == 200
        && !response.getHeaders().containsHeader(HttpHeaders.CACHE_CONTROL)) {
      response.getHeaders().setCacheControl("public, max-age=60, stale-while-revalidate=300");
    }
    return body;
  }
}
