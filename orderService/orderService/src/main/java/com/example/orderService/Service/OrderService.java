package com.example.orderService.Service;

import com.example.orderService.Models.Order;
import com.example.orderService.Repository.OrderRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepo orderRepository;

    public List<Order> getAllOrders() {
        return orderRepository.findAll();
    }

    public Order getOrderById(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));
    }

    public List<Order> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserId(userId);
    }

    public List<Order> getOrdersByStatus(Order.OrderStatus status) {
        return orderRepository.findByStatus(status);
    }

    public Order placeOrder(Order order) {
        order.setStatus(Order.OrderStatus.PENDING);
        return orderRepository.save(order);
    }

    public Order updateOrderStatus(Long id, Order.OrderStatus status) {
        Order existing = getOrderById(id);
        existing.setStatus(status);
        return orderRepository.save(existing);
    }

    public void cancelOrder(Long id) {
        Order existing = getOrderById(id);
        existing.setStatus(Order.OrderStatus.CANCELLED);
        orderRepository.save(existing);
    }
}

