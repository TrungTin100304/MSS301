# kn-implement

Implement a planned task from a spec + plan. Follows SDD: write code, verify it builds and tests pass, then commit.

---

## Inputs required before starting

1. `spec/` folder — the feature spec (from kn-spec)
2. `plan/` output — the implementation plan (from kn-plan)
3. `CONVENTIONS.md` — coding standards
4. `ARCHITECTURE.md` — layer structure

If any of these are missing, stop and ask.

---

## Step 1 — Read context

```
read CONVENTIONS.md
read ARCHITECTURE.md
read spec/{feature}.md
read plan/{feature}.md
```

Understand:
- Which domain is being touched?
- Which layers need new/modified files?
- What are the acceptance criteria?

---

## Step 2 — Identify files to create/modify

Based on the plan, list every file before writing any code:

```
CREATE  src/main/java/.../domain/user/User.java
CREATE  src/main/java/.../repository/user/UserRepository.java
CREATE  src/main/java/.../service/user/UserService.java
CREATE  src/main/java/.../service/user/UserServiceImpl.java
CREATE  src/main/java/.../web/user/UserController.java
CREATE  src/main/java/.../web/user/dto/CreateUserRequest.java
CREATE  src/main/java/.../web/user/dto/UserResponse.java
CREATE  src/main/java/.../web/user/mapper/UserMapper.java
CREATE  src/main/resources/db/migration/V{n}__{description}.sql
CREATE  src/test/java/.../service/user/UserServiceImplTest.java
MODIFY  src/main/java/.../exception/GlobalExceptionHandler.java
```

Follow the layer order: `domain → repository → service → web → test`

---

## Step 3 — Implement layer by layer

Implement in this order (respects compile dependencies):

### 3a. Domain / Entity
- Annotate with `@Entity`, `@Table(name="...")`
- `@Id` + `@GeneratedValue`
- Use `@Getter @Setter @NoArgsConstructor` (NOT `@Data`)
- Add `@CreatedDate` / `@LastModifiedDate` if entity needs auditing
- See `patterns/spring-layer-pattern.md` for template

### 3b. Flyway Migration (if schema changes)
- Create `V{next_version}__{snake_description}.sql`
- Never modify existing migration files

### 3c. Repository
- Extend `JpaRepository<Entity, IdType>`
- Add only the query methods needed by the spec
- Use `@Query` (JPQL-first, native only if JPQL is insufficient)
- Add `@Modifying @Transactional` on update/delete queries

### 3d. Service Interface
- Define methods matching spec acceptance criteria
- Input: Request DTOs or primitive IDs
- Output: Response DTOs (never expose raw Entities outside service)

### 3e. ServiceImpl
- `@Service @RequiredArgsConstructor`
- `@Transactional` at class level (override with `readOnly=true` on read methods)
- Inject Repository + Mapper via constructor
- Throw typed exceptions (`UserNotFoundException`, etc.)
- See `patterns/jpa-patterns.md` for transaction rules

### 3f. DTOs
- Use Java **records** for immutable request/response
- `@NotBlank`, `@Email`, `@Size` etc. on request fields
- Response records: only fields the API contract exposes

### 3g. MapStruct Mapper
- `@Mapper(componentModel = "spring")`
- Explicit `@Mapping` for non-obvious fields
- See `patterns/spring-layer-pattern.md` for template

### 3h. Controller
- `@RestController @RequestMapping("/api/v1/{resource}") @RequiredArgsConstructor`
- Inject Service (not Repository) via constructor
- `@Valid` on all request body params
- Return `ResponseEntity<ApiResponse<T>>`
- See `patterns/api-design.md` for status code rules

### 3i. Exception handling
- Add new exception class if needed (extends `BusinessException` or `ResourceNotFoundException`)
- Register in `GlobalExceptionHandler` if it needs a custom HTTP mapping

---

## Step 4 — Write tests

Write tests before considering the task done:

### Unit test (ServiceImpl)
```bash
# File location
src/test/java/.../service/{module}/{Name}ServiceImplTest.java
```
- `@ExtendWith(MockitoExtension.class)`
- Mock all repositories and mappers
- Test: happy path, not-found throws exception, business rule violations
- See `patterns/spring-test-patterns.md`

### Slice test (Controller) — for non-trivial endpoints
```bash
src/test/java/.../web/{module}/{Name}ControllerTest.java
```
- `@WebMvcTest({Name}Controller.class)`
- Mock the Service layer

### Integration test — if the feature touches DB queries
```bash
src/test/java/.../repository/{module}/{Name}RepositoryTest.java
```
- `@DataJpaTest` + Testcontainers Postgres

---

## Step 5 — Verify build and tests

Run these commands and confirm all pass before committing:

```bash
# 1. Compile (catches syntax, type errors, MapStruct generation errors)
./mvnw compile -q

# 2. Run all tests
./mvnw test

# 3. Full build with Checkstyle / Spotbugs if configured
./mvnw clean verify

# 4. Run specific test class (faster during development)
./mvnw test -Dtest={ClassName}Test

# 5. Run specific test method
./mvnw test -Dtest={ClassName}Test#{methodName}

# 6. Start app locally to smoke-test
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# → Open http://localhost:8080/swagger-ui.html
```

**If compile fails:**
- Check MapStruct: missing `@Mapping` for required fields, wrong return types
- Check Lombok: `@RequiredArgsConstructor` requires `final` fields
- Check circular dependency: Service A → Service B → Service A (use `@Lazy` or refactor)

**If test fails:**
- Unit: check mock setup (`when(...).thenReturn(...)` before the call under test)
- Integration: check Testcontainers is running Docker
- `@Transactional` in test may rollback — intentional

**Common Spring Boot startup errors:**
- `BeanCreationException` — check `@Autowired` / constructor injection for missing beans
- `LazyInitializationException` — accessing lazy relation outside transaction; see `patterns/jpa-patterns.md`
- `UnsatisfiedDependencyException` — component not picked up by scan; check package location

---

## Step 6 — Commit

```bash
git add -p                              # review hunks before staging
git commit -m "feat: {short description} (#ticket)"
```

Commit message format (Conventional Commits):
- `feat:` new feature
- `fix:` bug fix
- `refactor:` no behavior change
- `test:` test only
- `chore:` build/config changes

---

## Checklist before marking task done

- [ ] All layers created (Entity → Repository → Service → Controller → DTOs → Mapper)
- [ ] Flyway migration added if schema changed
- [ ] Input validation on Request DTOs
- [ ] Service throws typed exceptions; never returns null for not-found
- [ ] Unit tests written and passing
- [ ] `./mvnw clean verify` passes
- [ ] No raw Entity types leaked into Controller responses
- [ ] Swagger docs render correctly on `/swagger-ui.html`
- [ ] Committed with correct message format