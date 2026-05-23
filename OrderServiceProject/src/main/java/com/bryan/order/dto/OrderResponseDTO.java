package com.bryan.order.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.sql.Timestamp;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrderResponseDTO {
    private Long id;
    private Timestamp orderDate;
    private double totalAmount;
    private Long accountId;
    private String orderStatus;
    private List<OrderDetailDTO> details;
}
