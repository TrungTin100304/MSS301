# patterns/spring-layer-pattern.md

Complete reference templates for each Spring Boot layer.  
All examples use the `User` domain as a concrete case.

---

## 1. Entity

```java
package com.example.app.domain.user;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

@Entity
@Table(name = "users")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"orders"})   // exclude collections to avoid lazy-load in toString
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    // Convenience constructor (exclude audit fields — set by JPA)
    public User(String username, String email, String passwordHash) {
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
    }
}
```

**Rules:**
- `@Data` → NEVER on entities
- Collections: default `FetchType.LAZY`; don't change to EAGER globally
- Use `@EqualsAndHashCode(onlyExplicitlyIncluded = true)` + mark PK with `@Include`
- Enum columns: `EnumType.STRING` always (not `ORDINAL`)

---

## 2. Repository

```java
package com.example.app.repository.user;

import com.example.app.domain.user.User;
import com.example.app.domain.user.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    Page<User> findAllByStatus(UserStatus status, Pageable pageable);

    // Use JPQL for joins — avoids N+1 without changing fetch type globally
    @Query("SELECT u FROM User u LEFT JOIN FETCH u.roles WHERE u.id = :id")
    Optional<User> findByIdWithRoles(@Param("id") Long id);
}
```

**Rules:**
- Extend `JpaRepository<Entity, IdType>` only — no `EntityManager` injection unless unavoidable
- Return `Optional<T>` for single-result queries (never `null`)
- No business logic — just data access

---

## 3. Service Interface

```java
package com.example.app.service.user;

import com.example.app.web.user.dto.CreateUserRequest;
import com.example.app.web.user.dto.UpdateUserRequest;
import com.example.app.web.user.dto.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserService {

    UserResponse create(CreateUserRequest request);

    UserResponse findById(Long id);

    Page<UserResponse> findAll(Pageable pageable);

    UserResponse update(Long id, UpdateUserRequest request);

    void delete(Long id);
}
```

---

## 4. ServiceImpl

```java
package com.example.app.service.user;

import com.example.app.domain.user.User;
import com.example.app.exception.EmailAlreadyExistsException;
import com.example.app.exception.UserNotFoundException;
import com.example.app.repository.user.UserRepository;
import com.example.app.web.user.dto.CreateUserRequest;
import com.example.app.web.user.dto.UpdateUserRequest;
import com.example.app.web.user.dto.UserResponse;
import com.example.app.web.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional                          // default: readOnly=false for write ops
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public UserResponse create(CreateUserRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyExistsException(request.email());
        }

        User user = userMapper.toEntity(request);
        user.setPasswordHash(passwordEncoder.encode(request.password()));

        User saved = userRepository.save(user);
        log.info("Created user id={} email={}", saved.getId(), saved.getEmail());
        return userMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)     // read ops MUST be readOnly
    public UserResponse findById(Long id) {
        return userRepository.findById(id)
                .map(userMapper::toResponse)
                .orElseThrow(() -> new UserNotFoundException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserResponse> findAll(Pageable pageable) {
        return userRepository.findAll(pageable)
                .map(userMapper::toResponse);
    }

    @Override
    public UserResponse update(Long id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        userMapper.updateEntity(request, user);  // MapStruct in-place update
        // No explicit save() needed — dirty checking handles it within @Transactional
        return userMapper.toResponse(user);
    }

    @Override
    public void delete(Long id) {
        if (!userRepository.existsById(id)) {
            throw new UserNotFoundException(id);
        }
        userRepository.deleteById(id);
        log.info("Deleted user id={}", id);
    }
}
```

**Rules:**
- `@Transactional(readOnly = true)` on all read methods — improves performance, prevents accidental writes
- Inject dependencies via constructor (`@RequiredArgsConstructor` + `final` fields)
- Never call `save()` after modifying an entity already loaded in the same transaction — dirty checking does it
- Always throw typed exception for not-found; never return `null`

---

## 5. Request / Response DTOs

```java
// Request — Java record with validation
package com.example.app.web.user.dto;

import jakarta.validation.constraints.*;

public record CreateUserRequest(
    @NotBlank @Size(min = 3, max = 50)
    String username,

    @NotBlank @Email @Size(max = 100)
    String email,

    @NotBlank @Size(min = 8, max = 72)
    String password
) {}
```

```java
// Response — Java record, no validation annotations
package com.example.app.web.user.dto;

import java.time.Instant;

public record UserResponse(
    Long id,
    String username,
    String email,
    String status,
    Instant createdAt
) {}
```

```java
// Update request — all fields optional (use @JsonInclude + nullable handling in mapper)
package com.example.app.web.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
    @Size(min = 3, max = 50)
    String username,    // null = no change

    @Email @Size(max = 100)
    String email        // null = no change
) {}
```

---

## 6. MapStruct Mapper

```java
package com.example.app.web.user.mapper;

import com.example.app.domain.user.User;
import com.example.app.web.user.dto.CreateUserRequest;
import com.example.app.web.user.dto.UpdateUserRequest;
import com.example.app.web.user.dto.UserResponse;
import org.mapstruct.*;

@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface UserMapper {

    // toEntity: passwordHash is set manually in service (encoded), so ignore here
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    User toEntity(CreateUserRequest request);

    UserResponse toResponse(User user);

    // In-place update — NullValuePropertyMappingStrategy.IGNORE skips null fields
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(UpdateUserRequest request, @MappingTarget User user);
}
```

---

## 7. Controller

```java
package com.example.app.web.user;

import com.example.app.common.ApiResponse;
import com.example.app.common.PageResponse;
import com.example.app.service.user.UserService;
import com.example.app.web.user.dto.CreateUserRequest;
import com.example.app.web.user.dto.UpdateUserRequest;
import com.example.app.web.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User management endpoints")
public class UserController {

    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create a new user")
    public ResponseEntity<ApiResponse<UserResponse>> create(
            @Valid @RequestBody CreateUserRequest request) {
        UserResponse response = userService.create(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(response));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get user by ID")
    public ResponseEntity<ApiResponse<UserResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(userService.findById(id)));
    }

    @GetMapping
    @Operation(summary = "List users (paginated)")
    public ResponseEntity<ApiResponse<PageResponse<UserResponse>>> list(
            @PageableDefault(size = 20) Pageable pageable) {
        var page = userService.findAll(pageable);
        return ResponseEntity.ok(ApiResponse.success(PageResponse.of(page)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update user")
    public ResponseEntity<ApiResponse<UserResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(ApiResponse.success(userService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete user")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
```

---

## 8. Common: ApiResponse

```java
package com.example.app.common;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        ErrorDetail error
) {
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> failure(String code, String message) {
        return new ApiResponse<>(false, null, new ErrorDetail(code, message));
    }

    public record ErrorDetail(String code, String message) {}
}
```

---

## Quick Checklist — New Feature (CRUD)

```
□  domain/{module}/{Entity}.java
□  db/migration/V{n}__{create_table}.sql
□  repository/{module}/{Entity}Repository.java
□  service/{module}/{Name}Service.java            (interface)
□  service/{module}/{Name}ServiceImpl.java        (@Service @Transactional)
□  web/{module}/dto/{Action}{Name}Request.java    (record + validation)
□  web/{module}/dto/{Name}Response.java           (record)
□  web/{module}/mapper/{Name}Mapper.java          (MapStruct)
□  web/{module}/{Name}Controller.java             (@RestController)
□  exception/{Name}NotFoundException.java
□  test/.../{Name}ServiceImplTest.java
```