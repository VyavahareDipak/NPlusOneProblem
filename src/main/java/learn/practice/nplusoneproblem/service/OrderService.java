package learn.practice.nplusoneproblem.service;

import learn.practice.nplusoneproblem.DTO.OrderResponse;
import learn.practice.nplusoneproblem.entity.Order;
import learn.practice.nplusoneproblem.repository.OrderRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service

public class OrderService {

    private final OrderRepository orderRepository;


    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public List<OrderResponse> getAllOrders(){

        List<Order> orders = orderRepository.findAll();

        return orders.stream()
                .map(order -> new OrderResponse(order.getId(),order.getCustomer().getName(),order.getAmount()))
                .toList() ;
    }

    public List<OrderResponse> getAllOrdersWithoutNplusOneJoinFetch(){
        List<Order> orders = orderRepository.fetchAllWithoutNplusOneJoinFetch();

        return orders.stream()
                .map(order -> new OrderResponse(order.getId(),order.getCustomer().getName(),order.getAmount()))
                .toList() ;
    }

    public List<OrderResponse> getAllOrdersWithoutNplusOneEntityGraph(){
        List<Order> orders = orderRepository.findAll();
        return orders.stream()
                .map(order -> new OrderResponse(order.getId(),order.getCustomer().getName(),order.getAmount()))
                .toList() ;
    }

    public List<OrderResponse> fetchAllWithoutNplusOneDTOProjection(){
        return orderRepository.fetchAllWithoutNplusOneDTOProjection();
    }

}
