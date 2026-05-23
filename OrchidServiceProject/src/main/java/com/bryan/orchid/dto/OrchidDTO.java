package com.bryan.orchid.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OrchidDTO {
    private Long orchidId;
    private String orchidName;
    private Double price;
    private Integer stockQuantity;
}
