package learn.practice.nplusoneproblem.service;


import learn.practice.nplusoneproblem.entity.Customer;
import learn.practice.nplusoneproblem.entity.Order;
import learn.practice.nplusoneproblem.DTO.OrderResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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

        // Create 5 customers and 5 orders
        for (int i = 1; i <= 5; i++) {

            Customer customer = new Customer();
            customer.setName("Customer " + i);

            entityManager.persist(customer);

            Order order = new Order();
            order.setAmount(1000.0 * i);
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
    void shouldFetchAllOrdersWithoutNPlusOneProblem() {

        // Act
//        List<OrderResponse> responses =
//                orderService.getAllOrders();

//        List<OrderResponse> responses =
//                orderService.getAllOrdersWithoutNplusOneJoinFetch();

//        List<OrderResponse> responses =
//                orderService.getAllOrdersWithoutNplusOneEntityGraph();

        List<OrderResponse> responses =
                orderService.fetchAllWithoutNplusOneDTOProjection();
        // Assert: Correct response
        assertNotNull(responses);
        assertEquals(5, responses.size());

        assertEquals("Customer 1",
                responses.get(0).customerName());

        assertEquals(1000.0,
                responses.get(0).totalAmount());

        // Assert: No N+1 queries
        long queryCount =
                statistics.getPrepareStatementCount();

        System.out.println("Total SQL statements: " + queryCount);

        assertEquals(
                1,
                queryCount,
                "N+1 problem detected! Expected 1 SQL statement."
        );
    }
}
