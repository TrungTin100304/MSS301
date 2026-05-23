# Exception Handling Patterns

> **Scope**: Spring Boot 3.x + Java 21 + JWT stateless auth + Spring Data JPA + Lombok.
> **Audience**: AI agents (kn-implement) và developers khi viết Controller/Service/Security layer.

---

## 1. Mục tiêu & Nguyên tắc

Mục tiêu của exception handling layer:

1. **Response format nhất quán** — mọi lỗi trả về cùng một JSON schema (`ErrorResponse`).
2. **Error code traceable** — mỗi loại lỗi có code cố định, client + log có thể trace.
3. **HTTP status đúng semantic** — không trả 200 cho lỗi, không trả 500 cho lỗi nghiệp vụ.
4. **Không leak sensitive info** — stack trace, SQL, internal message không lộ ra client.
5. **Log đủ để debug** — server log đầy đủ context, log level đúng (WARN cho 4xx, ERROR cho 5xx).

**5 nguyên tắc bất di bất dịch**:

| # | Nguyên tắc | Lý do |
|---|---|---|
| 1 | Chỉ dùng **unchecked exceptions** (`RuntimeException`) | Tránh `throws` lan tỏa, không hợp với Spring transactional |
| 2 | Mọi custom exception **phải extend `BaseException`** | Để `GlobalExceptionHandler` xử lý đồng nhất |
| 3 | **Không bao giờ** dùng `try-catch` để nuốt exception | Lỗi phải nổi lên handler hoặc được rethrow có ý nghĩa |
| 4 | **Không** dùng exception cho control flow | Exception đắt và làm code khó đọc |
| 5 | **Service layer throw**, **Controller không catch** | Controller chỉ orchestrate, handler lo response |

---

## 2. Exception Hierarchy

```
RuntimeException
└── BaseException (abstract)
    ├── ResourceNotFoundException      → 404
    ├── DuplicateResourceException     → 409
    ├── BusinessRuleViolationException → 422
    ├── ValidationException            → 400
    ├── UnauthorizedException          → 401
    ├── ForbiddenException             → 403
    └── ExternalServiceException       → 502
```

### 2.1 `BaseException`

```java
package com.example.app.common.exception;

import lombok.Getter;

@Getter
public abstract class BaseException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object[] args;

    protected BaseException(ErrorCode errorCode, Object... args) {
        super(formatMessage(errorCode.getDefaultMessage(), args));
        this.errorCode = errorCode;
        this.args = args;
    }

    protected BaseException(ErrorCode errorCode, Throwable cause, Object... args) {
        super(formatMessage(errorCode.getDefaultMessage(), args), cause);
        this.errorCode = errorCode;
        this.args = args;
    }

    private static String formatMessage(String template, Object... args) {
        return (args == null || args.length == 0)
                ? template
                : String.format(template, args);
    }
}
```

### 2.2 Concrete exceptions

```java
public class ResourceNotFoundException extends BaseException {
    public ResourceNotFoundException(String resource, Object id) {
        super(ErrorCode.RESOURCE_NOT_FOUND, resource, id);
    }
}

public class DuplicateResourceException extends BaseException {
    public DuplicateResourceException(String resource, String field, Object value) {
        super(ErrorCode.DUPLICATE_RESOURCE, resource, field, value);
    }
}

public class BusinessRuleViolationException extends BaseException {
    public BusinessRuleViolationException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }
}

public class UnauthorizedException extends BaseException {
    public UnauthorizedException(ErrorCode errorCode) {
        super(errorCode);
    }
}

public class ForbiddenException extends BaseException {
    public ForbiddenException(ErrorCode errorCode) {
        super(errorCode);
    }
}

public class ExternalServiceException extends BaseException {
    public ExternalServiceException(String service, Throwable cause) {
        super(ErrorCode.EXTERNAL_SERVICE_ERROR, cause, service);
    }
}
```

