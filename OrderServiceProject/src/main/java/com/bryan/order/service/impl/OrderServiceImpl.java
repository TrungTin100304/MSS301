package com.bryan.order.service.impl;

import com.bryan.order.client.AccountClient;
import com.bryan.order.client.OrchidClient;
import com.bryan.order.dto.OrchidDTO;
import com.bryan.order.dto.OrderDTO;
import com.bryan.order.dto.OrderDetailDTO;
import com.bryan.order.dto.OrderResponseDTO;
import com.bryan.order.entity.Order;
import com.bryan.order.entity.OrderDetail;
import com.bryan.order.repository.OrderRepository;
import com.bryan.order.service.OrderService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final AccountClient accountClient;
    private final OrchidClient orchidClient;

    @Override
    @Transactional
    public OrderResponseDTO createOrder(OrderDTO orderDTO) {
        Integer accountIdInt = orderDTO.getAccountId().intValue();
        Boolean exists = accountClient.existsAccount(accountIdInt);
        if (exists == null || !exists) {
            throw new RuntimeException("Account not found with id: " + orderDTO.getAccountId());
        }

        Order order = new Order();
        order.setAccountId(orderDTO.getAccountId());
        order.setOrderDate(new Timestamp(System.currentTimeMillis()));
        order.setOrderStatus(orderDTO.getOrderStatus() != null ? orderDTO.getOrderStatus() : "PENDING");

        double total = 0.0;
        List<OrderDetail> details = new ArrayList<>();
        for (OrderDetailDTO d : orderDTO.getDetails()) {
            OrchidDTO orchid = orchidClient.getOrchid(d.getOrchidId());
            if (orchid.getStockQuantity() < d.getQuantity()) {
                throw new RuntimeException("Insufficient stock for orchid id: " + d.getOrchidId());
            }

            OrchidDTO updated = orchidClient.decrementStock(d.getOrchidId(), d.getQuantity());

            OrderDetail detail = new OrderDetail();
            detail.setOrchidId(d.getOrchidId());
            detail.setQuantity(d.getQuantity());
            detail.setPrice(updated.getPrice());
            details.add(detail);

            total += updated.getPrice() * d.getQuantity();
        }

        order.setOrderDetails(details);
        order.setTotalAmount(total);

        Order saved = orderRepository.save(order);
        return toResponseDTO(saved);
    }

    @Override
    public List<OrderResponseDTO> getAllOrders() {
        return orderRepository.findAll().stream().map(this::toResponseDTO).toList();
    }

    @Override
    public OrderResponseDTO getOrderById(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + id));
        return toResponseDTO(order);
    }

    private OrderResponseDTO toResponseDTO(Order order) {
        List<OrderDetailDTO> details = order.getOrderDetails().stream()
                .map(d -> new OrderDetailDTO(d.getOrchidId(), d.getQuantity()))
                .toList();
        return new OrderResponseDTO(
                order.getId(),
                order.getOrderDate(),
                order.getTotalAmount(),
                order.getAccountId(),
                order.getOrderStatus(),
                details
        );
    }
}
