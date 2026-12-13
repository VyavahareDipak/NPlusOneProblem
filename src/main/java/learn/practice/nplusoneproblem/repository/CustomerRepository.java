package learn.practice.nplusoneproblem.repository;

import learn.practice.nplusoneproblem.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<Customer , Long> {

}