**Quy tắc đặt tên**:
- Hậu tố `Exception` (không phải `Error`, `Failure`).
- Tên mô tả **nguyên nhân**, không phải hành động (vd `DuplicateResourceException`, không phải `CannotCreateUserException`).
- Mỗi exception class phục vụ **một category** lỗi, không tạo class quá specific (vd không cần `UserNotFoundException`, dùng `ResourceNotFoundException("User", id)`).

---

## 3. ErrorCode Enum

Tập trung toàn bộ error code vào **một enum duy nhất**, kèm message template và HTTP status mặc định.

```java
package com.example.app.common.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // ===== 400 Bad Request =====
    VALIDATION_FAILED       ("ERR_4000", "Validation failed",                          HttpStatus.BAD_REQUEST),
    MALFORMED_JSON          ("ERR_4001", "Malformed JSON request",                     HttpStatus.BAD_REQUEST),
    INVALID_PARAMETER       ("ERR_4002", "Invalid parameter: %s",                      HttpStatus.BAD_REQUEST),

    // ===== 401 Unauthorized =====
    INVALID_CREDENTIALS     ("ERR_4010", "Invalid credentials",                        HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED           ("ERR_4011", "Token expired",                              HttpStatus.UNAUTHORIZED),
    TOKEN_INVALID           ("ERR_4012", "Token invalid",                              HttpStatus.UNAUTHORIZED),
    TOKEN_MISSING           ("ERR_4013", "Authentication token missing",               HttpStatus.UNAUTHORIZED),

    // ===== 403 Forbidden =====
    INSUFFICIENT_PERMISSION ("ERR_4030", "Insufficient permission",                    HttpStatus.FORBIDDEN),
    ACCOUNT_DISABLED        ("ERR_4031", "Account is disabled",                        HttpStatus.FORBIDDEN),

    // ===== 404 Not Found =====
    RESOURCE_NOT_FOUND      ("ERR_4040", "%s with id %s not found",                    HttpStatus.NOT_FOUND),
    ENDPOINT_NOT_FOUND      ("ERR_4041", "Endpoint not found",                         HttpStatus.NOT_FOUND),

    // ===== 405 / 415 =====
    METHOD_NOT_ALLOWED      ("ERR_4050", "HTTP method not allowed",                    HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE  ("ERR_4150", "Unsupported media type",                     HttpStatus.UNSUPPORTED_MEDIA_TYPE),

    // ===== 409 Conflict =====
    DUPLICATE_RESOURCE      ("ERR_4090", "%s with %s '%s' already exists",             HttpStatus.CONFLICT),
    OPTIMISTIC_LOCK         ("ERR_4091", "Resource was modified by another transaction", HttpStatus.CONFLICT),

    // ===== 422 Unprocessable Entity (business rules) =====
    BUSINESS_RULE_VIOLATION ("ERR_4220", "Business rule violated: %s",                 HttpStatus.UNPROCESSABLE_ENTITY),
    INSUFFICIENT_BALANCE    ("ERR_4221", "Insufficient balance",                       HttpStatus.UNPROCESSABLE_ENTITY),
    INVALID_STATE_TRANSITION("ERR_4222", "Cannot transition from %s to %s",            HttpStatus.UNPROCESSABLE_ENTITY),

    // ===== 429 =====
    RATE_LIMIT_EXCEEDED     ("ERR_4290", "Rate limit exceeded",                        HttpStatus.TOO_MANY_REQUESTS),

    // ===== 500 Internal Server Error =====
    INTERNAL_ERROR          ("ERR_5000", "Internal server error",                      HttpStatus.INTERNAL_SERVER_ERROR),
    DATABASE_ERROR          ("ERR_5001", "Database error",                             HttpStatus.INTERNAL_SERVER_ERROR),

    // ===== 502 / 503 =====
    EXTERNAL_SERVICE_ERROR  ("ERR_5020", "External service '%s' failed",               HttpStatus.BAD_GATEWAY),
    SERVICE_UNAVAILABLE     ("ERR_5030", "Service temporarily unavailable",            HttpStatus.SERVICE_UNAVAILABLE);

    private final String code;
    private final String defaultMessage;
    private final HttpStatus httpStatus;
}
```

