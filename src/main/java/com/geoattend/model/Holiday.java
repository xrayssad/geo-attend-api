package com.geoattend.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/** Public holiday: nobody is marked absent on these dates. */
@Entity
@Table(name = "holidays")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Holiday {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private LocalDate date;

    @Column(nullable = false, length = 100)
    private String name;
}
