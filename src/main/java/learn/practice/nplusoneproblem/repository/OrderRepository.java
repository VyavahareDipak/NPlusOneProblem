package learn.practice.nplusoneproblem.repository;

import learn.practice.nplusoneproblem.DTO.OrderResponse;
import learn.practice.nplusoneproblem.entity.Order;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order ,Long> {

    //We can tell Hibernate to fetch orders and their customers together using JPQL.
    @Query("SELECT o FROM Order o JOIN FETCH o.customer")
    List<Order> fetchAllWithoutNplusOneJoinFetch() ;

    //Instead of writing JPQL manually, you can use @EntityGraph.
    @EntityGraph(attributePaths = {"customer"})
    List<Order> findAll() ;

    //DTO Projection: Now Hibernate directly creates DTO objects from the query result.
    @Query("SELECT new learn.practice.nplusoneproblem.DTO.OrderResponse(" +
            "o.id," +
            " c.name ," +
            " o.amount" +
            ")" +
            "FROM Order o " +
            "JOIN o.customer c")
    List<OrderResponse> fetchAllWithoutNplusOneDTOProjection() ;

}