**Quy ước code format**: `ERR_<HTTP_STATUS><SEQ>` — 3 chữ số HTTP + 1 chữ số sequence. Ví dụ `ERR_4011` = HTTP 401 lỗi thứ 1 (token expired).

**Quy ước message**: template với placeholder `%s` để inject args qua `String.format`. Không bao giờ concat string trực tiếp với user input.

---

## 4. ErrorResponse — Response Format

Mọi lỗi trả về client đều dùng format này (DTO immutable, có OpenAPI annotation):

```java
package com.example.app.common.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Standard error response")
public record ErrorResponse(
        @Schema(example = "ERR_4040")           String code,
        @Schema(example = "User with id 42 not found") String message,
        @Schema(example = "/api/v1/users/42")   String path,
        @Schema(example = "2026-05-19T14:30:00Z") Instant timestamp,
        @Schema(example = "a1b2c3d4-...")        String traceId,
        List<FieldError> errors
) {
    @Builder
    public record FieldError(
            @Schema(example = "email")          String field,
            @Schema(example = "must be valid email") String message,
            @Schema(example = "invalid-mail")   Object rejectedValue
    ) {}
}
```

**Ví dụ JSON output**:

```json
{
  "code": "ERR_4000",
  "message": "Validation failed",
  "path": "/api/v1/users",
  "timestamp": "2026-05-19T14:30:00Z",
  "traceId": "a1b2c3d4-e5f6-7890-abcd-ef1234567890",
  "errors": [
    { "field": "email", "message": "must be valid email", "rejectedValue": "not-an-email" },
    { "field": "age", "message": "must be greater than 0", "rejectedValue": -5 }
  ]
}
```

**Field `errors` chỉ xuất hiện** khi có validation lỗi nhiều field — nhờ `@JsonInclude(NON_NULL)`.

---

## 5. GlobalExceptionHandler

Một file duy nhất, đặt tại `com.example.app.common.exception.GlobalExceptionHandler`. Bắt **tất cả** exception, không để Spring fallback về default error page.

