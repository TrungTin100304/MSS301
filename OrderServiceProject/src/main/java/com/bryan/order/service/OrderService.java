package com.bryan.order.service;

import com.bryan.order.dto.OrderDTO;
import com.bryan.order.dto.OrderResponseDTO;

import java.util.List;

public interface OrderService {
    OrderResponseDTO createOrder(OrderDTO orderDTO);

    List<OrderResponseDTO> getAllOrders();

    OrderResponseDTO getOrderById(Long id);
}
