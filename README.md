# Spring Data JPA – Understanding and Solving the N+1 Query Problem

A practical demonstration of the **N+1 Query Problem** in Spring Boot using Spring Data JPA and Hibernate.

This project demonstrates how inefficient entity fetching can generate unnecessary database queries, how to detect the problem using integration tests, and how to optimize database access using different fetching strategies.

---

## Table of Contents

1. [What is the N+1 Query Problem?](#1-what-is-the-n1-query-problem)
2. [Project Scenario](#2-project-scenario)
3. [How to Reproduce N+1](#3-how-to-reproduce-n1)
4. [How to Detect N+1 Using Tests](#4-how-to-detect-n1-using-tests)
5. [Solutions to N+1](#5-solutions-to-n1)
    - JOIN FETCH
    - @EntityGraph
    - DTO Projection

6. [JOIN vs JOIN FETCH](#6-join-vs-join-fetch)
7. [Problems with JOIN FETCH](#7-problems-with-join-fetch)
    - Multiple Collection Fetching
    - Cartesian Multiplication
    - Pagination Issues
8. [Best Practices](#8-best-practices)
9. [Key Takeaways](#9-key-takeaways)

---

# 1. What is the N+1 Query Problem?

The N+1 Query Problem is a database performance issue that occurs when an application executes:

- **1 query** to fetch a collection of parent entities.
- **N additional queries** to fetch associated entities individually.

Instead of fetching the required data efficiently, Hibernate executes multiple unnecessary SQL queries.

### Example

Suppose we have 5 orders, and each order belongs to a different customer.

Our requirement is to fetch all orders along with their customer names.

Without an optimized fetching strategy:

```sql
-- Query 1: Fetch all orders
SELECT * FROM orders;

-- Query 2: Fetch customer for order 1
SELECT * FROM customers WHERE id = 1;

-- Query 3: Fetch customer for order 2
SELECT * FROM customers WHERE id = 2;

-- Query 4: Fetch customer for order 3
SELECT * FROM customers WHERE id = 3;

-- Query 5: Fetch customer for order 4
SELECT * FROM customers WHERE id = 4;

-- Query 6: Fetch customer for order 5
SELECT * FROM customers WHERE id = 5;
```

**Total queries = 1 + N = 1 + 5 = 6**

As the number of orders increases, the number of database round trips can increase significantly.

### Why does it happen?

Consider this entity relationship:

```text
Customer (1) -------- (*) Order

Customer
  |
  |-- id
  |-- name
  |
  |-- List<Order>

Order
  |
  |-- id
  |-- totalAmount
  |
  |-- Customer
```

When we access a LAZY association, Hibernate loads the associated entity when it is first accessed.

If this happens inside a loop, Hibernate may execute an additional SELECT for every distinct associated entity that needs initialization.

```java
List<Order> orders = orderRepository.findAll();

orders.forEach(order -> {
    System.out.println(order.getCustomer().getName());
});
```

The line:

```java
order.getCustomer().getName()
```

can trigger additional database queries.

**Important:** N is not always the number of parent records. It depends on the number of distinct associated entities that Hibernate needs to load.

---

# 2. Project Scenario

We are implementing a simple e-commerce order management system.

### Entity Relationships

**Customer.java**

```java
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @OneToMany(mappedBy = "customer")
    private List<Order> orders = new ArrayList<>();
}
```

**Order.java**

```java
@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Double totalAmount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;
}
```

### API Requirement

Create an API that returns all orders with their customer names.

```http
GET /api/orders
```

Expected response:

```json
[
  {
    "orderId": 1,
    "customerName": "Rahul",
    "totalAmount": 2500.0
  },
  {
    "orderId": 2,
    "customerName": "Amit",
    "totalAmount": 1500.0
  }
]
```

---

# 3. How to Reproduce N+1

### Step 1: Fetch all orders

```java
List<Order> orders = orderRepository.findAll();
```

Repository:

```java
public interface OrderRepository
        extends JpaRepository<Order, Long> {
}
```

### Step 2: Access customer details

```java
@Transactional(readOnly = true)
public List<OrderResponse> getAllOrders() {

    List<Order> orders = orderRepository.findAll();

    return orders.stream()
            .map(order -> new OrderResponse(
                    order.getId(),
                    order.getCustomer().getName(),
                    order.getTotalAmount()
            ))
            .toList();
}
```

### Step 3: Enable Hibernate SQL logging

Add the following properties to `application.properties`:

```properties
spring.jpa.show-sql=true

spring.jpa.properties.hibernate.format_sql=true

spring.jpa.properties.hibernate.use_sql_comments=true

logging.level.org.hibernate.SQL=DEBUG

logging.level.org.hibernate.orm.jdbc.bind=TRACE
```

Disable Open Session in View to keep database access within service transactions:

```properties
spring.jpa.open-in-view=false
```

### Step 4: Execute the API

```http
GET http://localhost:8080/api/orders
```

Observe the SQL logs.

You should see:

```text
SELECT * FROM orders;

SELECT * FROM customers WHERE id = 1;
SELECT * FROM customers WHERE id = 2;
SELECT * FROM customers WHERE id = 3;
SELECT * FROM customers WHERE id = 4;
SELECT * FROM customers WHERE id = 5;
```

**Result: 6 SELECT queries for 5 orders.**

N+1 successfully reproduced!

---

# 4. How to Detect N+1 Using Tests

Reading SQL logs manually is useful during development, but in real applications, we should also detect query-count regressions automatically.

Hibernate provides a Statistics API to monitor SQL statement execution.

### Step 1: Enable Hibernate Statistics

```properties
spring.jpa.properties.hibernate.generate_statistics=true
```

### Step 2: Create an integration test

We use:

- JUnit 5
- Spring Boot Test
- Hibernate Statistics
- EntityManager
- Real JPA persistence operations

**OrderServiceIntegrationTest.java**

```java
@SpringBootTest
@Transactional
class OrderServiceIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void setUp() {

        statistics = entityManagerFactory
                .unwrap(SessionFactory.class)
                .getStatistics();

        statistics.clear();

        // Insert 5 customers and 5 orders
        for (int i = 1; i <= 5; i++) {

            Customer customer = new Customer();
            customer.setName("Customer " + i);

            entityManager.persist(customer);

            Order order = new Order();
            order.setTotalAmount(1000.0 * i);
            order.setCustomer(customer);

            entityManager.persist(order);
        }

        // Execute pending SQL statements
        entityManager.flush();

        // Clear first-level cache
        entityManager.clear();

        // Exclude setup queries from measurement
        statistics.clear();
    }

    @Test
    void shouldFetchOrdersWithoutNPlusOne() {

        // Execute service method
        List<OrderResponse> responses =
                orderService.getAllOrders();

        // Verify response
        assertNotNull(responses);
        assertEquals(5, responses.size());

        assertEquals(
                "Customer 1",
                responses.get(0).customerName()
        );

        // Verify SQL query count
        long queryCount =
                statistics.getPrepareStatementCount();

        System.out.println(
                "Total SQL statements: " + queryCount
        );

        assertEquals(
                1,
                queryCount,
                "N+1 problem detected!"
        );
    }
}
```

### Step 3: Run the test

```bash
mvn test -Dtest=OrderServiceIntegrationTest
```

### Expected Results

**Without optimization:**

```text
Total SQL statements: 6

Expected: 1
Actual:   6

TEST FAILED
```

**With JOIN FETCH:**

```text
Total SQL statements: 1

Expected: 1
Actual:   1

TEST PASSED
```

**Why do we use flush() and clear()?**

| Method | Purpose |
|---|---|
| flush() | Executes pending SQL statements |
| clear() | Clears the first-level persistence context |
| statistics.clear() | Resets Hibernate query statistics |

This ensures that the test measures actual database fetching rather than returning entities already available in the persistence context.

**Testing note:** The example assumes the service executes exactly one SQL statement after optimization. For production test suites, isolate the measured operation and account for count queries, setup queries, and any other SQL statements. Use a fresh persistence context before measuring.

---

# 5. Solutions to N+1

There are multiple ways to solve or reduce the N+1 problem.

## Solution 1: JOIN FETCH

JOIN FETCH instructs Hibernate to fetch the associated entity along with the parent entity using a fetch join.

### Repository

```java
public interface OrderRepository
        extends JpaRepository<Order, Long> {

    @Query("""
        SELECT o
        FROM Order o
        JOIN FETCH o.customer
    """)
    List<Order> findAllWithCustomer();
}
```

### Service

```java
@Transactional(readOnly = true)
public List<OrderResponse> getAllOrders() {

    List<Order> orders =
            orderRepository.findAllWithCustomer();

    return orders.stream()
            .map(order -> new OrderResponse(
                    order.getId(),
                    order.getCustomer().getName(),
                    order.getTotalAmount()
            ))
            .toList();
}
```

### Generated SQL

```sql
SELECT
    o.id,
    o.total_amount,
    o.customer_id,
    c.id,
    c.name
FROM orders o
JOIN customers c
    ON o.customer_id = c.id;
```

**Result: One SELECT query instead of 1 + N queries.**

The customer association is initialized as part of the fetch operation.

---

## Solution 2: @EntityGraph

@EntityGraph is a JPA feature that allows us to define which entity relationships should be fetched for a particular repository query.

Instead of writing custom JPQL with JOIN FETCH, we specify the required associations.

### Repository

```java
public interface OrderRepository
        extends JpaRepository<Order, Long> {

    @EntityGraph(attributePaths = {"customer"})
    List<Order> findAll();
}
```

### Service

```java
List<Order> orders = orderRepository.findAll();
```

Hibernate fetches the customer association according to the entity graph.

### Nested EntityGraph

Suppose:

```text
Order
  |
  |-- Customer
         |
         |-- Address
```

We can fetch nested associations:

```java
@EntityGraph(
    attributePaths = {
        "customer",
        "customer.address"
    }
)
List<Order> findAll();
```

**Advantages:**

- Cleaner repository code.
- No need to write custom fetch-join JPQL.
- Easy to define nested fetch requirements.
- Different fetching plans can be used for different use cases.

Note: EntityGraph specifies the fetch plan, not a guaranteed SQL execution strategy. Hibernate decides how to implement it.

---

## Solution 3: DTO Projection

DTO Projection means fetching only the required fields instead of loading complete entity objects.

Imagine an Order entity contains:

```text
Order
  - id
  - totalAmount
  - status
  - createdDate
  - customer
  - orderItems
```

But our API only needs:

```text
orderId
customerName
totalAmount
```

We don't need to load the entire entity graph.

### DTO

```java
public record OrderResponse(
    Long orderId,
    String customerName,
    Double totalAmount
) {}
```

### Repository

```java
@Query("""
    SELECT new learn.practice.nplusoneproblem.dto.OrderResponse(
        o.id,
        c.name,
        o.totalAmount
    )
    FROM Order o
    JOIN o.customer c
""")
List<OrderResponse> findAllOrderResponses();
```

### Service

```java
@Transactional(readOnly = true)
public List<OrderResponse> getAllOrders() {

    return orderRepository.findAllOrderResponses();
}
```

### Generated SQL

```sql
SELECT
    o.id,
    c.name,
    o.total_amount
FROM orders o
JOIN customers c
    ON o.customer_id = c.id;
```

**Advantages:**

1. Fetches only required columns.
2. Avoids unnecessary entity hydration.
3. Prevents lazy-loading problems for the projected data.
4. Reduces memory usage.
5. Ideal for read-heavy APIs, reports and dashboards.

---

## Solution 4: Hibernate Batch Fetching

Batch fetching is a Hibernate optimization that groups multiple lazy-loaded entities into fewer SQL queries using an IN clause.

### Without Batch Fetching

```sql
SELECT * FROM orders;

SELECT * FROM customers WHERE id = 1;
SELECT * FROM customers WHERE id = 2;
SELECT * FROM customers WHERE id = 3;
SELECT * FROM customers WHERE id = 4;
SELECT * FROM customers WHERE id = 5;
```

Total: 6 queries.

### Enable Batch Fetching

In application.properties:

```properties
spring.jpa.properties.hibernate.default_batch_fetch_size=10
```

Now Hibernate can fetch multiple associated customers together.

```sql
SELECT * FROM orders;

SELECT *
FROM customers
WHERE id IN (1, 2, 3, 4, 5);
```

Total: 2 queries in this example.

You can also configure batch size on an entity:

```java
@Entity
@BatchSize(size = 10)
public class Customer {

    // fields
}
```

**When to use Batch Fetching?**

- When JOIN FETCH isn't suitable.
- When working with large lazy-loaded collections.
- When you want to reduce database round trips.
- When you want to preserve lazy-loading behavior.

Batch fetching reduces the number of queries, but doesn't guarantee a single query.

---

# 6. JOIN vs JOIN FETCH

Both are used to join entities, but their purposes are different.

### JOIN

JOIN combines entities for query purposes, such as filtering or searching.

```java
@Query("""
    SELECT o
    FROM Order o
    JOIN o.customer c
    WHERE c.name = 'Rahul'
""")
List<Order> findOrdersByCustomerName();
```

The customer is used in the query condition, but the association isn't necessarily initialized.

Accessing the customer later can trigger another SELECT.

### JOIN FETCH

JOIN FETCH combines entities and instructs Hibernate to initialize the specified association.

```java
@Query("""
    SELECT o
    FROM Order o
    JOIN FETCH o.customer
""")
List<Order> findAllWithCustomer();
```

The customer association is initialized as part of the fetch operation.

### Difference

| JOIN | JOIN FETCH |
|---|---|
| Used for filtering and querying | Used for fetching associations |
| Doesn't initialize association by itself | Initializes association |
| Can lead to additional SELECT queries | Helps prevent N+1 |
| Can be used with DTO projections | Used with entity fetching |

**Interview takeaway:** JOIN combines data for query purposes, whereas JOIN FETCH also tells Hibernate to initialize the specified entity relationship.

---

# 7. Problems with JOIN FETCH

JOIN FETCH is powerful, but using it everywhere can introduce other performance problems.

## 7.1 Multiple Collection Fetching

Consider this entity relationship:

```text
Customer
  |
  |-- List<Order>
  |
  |-- List<Address>
```

Suppose Customer Rahul has:

- 2 orders.
- 3 addresses.

Now execute:

```java
@Query("""
    SELECT c
    FROM Customer c
    JOIN FETCH c.orders
    JOIN FETCH c.addresses
""")
List<Customer> findAllCustomers();
```

Hibernate generates SQL similar to:

```sql
SELECT *
FROM customers c
JOIN orders o
    ON c.id = o.customer_id
JOIN addresses a
    ON c.id = a.customer_id;
```

The result becomes:

| Customer | Order | Address |
|---|---|---|
| Rahul | Order 1 | Address 1 |
| Rahul | Order 1 | Address 2 |
| Rahul | Order 1 | Address 3 |
| Rahul | Order 2 | Address 1 |
| Rahul | Order 2 | Address 2 |
| Rahul | Order 2 | Address 3 |

One customer generates:

```text
2 Orders × 3 Addresses = 6 SQL rows
```

This is called **Cartesian multiplication**.

### Why is it problematic?

- More rows are transferred from the database.
- More data needs to be processed by Hibernate.
- Memory consumption increases.
- Query performance can degrade with large collections.

### What about DISTINCT?

We can write:

```java
@Query("""
    SELECT DISTINCT c
    FROM Customer c
    JOIN FETCH c.orders
    JOIN FETCH c.addresses
""")
List<Customer> findAllCustomers();
```

In Hibernate 6, duplicate root entity references from fetch joins are automatically removed from entity query results.

However, DISTINCT does not eliminate the underlying SQL row multiplication when different child combinations exist.

**Important:** Fetching multiple List-based collection associations can also result in `MultipleBagFetchException` when Hibernate treats them as bags.

### Recommended alternatives

- Fetch one collection using JOIN FETCH.
- Use separate queries for other collections.
- Use DTO projections for read operations.
- Use Hibernate batch fetching.
- Avoid fetching unnecessary collections.

---

## 7.2 Pagination with Collection JOIN FETCH

This is one of the most important JOIN FETCH limitations.

Imagine our requirement:

Display 10 customers per page along with all their orders.

You might try:

```java
@Query("""
    SELECT c
    FROM Customer c
    LEFT JOIN FETCH c.orders
""")
Page<Customer> findAllCustomers(Pageable pageable);
```

### Why is this problematic?

Suppose:

```text
Customer 1 -> 5 Orders
Customer 2 -> 10 Orders
Customer 3 -> 3 Orders
```

The JOIN generates multiple rows for each customer.

Now imagine applying:

```sql
SELECT *
FROM customers c
LEFT JOIN orders o
    ON c.id = o.customer_id
LIMIT 10 OFFSET 0;
```

The database applies LIMIT to the joined rows, not to distinct customers.

This can result in incomplete collections or incorrect root-entity pagination.

### What does Hibernate do?

Hibernate often handles pagination with collection fetch joins by retrieving the matching joined rows and applying pagination in memory.

This can cause:

- Large result sets.
- High memory consumption.
- Slow API responses.
- Increased database load.

### Detect this issue

Enable:

```properties
spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true
```

Hibernate will throw an exception instead of silently performing potentially expensive in-memory pagination.

### Recommended Solution: Two-Query Approach

**Query 1: Fetch paginated customer IDs**

```java
@Query(
    value = """
        SELECT c.id
        FROM Customer c
        ORDER BY c.id
    """,
    countQuery = """
        SELECT COUNT(c)
        FROM Customer c
    """
)
Page<Long> findCustomerIds(Pageable pageable);
```

**Query 2: Fetch customers with orders**

```java
@Query("""
    SELECT DISTINCT c
    FROM Customer c
    LEFT JOIN FETCH c.orders
    WHERE c.id IN :ids
""")
List<Customer> findCustomersWithOrders(
    @Param("ids") List<Long> ids
);
```

**Service**

```java
@Transactional(readOnly = true)
public List<Customer> getCustomers(Pageable pageable) {

    Page<Long> page =
            customerRepository.findCustomerIds(pageable);

    if (page.isEmpty()) {
        return List.of();
    }

    List<Customer> customers =
            customerRepository.findCustomersWithOrders(
                    page.getContent()
            );

    Map<Long, Customer> customerMap =
            customers.stream().collect(
                    Collectors.toMap(
                            Customer::getId,
                            Function.identity()
                    )
            );

    // Preserve pagination order
    return page.getContent().stream()
            .map(customerMap::get)
            .toList();
}
```

### How does this solve the problem?

```text
Request: Page 1, Size 10

       |
       v

Query 1: Fetch 10 Customer IDs
       |
       v

Query 2: Fetch Customers + Orders
       |
       v

Return 10 Customers with complete Orders
```

The first query handles pagination at the root-entity level. The second query fetches the required collections for those IDs.

If you need a `Page<Customer>` response, retain the original page metadata and construct the final page using the fetched content and original total count.

---

# 8. Best Practices

| Scenario | Recommended approach |
|---|---|
| Fetch entity with one association | JOIN FETCH |
| Define fetching without custom JPQL | @EntityGraph |
| Fetch only selected fields | DTO Projection |
| Many lazy-loaded entities | Batch Fetching |
| Multiple large collections | Separate queries / Batch Fetching |
| Paginated parent entities with collections | Two-query approach |
| Read-heavy APIs | DTO Projection |

### Important Points

1. Don't change every relationship to EAGER just to fix N+1.
2. Prefer LAZY loading for associations and explicitly define fetch requirements.
3. Don't use JOIN FETCH everywhere.
4. Avoid fetching unnecessary collections.
5. Be careful when fetching multiple collections.
6. Avoid collection JOIN FETCH with pagination.
7. Monitor generated SQL queries.
8. Write integration tests to catch query-count regressions.

---

# 9. Key Takeaways

| Concept | Key Point |
|---|---|
| N+1 Problem | One initial query followed by N additional queries |
| LAZY Loading | Loads associations when accessed |
| JOIN | Joins entities for query purposes |
| JOIN FETCH | Joins and initializes entity associations |
| @EntityGraph | Defines a query-specific fetch plan |
| DTO Projection | Fetches only required columns |
| Batch Fetching | Groups lazy loads into fewer queries |
| Cartesian Multiplication | Multiple collection joins multiply result rows |
| Pagination Issue | Pagination over joined collection rows can be incorrect or expensive |

### Final Thought

**Writing a query is easy. Understanding how Hibernate executes that query is what makes you a better backend engineer.**

Don't just optimize the number of queries. Understand the data being fetched, the amount of data transferred, and the execution strategy behind every database operation.

---

### Technologies Used

- Java
- Spring Boot
- Spring Data JPA
- Hibernate ORM
- JUnit 5
- Hibernate Statistics
- PostgreSQL / MySQL

**Learning Objective:** Understand, reproduce, detect, and solve the N+1 Query Problem using practical Spring Boot examples.