```java
package com.example.app.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.time.Instant;
import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ============================================================
    // 1. Custom business exceptions
    // ============================================================
    @ExceptionHandler(BaseException.class)
    public ResponseEntity<ErrorResponse> handleBase(BaseException ex, HttpServletRequest req) {
        ErrorCode ec = ex.getErrorCode();
        logByStatus(ec.getHttpStatus(), ex, req);
        return build(ec.getHttpStatus(), ec.getCode(), ex.getMessage(), req, null);
    }

    // ============================================================
    // 2. Validation — @Valid on @RequestBody
    // ============================================================
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest req) {

        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult()
                .getFieldErrors().stream()
                .map(fe -> ErrorResponse.FieldError.builder()
                        .field(fe.getField())
                        .message(fe.getDefaultMessage())
                        .rejectedValue(fe.getRejectedValue())
                        .build())
                .toList();

        log.warn("Validation failed at {}: {}", req.getRequestURI(), fieldErrors);
        return build(HttpStatus.BAD_REQUEST,
                ErrorCode.VALIDATION_FAILED.getCode(),
                ErrorCode.VALIDATION_FAILED.getDefaultMessage(),
                req, fieldErrors);
    }

    // ============================================================
    // 3. Malformed JSON / missing param / type mismatch
    // ============================================================
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMalformedJson(
            HttpMessageNotReadableException ex, HttpServletRequest req) {
        log.warn("Malformed JSON at {}: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                ErrorCode.MALFORMED_JSON.getCode(),
                ErrorCode.MALFORMED_JSON.getDefaultMessage(), req, null);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest req) {
        log.warn("Missing parameter '{}' at {}", ex.getParameterName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                ErrorCode.INVALID_PARAMETER.getCode(),
                "Missing required parameter: " + ex.getParameterName(), req, null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest req) {
        log.warn("Type mismatch for '{}' at {}", ex.getName(), req.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                ErrorCode.INVALID_PARAMETER.getCode(),
                "Invalid value for parameter: " + ex.getName(), req, null);
    }

    // ============================================================
    // 4. Method & endpoint not found
    // ============================================================
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest req) {
        log.warn("Method {} not allowed at {}", ex.getMethod(), req.getRequestURI());
        return build(HttpStatus.METHOD_NOT_ALLOWED,
                ErrorCode.METHOD_NOT_ALLOWED.getCode(),
                ErrorCode.METHOD_NOT_ALLOWED.getDefaultMessage(), req, null);
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            NoHandlerFoundException ex, HttpServletRequest req) {
        log.warn("Endpoint not found: {} {}", req.getMethod(), req.getRequestURI());
        return build(HttpStatus.NOT_FOUND,
                ErrorCode.ENDPOINT_NOT_FOUND.getCode(),
                ErrorCode.ENDPOINT_NOT_FOUND.getDefaultMessage(), req, null);
    }

    // ============================================================
    // 5. Spring Security — JWT stateless
    // ============================================================
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(
            BadCredentialsException ex, HttpServletRequest req) {
        log.warn("Bad credentials at {}", req.getRequestURI());
        return build(HttpStatus.UNAUTHORIZED,
                ErrorCode.INVALID_CREDENTIALS.getCode(),
                ErrorCode.INVALID_CREDENTIALS.getDefaultMessage(), req, null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuth(
            AuthenticationException ex, HttpServletRequest req) {
        log.warn("Authentication failed at {}: {}", req.getRequestURI(), ex.getMessage());
        return build(HttpStatus.UNAUTHORIZED,
                ErrorCode.TOKEN_INVALID.getCode(),
                ErrorCode.TOKEN_INVALID.getDefaultMessage(), req, null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest req) {
        log.warn("Access denied at {}: user={}", req.getRequestURI(), currentUser());
        return build(HttpStatus.FORBIDDEN,
                ErrorCode.INSUFFICIENT_PERMISSION.getCode(),
                ErrorCode.INSUFFICIENT_PERMISSION.getDefaultMessage(), req, null);
    }

    // ============================================================
    // 6. JPA / Hibernate
    // ============================================================
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(
            DataIntegrityViolationException ex, HttpServletRequest req) {
        // Don't expose SQL details to client
        log.error("Data integrity violation at {}", req.getRequestURI(), ex);
        return build(HttpStatus.CONFLICT,
                ErrorCode.DUPLICATE_RESOURCE.getCode(),
                "Data integrity violation", req, null);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleOptimisticLock(
            OptimisticLockingFailureException ex, HttpServletRequest req) {
        log.warn("Optimistic lock conflict at {}", req.getRequestURI());
        return build(HttpStatus.CONFLICT,
                ErrorCode.OPTIMISTIC_LOCK.getCode(),
                ErrorCode.OPTIMISTIC_LOCK.getDefaultMessage(), req, null);
    }

    // ============================================================
    // 7. Catch-all — last resort
    // ============================================================
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnknown(Exception ex, HttpServletRequest req) {
        log.error("Unhandled exception at {} {}", req.getMethod(), req.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_ERROR.getCode(),
                ErrorCode.INTERNAL_ERROR.getDefaultMessage(), req, null);
    }

    // ============================================================
    // Helpers
    // ============================================================
    private ResponseEntity<ErrorResponse> build(HttpStatus status, String code, String message,
                                                HttpServletRequest req,
                                                List<ErrorResponse.FieldError> fieldErrors) {
        ErrorResponse body = ErrorResponse.builder()
                .code(code)
                .message(message)
                .path(req.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))   // populated by logging filter
                .errors(fieldErrors)
                .build();
        return ResponseEntity.status(status).body(body);
    }

    private void logByStatus(HttpStatus status, Exception ex, HttpServletRequest req) {
        if (status.is5xxServerError()) {
            log.error("[5xx] {} at {} {}", ex.getClass().getSimpleName(),
                    req.getMethod(), req.getRequestURI(), ex);
        } else {
            log.warn("[{}] {} at {} {} — {}", status.value(),
                    ex.getClass().getSimpleName(), req.getMethod(),
                    req.getRequestURI(), ex.getMessage());
        }
    }

    private String currentUser() {
        try {
            return org.springframework.security.core.context.SecurityContextHolder
                    .getContext().getAuthentication().getName();
        } catch (Exception e) {
            return "anonymous";
        }
    }
}
```

