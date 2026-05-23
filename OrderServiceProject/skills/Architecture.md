# ARCHITECTURE.md

## System Overview

Spring Boot 3 monolith (modular by domain package), stateless REST API,  
JWT authentication, PostgreSQL + Flyway, deployed as Docker container.

---

## Request Lifecycle

```
HTTP Request
    │
    ▼
[SecurityFilterChain]
    │  JwtAuthenticationFilter
    │  → validates Bearer token
    │  → sets SecurityContext
    │
    ▼
[DispatcherServlet]
    │
    ▼
[@RestController]          web/{module}/{Name}Controller.java
    │  • Input validation (@Valid)
    │  • Maps HTTP ↔ DTO
    │  • NO business logic
    │
    ▼
[Service Interface]        service/{module}/{Name}Service.java
    │  • Owns @Transactional boundary
    │  • Business rules & validation
    │  • Orchestrates repositories
    │  • Throws typed domain exceptions
    │
    ▼
[Repository]               repository/{module}/{Name}Repository.java
    │  • Spring Data JPA interface
    │  • Custom @Query if needed
    │  • NO business logic
    │
    ▼
[Entity / Domain]          domain/{module}/{Name}.java
    │  • JPA-mapped table
    │  • Domain state only
    │
    ▼
[Database — PostgreSQL]
```

---

## Layer Responsibilities

### `web/` — Presentation Layer
- Handles HTTP concerns: status codes, headers, serialization
- Converts between HTTP request/response and service DTOs
- Performs input validation via `@Valid`
- Returns `ApiResponse<T>` wrapper always
- **Must not** contain business logic or direct repository calls

### `service/` — Application / Business Layer
- Single source of truth for business rules
- Manages transaction boundaries (`@Transactional`)
- Coordinates domain objects and repositories
- Throws domain exceptions; never returns `null` for "not found"
- Testable in isolation via Mockito (no Spring context needed)

### `repository/` — Data Access Layer
- Spring Data JPA interfaces only
- Complex queries via `@Query(JPQL)` or `@Query(nativeQuery=true)`
- Named methods follow Spring Data naming conventions
- No `EntityManager` injection unless absolutely necessary

### `domain/` — Domain Model
- Pure JPA entities + value objects
- No Spring dependencies (just JPA annotations)
- No service or repository imports

### `common/` — Shared Infrastructure
- `ApiResponse<T>` response wrapper
- `PageResponse<T>` pagination wrapper
- Shared enums, constants, utility classes

### `security/` — Security Layer
- `JwtAuthenticationFilter` — extract + validate JWT per request
- `JwtTokenProvider` — create / validate tokens
- `SecurityConfig` — filter chain, CORS, public endpoints
- `CustomUserDetailsService` — load user by username for Spring Security

### `exception/` — Exception Handling
- Custom exception hierarchy (see `patterns/exception-handling.md`)
- `GlobalExceptionHandler` (`@RestControllerAdvice`) — maps exceptions → HTTP

### `config/` — Spring Configuration
- Database config, ModelMapper/MapStruct config, OpenAPI config
- Async config if background tasks are used
- Do not put business logic here

---

## Module Layout (Domain-Driven Packages)

Current domains in the project:

```
com.example.app
├── domain
│   ├── user/         # User, UserRole, UserStatus
│   ├── product/      # Product, Category, ProductStatus  
│   └── order/        # Order, OrderItem, OrderStatus
│
├── repository
│   ├── user/         # UserRepository
│   ├── product/      # ProductRepository, CategoryRepository
│   └── order/        # OrderRepository, OrderItemRepository
│
├── service
│   ├── user/         # UserService, UserServiceImpl
│   ├── product/      # ProductService, ProductServiceImpl
│   └── order/        # OrderService, OrderServiceImpl
│
├── web
│   ├── user/         # UserController, dto/, mapper/
│   ├── product/      # ProductController, dto/, mapper/
│   └── order/        # OrderController, dto/, mapper/
│
├── security/
├── exception/
├── common/
└── config/
```

> **When adding a new domain:** create the same 4-layer package structure.  
> One feature = one Controller + one Service interface + one ServiceImpl + one or more Repositories.

---

## Database Schema Conventions

- Table names: `snake_case`, plural (`users`, `order_items`)
- Column names: `snake_case`
- Primary keys: `BIGSERIAL` or `UUID` — decide per entity and stay consistent
- All schema changes via **Flyway** migrations in `src/main/resources/db/migration/`
- Migration naming: `V{version}__{description}.sql` (e.g., `V1__create_users_table.sql`)
- Never modify an already-applied migration; always add a new one

---

## Configuration Profiles

| Profile | Purpose |
|---------|---------|
| `local` | Local dev, H2 or local Postgres, debug logging |
| `test` | Integration tests, Testcontainers Postgres |
| `staging` | Pre-prod environment |
| `prod` | Production — no Swagger, minimal logging |

Profile-specific configs in: `application-{profile}.yml`

---

## Cross-Cutting Concerns

### Logging
- Use SLF4J + Logback (default with Spring Boot)
- Log at `INFO` for service operations, `DEBUG` for repository queries
- Never log passwords, tokens, or PII
- Format: JSON in prod (configure in `logback-spring.xml`)

### Auditing
- `@CreatedDate`, `@LastModifiedDate` on all entities via Spring Data Auditing
- Enable with `@EnableJpaAuditing` in config

### Pagination
- All list endpoints accept `page` + `size` + `sort` parameters via `Pageable`
- Return `PageResponse<T>` wrapper
- Default page size: 20, max: 100

---

## Key Architectural Decisions

| Decision | Choice | Reason |
|----------|--------|--------|
| Auth | JWT stateless | No session, scales horizontally |
| Mapping | MapStruct | Compile-time, type-safe, fast |
| Migration | Flyway | Version-controlled schema |
| API format | REST + JSON | Standard, tooling support |
| Response envelope | `ApiResponse<T>` | Consistent error + success shape |
| Transaction boundary | Service layer | Controllers stay thin |