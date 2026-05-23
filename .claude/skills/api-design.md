# patterns/api-design.md

REST API design conventions for this project.

---

## URL Structure

```
/api/v1/{resource}              collection
/api/v1/{resource}/{id}         single item
/api/v1/{resource}/{id}/{sub}   sub-resource collection
/api/v1/{resource}/{id}/{sub}/{subId}
```

**Rules:**
- Lowercase `kebab-case` for multi-word resources: `/order-items`, `/payment-methods`
- Plural nouns always: `/users`, `/orders` (not `/user`, `/order`)
- No verbs in URLs: use HTTP method + noun, not `/createUser` or `/getUserById`
- Version prefix `/api/v1/` on all endpoints

---

## HTTP Methods and Status Codes

| Operation | Method | URL | Success Status |
|-----------|--------|-----|----------------|
| Create | `POST` | `/api/v1/users` | `201 Created` |
| Get one | `GET` | `/api/v1/users/{id}` | `200 OK` |
| List (paginated) | `GET` | `/api/v1/users` | `200 OK` |
| Full update | `PUT` | `/api/v1/users/{id}` | `200 OK` |
| Partial update | `PATCH` | `/api/v1/users/{id}` | `200 OK` |
| Delete | `DELETE` | `/api/v1/users/{id}` | `204 No Content` |

### Error status codes

| Scenario | HTTP Status |
|---------|------------|
| Validation failure (`@Valid`) | `400 Bad Request` |
| Missing / invalid JWT | `401 Unauthorized` |
| Valid JWT but insufficient permission | `403 Forbidden` |
| Resource not found | `404 Not Found` |
| Business rule violation (email taken, etc.) | `409 Conflict` |
| Server error | `500 Internal Server Error` |

---

## Response Envelope: `ApiResponse<T>`

All endpoints return `ApiResponse<T>`. No naked objects or arrays at the root.

### Success

```json
HTTP 200
{
  "success": true,
  "data": {
    "id": 1,
    "username": "alice",
    "email": "alice@example.com",
    "status": "ACTIVE",
    "createdAt": "2024-01-15T10:30:00Z"
  }
}
```

```json
HTTP 201
{
  "success": true,
  "data": { ... newly created object ... }
}
```

```json
HTTP 204
(no body)
```

### Paginated list

```json
HTTP 200
{
  "success": true,
  "data": {
    "content": [ { ... }, { ... } ],
    "page": 0,
    "size": 20,
    "totalElements": 143,
    "totalPages": 8,
    "last": false
  }
}
```

### Error

```json
HTTP 404
{
  "success": false,
  "error": {
    "code": "USER_NOT_FOUND",
    "message": "User with id 42 not found"
  }
}
```

```json
HTTP 400
{
  "success": false,
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Request validation failed",
    "details": [
      { "field": "email", "message": "must be a well-formed email address" },
      { "field": "username", "message": "size must be between 3 and 50" }
    ]
  }
}
```

---

## PageResponse Implementation

```java
package com.example.app.common;

import org.springframework.data.domain.Page;
import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isLast()
        );
    }
}
```

---

## Query Parameters

### Pagination (standard across all list endpoints)

```
GET /api/v1/orders?page=0&size=20&sort=createdAt,desc
GET /api/v1/orders?page=1&size=50&sort=status,asc&sort=createdAt,desc
```

Spring `Pageable` + `@PageableDefault` handles this automatically:

```java
@GetMapping
public ResponseEntity<ApiResponse<PageResponse<OrderResponse>>> list(
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
        Pageable pageable) { ... }
```

### Filtering

Use `@RequestParam` for simple filters:

```
GET /api/v1/orders?status=PENDING&userId=5
```

For complex filters with many optional params, consider a dedicated filter DTO with `@ParameterObject` (SpringDoc).

---

## DTO Rules

### Request DTOs
- Always a Java **record** with Bean Validation annotations
- Name: `{Action}{Resource}Request` → `CreateUserRequest`, `UpdateOrderStatusRequest`
- Never expose `id` in request body — take it from path variable
- Never expose `createdAt`, `updatedAt`, `passwordHash` in requests
- Password fields: `String` type, validated for min length; encoding done in Service

### Response DTOs
- Always a Java **record**, no validation annotations
- Name: `{Resource}Response` → `UserResponse`, `OrderDetailResponse`
- Never return raw JPA `@Entity` objects from controllers
- Enum fields: serialize as `String` value (configure Jackson: `WRITE_ENUMS_USING_TO_STRING`)
- Dates: `Instant` (serializes as ISO-8601 UTC: `2024-01-15T10:30:00Z`)

---

## Controller Rules

```java
// CORRECT — thin controller
@PostMapping
public ResponseEntity<ApiResponse<UserResponse>> create(
        @Valid @RequestBody CreateUserRequest request) {
    return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.success(userService.create(request)));
}

// WRONG — business logic in controller
@PostMapping
public ResponseEntity<?> create(@RequestBody CreateUserRequest request) {
    if (userRepository.existsByEmail(request.email())) {  // DON'T — call service
        return ResponseEntity.badRequest().body("Email taken");
    }
    ...
}
```

**Never in a Controller:**
- Direct repository calls
- Business logic or validation beyond `@Valid`
- Catching domain exceptions (let `GlobalExceptionHandler` do it)
- Setting `passwordHash` or encoding
- Naked `return null`

---

## OpenAPI Annotations

Minimum required annotations per endpoint:

```java
@Tag(name = "Users", description = "User management")  // on class
@Operation(summary = "Create a new user")               // on method
@ApiResponse(responseCode = "201", description = "User created")
@ApiResponse(responseCode = "409", description = "Email already exists")
```

On DTO fields:

```java
public record CreateUserRequest(
    @Schema(description = "3-50 characters, alphanumeric", example = "alice_42")
    @NotBlank @Size(min = 3, max = 50)
    String username
) {}
```

---

## Versioning Strategy

- URL versioning: `/api/v1/`, `/api/v2/`
- Maintain backward compat within a major version
- When breaking changes required: add `/v2/` endpoints; deprecate `/v1/` with `@Deprecated` + OpenAPI `deprecated = true`
- Do not remove v1 until all clients migrated

---

## CORS Configuration

Configured in `SecurityConfig` (see `patterns/spring-security.md`):

```java
.cors(cors -> cors.configurationSource(corsConfigurationSource()))
```

Allowed origins defined per profile in `application-{profile}.yml`:
```yaml
app.cors.allowed-origins: "http://localhost:3000,https://app.example.com"
```