**Lưu ý cấu hình**: để `NoHandlerFoundException` được throw (thay vì Spring trả về resource handler), cần bật:

```yaml
# application.yml
spring:
  mvc:
    throw-exception-if-no-handler-found: true
  web:
    resources:
      add-mappings: false
```

---

## 6. JWT / Security Exception Flow

Spring Security có flow exception riêng — `GlobalExceptionHandler` **không bắt được** exception trong filter chain (vd `JwtAuthenticationFilter`). Phải config 2 handler riêng:

### 6.1 `AuthenticationEntryPoint` — cho lỗi 401 (chưa authenticate)

```java
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {

        ErrorCode ec = resolveErrorCode(request);

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse body = ErrorResponse.builder()
                .code(ec.getCode())
                .message(ec.getDefaultMessage())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private ErrorCode resolveErrorCode(HttpServletRequest request) {
        // Filter set attribute khi parse JWT thất bại — xem JwtAuthenticationFilter
        Object cause = request.getAttribute("jwt_error");
        if (cause instanceof ExpiredJwtException) return ErrorCode.TOKEN_EXPIRED;
        if (cause instanceof JwtException)        return ErrorCode.TOKEN_INVALID;
        if (request.getHeader("Authorization") == null) return ErrorCode.TOKEN_MISSING;
        return ErrorCode.TOKEN_INVALID;
    }
}
```

### 6.2 `AccessDeniedHandler` — cho lỗi 403 (đã authenticate, không đủ quyền)

```java
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        ErrorResponse body = ErrorResponse.builder()
                .code(ErrorCode.INSUFFICIENT_PERMISSION.getCode())
                .message(ErrorCode.INSUFFICIENT_PERMISSION.getDefaultMessage())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
```

### 6.3 Wire vào `SecurityFilterChain`

```java
@Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http,
        JwtAuthenticationEntryPoint entryPoint,
        JwtAccessDeniedHandler accessDeniedHandler,
        JwtAuthenticationFilter jwtFilter) throws Exception {

    return http
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                    .authenticationEntryPoint(entryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
            // ... authorizeHttpRequests
            .build();
}
```

### 6.4 `JwtAuthenticationFilter` — set attribute cho entry point biết lý do

```java
@Override
protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                FilterChain chain) throws ServletException, IOException {
    try {
        String token = extractToken(request);
        if (token != null) {
            Authentication auth = jwtService.authenticate(token);
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
    } catch (ExpiredJwtException | JwtException ex) {
        request.setAttribute("jwt_error", ex);
        // Không response ở đây — để entry point xử lý
    }
    chain.doFilter(request, response);
}
```

---

## 7. HTTP Status Code Mapping

Bảng tra cứu — dùng khi quyết định throw exception nào:

