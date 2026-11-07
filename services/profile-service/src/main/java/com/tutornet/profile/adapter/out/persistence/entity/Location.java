package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "locations")
public class Location {
    @Id
    public UUID id;

    @Column(length = 100)
    public String province;

    @Column(length = 100)
    public String district;
}
