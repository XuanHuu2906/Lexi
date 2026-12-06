package com.lexi.common.error;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.lexi.review.service.FlashcardBadRequestException;
import com.lexi.security.auth.ConcurrentRefreshException;
import com.lexi.security.auth.EmailAlreadyRegisteredException;
import com.lexi.security.auth.InvalidCredentialsException;
import com.lexi.security.auth.InvalidRefreshTokenException;
import com.lexi.security.auth.LoginForbiddenException;
import org.springframework.security.access.AccessDeniedException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import com.lexi.words.service.WordAlreadyExistsException;
import com.lexi.review.service.ReviewIdempotencyException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private final Clock clock;

  public GlobalExceptionHandler(Clock clock) {
    this.clock = clock;
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiErrorResponse> handleAccessDenied(
      AccessDeniedException exception,
      HttpServletRequest request) {

    ApiErrorResponse response = new ApiErrorResponse(
        false,
        HttpStatus.FORBIDDEN.value(),
        "Access denied",
        HttpStatus.FORBIDDEN.getReasonPhrase(),
        request.getRequestURI(),
        Instant.now(clock));

    return ResponseEntity
        .status(HttpStatus.FORBIDDEN)
        .body(response);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiErrorResponse> handleValidation(
      MethodArgumentNotValidException exception,
      HttpServletRequest request) {

    List<String> messages = exception
        .getBindingResult()
        .getFieldErrors()
        .stream()
        .map(error -> error.getDefaultMessage())
        .toList();

    ApiErrorResponse response = new ApiErrorResponse(
        false,
        HttpStatus.BAD_REQUEST.value(),
        messages,
        HttpStatus.BAD_REQUEST.getReasonPhrase(),
        request.getRequestURI(),
        Instant.now(clock));

    return ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(response);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiErrorResponse> handleUnreadableMessage(
      HttpMessageNotReadableException exception,
      HttpServletRequest request) {

    ApiErrorResponse response = new ApiErrorResponse(
        false,
        HttpStatus.BAD_REQUEST.value(),
        "Malformed JSON request",
        HttpStatus.BAD_REQUEST.getReasonPhrase(),
        request.getRequestURI(),
        Instant.now(clock));

    return ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(response);
  }

  @ExceptionHandler(BadRequestException.class)
  public ResponseEntity<ApiErrorResponse> handleBadRequest(
      BadRequestException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.BAD_REQUEST)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.BAD_REQUEST.value(),
            exception.getMessage(),
            HttpStatus.BAD_REQUEST.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(ConflictException.class)
  public ResponseEntity<ApiErrorResponse> handleConflict(
      ConflictException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.CONFLICT)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.CONFLICT.value(),
            exception.getMessage(),
            HttpStatus.CONFLICT.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(UnprocessableEntityException.class)
  public ResponseEntity<ApiErrorResponse> handleUnprocessableEntity(
      UnprocessableEntityException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.UNPROCESSABLE_CONTENT)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.UNPROCESSABLE_CONTENT.value(),
            exception.getMessage(),
            HttpStatus.UNPROCESSABLE_CONTENT.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(ServiceUnavailableException.class)
  public ResponseEntity<ApiErrorResponse> handleServiceUnavailable(
      ServiceUnavailableException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.SERVICE_UNAVAILABLE.value(),
            exception.getMessage(),
            HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiErrorResponse> handleMaxUploadSize(
      org.springframework.web.multipart.MaxUploadSizeExceededException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.CONTENT_TOO_LARGE)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.CONTENT_TOO_LARGE.value(),
            "Uploaded file exceeds maximum allowed size (5 MiB)",
            HttpStatus.CONTENT_TOO_LARGE.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiErrorResponse> handleNotFound(
      ResourceNotFoundException exception,
      HttpServletRequest request) {

    ApiErrorResponse response = new ApiErrorResponse(
        false,
        HttpStatus.NOT_FOUND.value(),
        exception.getMessage(),
        HttpStatus.NOT_FOUND.getReasonPhrase(),
        request.getRequestURI(),
        Instant.now(clock));

    return ResponseEntity
        .status(HttpStatus.NOT_FOUND)
        .body(response);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
      Exception exception,
      HttpServletRequest request) {

    ApiErrorResponse response = new ApiErrorResponse(
        false,
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        "Internal server error",
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
        request.getRequestURI(),
        Instant.now(clock));

    return ResponseEntity
        .status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(response);
  }

  @ExceptionHandler(EmailAlreadyRegisteredException.class)
  public ResponseEntity<ApiErrorResponse> handleDuplicateEmail(
      EmailAlreadyRegisteredException exception,
      HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ApiErrorResponse(
            false,
            409,
            exception.getMessage(),
            "Conflict",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(InvalidCredentialsException.class)
  public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(
      InvalidCredentialsException exception,
      HttpServletRequest request) {

    return ResponseEntity
        .status(HttpStatus.UNAUTHORIZED)
        .body(new ApiErrorResponse(
            false,
            401,
            exception.getMessage(),
            "Unauthorized",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(LoginForbiddenException.class)
  public ResponseEntity<ApiErrorResponse> handleLoginForbidden(
      LoginForbiddenException exception,
      HttpServletRequest request) {

    return ResponseEntity
        .status(HttpStatus.FORBIDDEN)
        .body(new ApiErrorResponse(
            false,
            403,
            exception.getMessage(),
            "Forbidden",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(InvalidRefreshTokenException.class)
  public ResponseEntity<ApiErrorResponse> handleInvalidRefresh(
      InvalidRefreshTokenException ex,
      HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(new ApiErrorResponse(
            false,
            401,
            ex.getMessage(),
            "Unauthorized",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(ConcurrentRefreshException.class)
  public ResponseEntity<ApiErrorResponse> handleConcurrentRefresh(
      ConcurrentRefreshException ex,
      HttpServletRequest request) {

    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(new ApiErrorResponse(
            false,
            409,
            ex.getMessage(),
            "Conflict",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(WordAlreadyExistsException.class)
  public ResponseEntity<ApiErrorResponse> handleWordAlreadyExists(
      WordAlreadyExistsException exception,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.CONFLICT)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.CONFLICT.value(),
            exception.getMessage(),
            HttpStatus.CONFLICT.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(FlashcardBadRequestException.class)
  public ResponseEntity<ApiErrorResponse> handleFlashcardBadRequest(
      FlashcardBadRequestException exception,
      HttpServletRequest request) {
    return ResponseEntity.badRequest().body(
        new ApiErrorResponse(
            false,
            400,
            exception.getMessage(),
            "Bad Request",
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(ReviewIdempotencyException.class)
  public ResponseEntity<ApiErrorResponse> handleReviewIdempotency(
      ReviewIdempotencyException exception,
      HttpServletRequest request) {
    HttpStatus status = exception.getStatus();

    return ResponseEntity.status(status).body(
        new ApiErrorResponse(
            false,
            status.value(),
            exception.getMessage(),
            status.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(com.lexi.ai.error.AiRateLimitException.class)
  public ResponseEntity<ApiErrorResponse> handleAiRateLimit(
      com.lexi.ai.error.AiRateLimitException ex,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.TOO_MANY_REQUESTS)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.TOO_MANY_REQUESTS.value(),
            ex.getMessage(),
            HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(com.lexi.ai.error.AiConfigurationException.class)
  public ResponseEntity<ApiErrorResponse> handleAiConfiguration(
      com.lexi.ai.error.AiConfigurationException ex,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.SERVICE_UNAVAILABLE.value(),
            ex.getMessage(),
            HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(com.lexi.ai.error.AiTimeoutException.class)
  public ResponseEntity<ApiErrorResponse> handleAiTimeout(
      com.lexi.ai.error.AiTimeoutException ex,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.GATEWAY_TIMEOUT)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.GATEWAY_TIMEOUT.value(),
            ex.getMessage(),
            HttpStatus.GATEWAY_TIMEOUT.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(com.lexi.ai.error.AiMalformedResponseException.class)
  public ResponseEntity<ApiErrorResponse> handleAiMalformedResponse(
      com.lexi.ai.error.AiMalformedResponseException ex,
      HttpServletRequest request) {
    return ResponseEntity
        .status(HttpStatus.BAD_GATEWAY)
        .body(new ApiErrorResponse(
            false,
            HttpStatus.BAD_GATEWAY.value(),
            ex.getMessage(),
            HttpStatus.BAD_GATEWAY.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }

  @ExceptionHandler(com.lexi.ai.error.AiProviderException.class)
  public ResponseEntity<ApiErrorResponse> handleAiProviderError(
      com.lexi.ai.error.AiProviderException ex,
      HttpServletRequest request) {
    HttpStatus status = HttpStatus.resolve(ex.getStatusCode());
    if (status == null) {
      status = HttpStatus.BAD_GATEWAY;
    }
    return ResponseEntity
        .status(status)
        .body(new ApiErrorResponse(
            false,
            status.value(),
            ex.getMessage(),
            status.getReasonPhrase(),
            request.getRequestURI(),
            Instant.now(clock)));
  }
}