| Tình huống | Status | ErrorCode | Exception |
|---|---|---|---|
| Validation @Valid lỗi | 400 | `VALIDATION_FAILED` | (Spring tự throw) |
| JSON malformed | 400 | `MALFORMED_JSON` | (Spring tự throw) |
| Query param sai type/missing | 400 | `INVALID_PARAMETER` | (Spring tự throw) |
| Token thiếu/hết hạn/sai | 401 | `TOKEN_*` | `AuthenticationException` |
| Sai username/password | 401 | `INVALID_CREDENTIALS` | `BadCredentialsException` |
| Đã login nhưng không đủ role | 403 | `INSUFFICIENT_PERMISSION` | `AccessDeniedException` |
| Tài khoản bị disable | 403 | `ACCOUNT_DISABLED` | `ForbiddenException` |
| Entity không tồn tại theo id | 404 | `RESOURCE_NOT_FOUND` | `ResourceNotFoundException` |
| URL không tồn tại | 404 | `ENDPOINT_NOT_FOUND` | `NoHandlerFoundException` |
| HTTP method không support | 405 | `METHOD_NOT_ALLOWED` | (Spring tự throw) |
| Unique constraint vi phạm | 409 | `DUPLICATE_RESOURCE` | `DuplicateResourceException` |
| Optimistic locking conflict | 409 | `OPTIMISTIC_LOCK` | `OptimisticLockingFailureException` |
| Business rule (số dư không đủ, state sai...) | 422 | `BUSINESS_RULE_*` | `BusinessRuleViolationException` |
| Rate limit | 429 | `RATE_LIMIT_EXCEEDED` | (custom filter) |
| Lỗi không lường trước | 500 | `INTERNAL_ERROR` | `Exception` (catch-all) |
| Gọi external service fail | 502 | `EXTERNAL_SERVICE_ERROR` | `ExternalServiceException` |
| Service tạm down (DB, cache) | 503 | `SERVICE_UNAVAILABLE` | (custom) |

**Quy tắc 400 vs 422**:
- **400**: client gửi request không hợp lệ về **mặt syntax/format** (sai kiểu, thiếu field, JSON hỏng).
- **422**: request đúng format nhưng **vi phạm business rule** (số dư không đủ, status order không thể cancel...).

---

## 8. Throwing Exceptions trong Service Layer

### 8.1 Pattern chuẩn

```java
@Service
@RequiredArgsConstructor
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Override
    @Transactional(readOnly = true)
    public UserDto findById(Long id) {
        return userRepository.findById(id)
                .map(userMapper::toDto)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    @Override
    public UserDto create(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("User", "email", request.email());
        }

        User user = userMapper.toEntity(request);
        return userMapper.toDto(userRepository.save(user));
    }

    @Override
    public void transfer(Long fromId, Long toId, BigDecimal amount) {
        Account from = accountRepository.findById(fromId)
                .orElseThrow(() -> new ResourceNotFoundException("Account", fromId));

        if (from.getBalance().compareTo(amount) < 0) {
            throw new BusinessRuleViolationException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        // ... transfer logic
    }
}
```

### 8.2 Quy tắc cho Service

1. **Throw sớm** — validate input ngay đầu method, không để xuống sâu mới fail.
2. **Throw exception có ý nghĩa nhất** — `ResourceNotFoundException("User", id)` thay vì `RuntimeException("not found")`.
3. **Không catch rồi rethrow cùng loại** — vô nghĩa. Chỉ catch khi cần **wrap** (vd `IOException` → `ExternalServiceException`) hoặc **add context**.
4. **Không log + throw cùng lúc** — handler đã log. Nếu cần log thêm context, dùng `log.debug()` rồi throw.

### 8.3 Wrap exception khi gọi external

```java
public PaymentResult charge(ChargeRequest req) {
    try {
        return stripeClient.charge(req);
    } catch (StripeException ex) {
        throw new ExternalServiceException("Stripe", ex);
    }
}
```

---

## 9. Validation Patterns

### 9.1 Bean Validation trên DTO

```java
public record CreateUserRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Must be valid email")
        String email,

        @NotBlank
        @Size(min = 8, max = 100, message = "Password must be 8-100 characters")
        String password,

        @NotNull
        @Min(value = 18, message = "Must be at least 18")
        Integer age
) {}
```

