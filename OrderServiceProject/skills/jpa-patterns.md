# patterns/jpa-patterns.md

JPA + Hibernate patterns for Spring Boot 3 / Java 21.  
This is where most production bugs originate — read carefully.

---

## 1. Transaction Rules

### Always annotate ServiceImpl at class level

```java
@Service
@Transactional          // default: readOnly=false, propagation=REQUIRED
public class OrderServiceImpl implements OrderService {

    @Override
    @Transactional(readOnly = true)   // OVERRIDE for all read methods
    public OrderResponse findById(Long id) { ... }

    @Override
    // inherits class-level @Transactional — writable
    public OrderResponse create(CreateOrderRequest request) { ... }
}
```

**Why `readOnly = true` on reads matters:**
- Hibernate skips dirty checking → faster
- Some JDBC drivers route to read replica automatically
- Prevents accidental writes in read paths

### `@Transactional` does NOT work on:
```java
// BROKEN — private method, Spring proxy can't intercept
@Transactional
private void doSomethingInternal() { ... }

// BROKEN — self-call bypasses proxy
public void outer() {
    this.inner();   // @Transactional on inner() is ignored!
}

// FIX — move internal logic to a separate @Service, or inject self via ApplicationContext
```

### Propagation cheat sheet

| Propagation | Behavior |
|-------------|---------|
| `REQUIRED` (default) | Join existing tx; create new if none |
| `REQUIRES_NEW` | Always create new tx; suspend existing |
| `SUPPORTS` | Use tx if exists; proceed without if none |
| `NEVER` | Throw if tx exists |
| `MANDATORY` | Throw if NO tx exists |

Use `REQUIRES_NEW` for audit logs or notification sends that must commit independently.

---

## 2. N+1 Query Problem

### What it is

```java
// This fires 1 query for orders, then N queries for each order's items
List<Order> orders = orderRepository.findAll();
orders.forEach(o -> o.getItems().size());  // triggers N lazy loads
```

### Detection
- Enable SQL logging in dev: `spring.jpa.show-sql=true` + `logging.level.org.hibernate.SQL=DEBUG`
- Watch for repeated identical queries with different IDs in logs
- Use Hibernate Statistics: `spring.jpa.properties.hibernate.generate_statistics=true`

### Fix 1 — JPQL JOIN FETCH (preferred for specific queries)

```java
// Repository
@Query("SELECT o FROM Order o LEFT JOIN FETCH o.items WHERE o.userId = :userId")
List<Order> findByUserIdWithItems(@Param("userId") Long userId);
```

### Fix 2 — `@EntityGraph` (reusable, non-JPQL)

```java
// On entity
@Entity
@NamedEntityGraph(
    name = "Order.withItems",
    attributeNodes = @NamedAttributeNode("items")
)
public class Order { ... }

// On repository method
@EntityGraph(value = "Order.withItems")
List<Order> findAllByUserId(Long userId);
```

### Fix 3 — `@BatchSize` (bulk loads, not join)

```java
// On the collection — loads in batches of 30 instead of 1-by-1
@OneToMany(mappedBy = "order")
@BatchSize(size = 30)
private List<OrderItem> items;
```

**Rule:** Use JOIN FETCH or EntityGraph when you know you need the association. Use BatchSize as a safety net on collections.  
**Never** change `FetchType.LAZY` → `EAGER` globally — it creates hidden N+1s.

---

## 3. LazyInitializationException

### Cause
Accessing a lazy-loaded collection **outside** a transaction (the Session is closed).

```java
// Service (transaction ends here)
public OrderResponse getOrder(Long id) {
    Order order = repo.findById(id).orElseThrow();
    return mapper.toResponse(order);   // if mapper accesses order.items → BOOM
}
```

### Solutions

**Option A — Load eagerly in the query (best)**
```java
@Query("SELECT o FROM Order o LEFT JOIN FETCH o.items WHERE o.id = :id")
Optional<Order> findByIdWithItems(@Param("id") Long id);
```

**Option B — Use `@Transactional(readOnly=true)` in service and keep all access in-transaction**

**Option C — Configure Hibernate `enable_lazy_load_no_trans` (last resort, hides bugs)**
```yaml
# application.yml — only for legacy migration, not for new code
spring.jpa.properties.hibernate.enable_lazy_load_no_trans: true
```

---

## 4. Relationship Mapping

### @OneToMany / @ManyToOne (the most common)

```java
// Parent
@OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
private List<OrderItem> items = new ArrayList<>();

// Child — owns the FK
@ManyToOne(fetch = FetchType.LAZY)
@JoinColumn(name = "order_id", nullable = false)
private Order order;
```

