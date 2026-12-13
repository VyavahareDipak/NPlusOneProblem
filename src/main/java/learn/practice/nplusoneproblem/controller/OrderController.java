package learn.practice.nplusoneproblem.controller;

import learn.practice.nplusoneproblem.DTO.OrderResponse;
import learn.practice.nplusoneproblem.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/order")
public class OrderController {

    private final OrderService orderService ;


    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public List<OrderResponse> getAllOrders(){
        return orderService.getAllOrders() ;
    }
}