### 9.2 Controller — chỉ thêm `@Valid`

```java
@PostMapping
public ResponseEntity<UserDto> create(@Valid @RequestBody CreateUserRequest request) {
    return ResponseEntity.status(CREATED).body(userService.create(request));
}
```

`MethodArgumentNotValidException` sẽ tự được `GlobalExceptionHandler` xử lý → 400 với list field errors.

### 9.3 Validate path/query param

```java
@RestController
@Validated   // ← Phải có annotation này ở class level
public class UserController {

    @GetMapping("/{id}")
    public UserDto findById(@PathVariable @Min(1) Long id) { ... }
}
```

Lưu ý: validation trên `@PathVariable`/`@RequestParam` throw `ConstraintViolationException` (không phải `MethodArgumentNotValidException`). Cần thêm handler:

```java
@ExceptionHandler(ConstraintViolationException.class)
public ResponseEntity<ErrorResponse> handleConstraintViolation(
        ConstraintViolationException ex, HttpServletRequest req) {

    List<ErrorResponse.FieldError> errors = ex.getConstraintViolations().stream()
            .map(cv -> ErrorResponse.FieldError.builder()
                    .field(cv.getPropertyPath().toString())
                    .message(cv.getMessage())
                    .rejectedValue(cv.getInvalidValue())
                    .build())
            .toList();

    return build(HttpStatus.BAD_REQUEST,
            ErrorCode.VALIDATION_FAILED.getCode(),
            ErrorCode.VALIDATION_FAILED.getDefaultMessage(), req, errors);
}
```

---

## 10. Logging Strategy

| Status | Log level | Stack trace? | Lý do |
|---|---|---|---|
| 4xx (trừ 401/403) | `WARN` | Không | Lỗi client, không phải bug |
| 401 / 403 | `WARN` | Không | Theo dõi attack attempts |
| 5xx | `ERROR` | Có | Bug hoặc infra issue cần điều tra |
| External service fail | `ERROR` | Có | Cần biết để alert |

**Bắt buộc** mỗi log line có `traceId` (từ MDC). Setup filter:

```java
@Component
public class TraceIdFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
                                    FilterChain chain) throws ServletException, IOException {
        String traceId = req.getHeader("X-Trace-Id");
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString();
        }
        MDC.put("traceId", traceId);
        res.setHeader("X-Trace-Id", traceId);
        try {
            chain.doFilter(req, res);
        } finally {
            MDC.clear();
        }
    }
}
```

Logback pattern:
```xml
<pattern>%d{ISO8601} %-5level [%X{traceId:-no-trace}] %logger{36} - %msg%n</pattern>
```

---

## 11. Anti-patterns — KHÔNG được làm

| ❌ Anti-pattern | ✅ Đúng |
|---|---|
| `catch (Exception e) { e.printStackTrace(); return null; }` | Để exception nổi lên handler |
| `throw new RuntimeException("not found")` | `throw new ResourceNotFoundException("User", id)` |
| Trả về `ResponseEntity.ok(null)` khi không tìm thấy | Throw `ResourceNotFoundException` → handler trả 404 |
| `try-catch` rồi `throw new RuntimeException(e.getMessage())` (mất cause) | `throw new XxxException(ErrorCode.YYY, e, args)` |
| Đặt `@ExceptionHandler` rải rác trong Controllers | Chỉ 1 chỗ duy nhất: `GlobalExceptionHandler` |
| Trả `500` cho lỗi business (vd số dư không đủ) | Trả `422` với `BusinessRuleViolationException` |
| Leak SQL/stack trace vào response message | Message generic; chi tiết chỉ trong log |
| Log `ex.getMessage()` (mất stack) cho lỗi 5xx | `log.error("...", ex)` để có full stack |
| Dùng exception cho control flow (`try findUser catch... create new`) | `if (exists) ... else ...` |
| Quên `@Validated` ở class khi validate param | Luôn thêm `@Validated` khi có constraint trên param |