**Rules:**
- FK lives on `@ManyToOne` side (child)
- `cascade = ALL` + `orphanRemoval = true` for "composed" relationships (items owned by order)
- Always initialize collections: `= new ArrayList<>()` — prevents NPE on new entities
- `fetch = FetchType.LAZY` on all relationships by default

### Bidirectional sync helper

```java
// In parent entity — keep both sides in sync
public void addItem(OrderItem item) {
    items.add(item);
    item.setOrder(this);
}

public void removeItem(OrderItem item) {
    items.remove(item);
    item.setOrder(null);
}
```

### @ManyToMany

```java
// Use a join entity instead of @ManyToMany when you need extra columns on the join table
// @ManyToMany is fine for pure association tables with no extra data

@ManyToMany
@JoinTable(
    name = "user_roles",
    joinColumns = @JoinColumn(name = "user_id"),
    inverseJoinColumns = @JoinColumn(name = "role_id")
)
private Set<Role> roles = new HashSet<>();
```

---

## 5. Dirty Checking

Hibernate automatically detects changes to managed entities within a transaction.

```java
@Transactional
public UserResponse update(Long id, UpdateUserRequest request) {
    User user = repo.findById(id).orElseThrow();
    user.setEmail(request.email());         // entity is managed
    // NO save() needed — Hibernate generates UPDATE on transaction commit
    return mapper.toResponse(user);
}
```

**Anti-pattern:** calling `save()` unnecessarily on already-managed entities causes redundant queries.

---

## 6. Pagination Best Practices

```java
// Service
@Transactional(readOnly = true)
public Page<OrderResponse> findAll(Pageable pageable) {
    // Validate max page size to prevent abuse
    int safeSize = Math.min(pageable.getPageSize(), 100);
    Pageable safe = PageRequest.of(
        pageable.getPageNumber(),
        safeSize,
        pageable.getSortOr(Sort.by("createdAt").descending())
    );
    return repo.findAll(safe).map(mapper::toResponse);
}
```

**Pagination + JOIN FETCH warning:**  
Hibernate cannot apply `LIMIT` at SQL level when using `JOIN FETCH` on collections  
→ it loads all records into memory and paginates in Java (HHH90003004 warning).

Fix: Use a **count query** + separate data query, or use `@EntityGraph` with `countQuery`:
```java
@Query(
    value = "SELECT o FROM Order o LEFT JOIN FETCH o.items WHERE o.userId = :userId",
    countQuery = "SELECT COUNT(o) FROM Order o WHERE o.userId = :userId"
)
Page<Order> findByUserIdWithItems(@Param("userId") Long userId, Pageable pageable);
```

---

## 7. Query Naming Conventions

| Spring Data method | SQL equivalent |
|-------------------|---------------|
| `findBy{Field}` | `WHERE field = ?` |
| `findBy{Field}In` | `WHERE field IN (?)` |
| `findBy{Field}Like` | `WHERE field LIKE ?` |
| `findBy{Field}Between` | `WHERE field BETWEEN ? AND ?` |
| `findAllBy{Field}OrderBy{Other}Desc` | `WHERE field = ? ORDER BY other DESC` |
| `existsBy{Field}` | `SELECT EXISTS(...)` |
| `countBy{Field}` | `SELECT COUNT(*)` |
| `deleteBy{Field}` | `DELETE WHERE field = ?` (needs `@Transactional`) |

If a method name becomes too long or the query is complex → use `@Query(JPQL)`.  
If JPQL cannot express it (window functions, CTEs, etc.) → use `@Query(nativeQuery = true)`.

---

## 8. Auditing Setup

```java
// config/JpaConfig.java
@Configuration
@EnableJpaAuditing
public class JpaConfig {}

// Entity base class (optional, use for DRY)
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {
    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;
}

// Entity
public class User extends BaseEntity { ... }
```

---

## 9. Common JPA Pitfalls Checklist

```
□  No @Data on entities
□  All collections initialized (= new ArrayList<>() / new HashSet<>())
□  All @ManyToOne / @OneToOne use FetchType.LAZY
□  @Transactional(readOnly=true) on all read service methods
□  @Transactional NOT on private methods
□  No self-calls expecting @Transactional to work
□  JOIN FETCH / @EntityGraph for known association loads
□  Page+JOIN FETCH uses separate countQuery
□  @EqualsAndHashCode only on PK (entities in Sets)
□  Enum columns use EnumType.STRING
```