package com.bryan.orchid.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;

@Entity
@Table(name = "orchids")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Orchid implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "orchid_id")
    private Long orchidId;

    @Column(name = "orchid_name", nullable = false)
    private String orchidName;

    @Column(name = "is_natural")
    private Boolean isNatural;

    @Column(name = "orchid_description")
    private String orchidDescription;

    @Column(name = "price", nullable = false)
    private Double price;

    @Column(name = "url")
    private String url;

    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private Category category;
}