---

## 12. Testing Exception Handling

### 12.1 Unit test cho Service throw

```java
@Test
void findById_whenNotFound_throwsResourceNotFound() {
    when(userRepository.findById(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> userService.findById(99L))
            .isInstanceOf(ResourceNotFoundException.class)
            .extracting("errorCode")
            .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
}
```

### 12.2 `@WebMvcTest` cho handler

```java
@WebMvcTest(UserController.class)
@Import(GlobalExceptionHandler.class)
class UserControllerTest {

    @Autowired MockMvc mvc;
    @MockBean UserService userService;

    @Test
    void getUser_whenNotFound_returns404WithErrorResponse() throws Exception {
        when(userService.findById(99L))
                .thenThrow(new ResourceNotFoundException("User", 99L));

        mvc.perform(get("/api/v1/users/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR_4040"))
                .andExpect(jsonPath("$.message").value(containsString("User")))
                .andExpect(jsonPath("$.path").value("/api/v1/users/99"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void createUser_whenInvalidEmail_returns400WithFieldError() throws Exception {
        String body = """
            { "email": "not-an-email", "password": "secret123", "age": 25 }
            """;

        mvc.perform(post("/api/v1/users")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR_4000"))
                .andExpect(jsonPath("$.errors[0].field").value("email"));
    }
}
```

### 12.3 Integration test cho security flow

```java
@SpringBootTest
@AutoConfigureMockMvc
class SecurityExceptionIT {

    @Autowired MockMvc mvc;

    @Test
    void protectedEndpoint_withoutToken_returns401() throws Exception {
        mvc.perform(get("/api/v1/users/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_4013"));  // TOKEN_MISSING
    }

    @Test
    void protectedEndpoint_withExpiredToken_returns401WithExpiredCode() throws Exception {
        String expiredToken = jwtTestUtil.generateExpiredToken("user@example.com");

        mvc.perform(get("/api/v1/users/1").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR_4011"));  // TOKEN_EXPIRED
    }
}
```

---

## 13. Checklist trước khi commit

Trước khi PR có liên quan đến error handling, AI/dev phải verify:

- [ ] Mọi exception mới extend `BaseException`, không extend trực tiếp `RuntimeException`.
- [ ] Mọi error code mới được thêm vào `ErrorCode` enum (không hardcode string).
- [ ] Không có `try-catch` nuốt exception (catch + log + return null/empty).
- [ ] Service throw exception thay vì return null/Optional.empty() cho lỗi.
- [ ] Controller không có `try-catch` (trừ trường hợp wrap external call).
- [ ] HTTP status code đúng theo bảng mục 7.
- [ ] Test cho mỗi branch throw exception (unit + @WebMvcTest).
- [ ] Log không chứa sensitive info (password, token, PII).
- [ ] Message trả client generic, chi tiết chỉ trong log.

---

## 14. Tham khảo nhanh — Decision Tree

```
Có lỗi trong code → cần throw exception?
│
├─ Lỗi do input client sai format/syntax?
│   → ValidationException / handler tự xử lý → 400
│
├─ Chưa authenticate?
│   → AuthenticationException → 401 (via EntryPoint)
│
├─ Đã auth nhưng không đủ quyền?
│   → AccessDeniedException → 403 (via AccessDeniedHandler)
│
├─ Tìm entity theo id, không có?
│   → ResourceNotFoundException → 404
│
├─ Tạo entity, unique constraint vi phạm?
│   → DuplicateResourceException → 409
│
├─ Input đúng format nhưng vi phạm business rule?
│   → BusinessRuleViolationException → 422
│
├─ Gọi external service (Stripe, SMS, ...) lỗi?
│   → ExternalServiceException → 502
│
└─ Không rõ nguyên nhân / lỗi runtime không lường?
    → Để nó nổi lên catch-all → 500
```