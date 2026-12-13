package learn.practice.nplusoneproblem.DTO;

public record OrderResponse (

    Long orderId,
    String customerName,
    Double totalAmount
){}
