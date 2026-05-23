# CONVENTIONS.md

## Tech Stack

| Item | Value |
|------|-------|
| Language | Java 21 |
| Framework | Spring Boot 3.x |
| Build tool | Maven (`./mvnw`) |
| ORM | Spring Data JPA + Hibernate |
| DB Migration | Flyway |
| Auth | JWT (stateless, no session) |
| Mapping | MapStruct |
| Boilerplate reduction | Lombok |
| API Docs | SpringDoc OpenAPI 3 (Swagger UI) |
| Testing | JUnit 5, Mockito, Testcontainers |

---

## Java 21 Conventions

- Use **records** for DTOs (immutable, compact).
- Use **sealed classes** for discriminated unions (e.g., domain event types).
- Use **pattern matching** (`instanceof`, `switch`) instead of casting chains.
- Use **text blocks** for multiline SQL / JSON in tests.
- Virtual threads may be enabled — avoid `synchronized` blocks on hot paths.

---

## Package Structure

```
com.example.app
├── config/          # Spring @Configuration classes, Beans
├── domain/          # Pure domain: Entities, Value Objects, Domain Events
│   └── {module}/
│       ├── {Entity}.java
│       └── events/
├── repository/      # Spring Data JPA interfaces only
│   └── {module}/
├── service/         # Business logic interfaces + implementations
│   └── {module}/
│       ├── {Name}Service.java          (interface)
│       └── {Name}ServiceImpl.java      (implementation)
├── web/             # Controllers, request/response DTOs, mappers
│   └── {module}/
│       ├── {Name}Controller.java
│       ├── dto/
│       │   ├── {Name}Request.java      (record)
│       │   └── {Name}Response.java     (record)
│       └── mapper/
│           └── {Name}Mapper.java       (MapStruct)
├── security/        # JWT filter, UserDetails, SecurityConfig
├── exception/       # Custom exceptions, GlobalExceptionHandler
└── common/          # ApiResponse wrapper, PageResponse, enums, utils
```

> **Rule:** Dependencies flow inward only.  
> `web → service → repository → domain`  
> A `domain` class never imports from `web` or `service`.

---

## Naming Conventions

### Classes
| Type | Pattern | Example |
|------|---------|---------|
| Entity | `{Noun}` | `User`, `Order` |
| Repository | `{Entity}Repository` | `UserRepository` |
| Service interface | `{Noun}Service` | `UserService` |
| Service impl | `{Noun}ServiceImpl` | `UserServiceImpl` |
| Controller | `{Noun}Controller` | `UserController` |
| Request DTO | `{Action}{Noun}Request` | `CreateUserRequest` |
| Response DTO | `{Noun}Response` | `UserResponse` |
| Mapper | `{Noun}Mapper` | `UserMapper` |
| Exception | `{Noun}NotFoundException` | `UserNotFoundException` |

### Methods
- Service: `create`, `update`, `delete`, `find`, `findAll`, `exists`
- Repository: use Spring Data naming or `@Query`; never put logic here
- Controller: match HTTP verb semantics (`create`, `update`, `remove`, `get`, `list`)

### Constants
- `ALL_CAPS_SNAKE` in `static final` fields
- Group related constants in a dedicated `*Constants.java` class

---

## Lombok Rules

```java
// Entities — use field-level, never @Data (causes issues with JPA)
@Getter @Setter
@NoArgsConstructor
@Entity

// DTOs — prefer Java records; use @Builder only if mutation needed
public record CreateUserRequest(
    @NotBlank String username,
    @Email    String email
) {}

// @EqualsAndHashCode: always exclude lazy/collection fields on entities
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
// Mark PK with @EqualsAndHashCode.Include
```

**Never use `@Data` on JPA Entities** — it generates `toString()` that triggers lazy loads and `hashCode()` that breaks Set semantics.

---

## MapStruct Rules

- All mappers annotated with `@Mapper(componentModel = "spring")`
- Inject via constructor (`@RequiredArgsConstructor`)
- Explicit `@Mapping` for every non-trivial field; never rely on name-matching alone for nested objects
- Null-safe: configure `nullValueMappingStrategy = NullValueMappingStrategy.RETURN_DEFAULT` where appropriate

```java
@Mapper(componentModel = "spring")
public interface UserMapper {
    UserResponse toResponse(User user);
    User toEntity(CreateUserRequest request);
}
```

---

## Response Format

All API responses use `ApiResponse<T>` wrapper (see `common/ApiResponse.java`):

```json
// Success
{ "success": true, "data": { ... } }

// Error
{ "success": false, "error": { "code": "USER_NOT_FOUND", "message": "User 42 not found" } }

// Paginated list
{ "success": true, "data": { "content": [...], "page": 0, "size": 20, "totalElements": 100 } }
```

HTTP status codes drive the success/error split. `2xx` → success, `4xx/5xx` → error.

---

## Exception Handling Pattern

- Throw **typed domain exceptions** from Service layer: `UserNotFoundException`, `EmailAlreadyExistsException`
- **Never** return `null` to indicate "not found" — always throw
- `GlobalExceptionHandler` (`@RestControllerAdvice`) catches and maps to `ApiResponse`
- See `patterns/exception-handling.md` for full hierarchy

---

## Validation

- Use Jakarta Bean Validation on Request DTOs (`@NotBlank`, `@Email`, `@Size`, etc.)
- Enable with `@Valid` on controller method parameters
- Validation errors are caught by `GlobalExceptionHandler` → `400 Bad Request`

---

## OpenAPI / Swagger

- Annotate controllers with `@Tag(name = "...")`
- Annotate endpoints with `@Operation(summary = "...")`
- Use `@Schema` on DTO fields for descriptions
- Swagger UI available at `/swagger-ui.html` in non-prod profiles

---

## Build & Run Commands

```bash
# Full build + tests
./mvnw clean verify

# Skip tests (fast build)
./mvnw clean package -DskipTests

# Run specific test class
./mvnw test -Dtest=UserServiceImplTest

# Run specific test method
./mvnw test -Dtest=UserServiceImplTest#shouldCreateUser

# Run tests in a module (if multi-module)
./mvnw test -pl user-service

# Run application locally
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

# Check test coverage (Jacoco report at target/site/jacoco/index.html)
./mvnw verify

# Dependency analysis
./mvnw dependency:tree
```

---

## Git Conventions

- Branch: `feature/{ticket}-short-description`, `fix/{ticket}-short-description`
- Commit: `feat: add user registration endpoint` (Conventional Commits)
- Never commit directly to `main` or `develop`
- PR must pass CI (build + tests) before merge