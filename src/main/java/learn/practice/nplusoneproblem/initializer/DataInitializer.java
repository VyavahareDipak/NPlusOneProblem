package learn.practice.nplusoneproblem.initializer;

import learn.practice.nplusoneproblem.entity.Customer;
import learn.practice.nplusoneproblem.entity.Order;
import learn.practice.nplusoneproblem.repository.CustomerRepository;
import learn.practice.nplusoneproblem.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

//@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final CustomerRepository customerRepository ;
    private final OrderRepository orderRepository ;


    @Override
    public void run(String... args) throws Exception {

        for(int i = 0 ; i < 5 ; i++){
            Customer customer = new Customer() ;
            customer.setName("Customer "+ i);

            customer  = customerRepository.save(customer);

            Order order = new Order() ;
            order.setAmount((double) (100 * i));
            order.setCustomer(customer);
            customer.getOrders().add(order);
            orderRepository.save(order);

        }
    }
}
