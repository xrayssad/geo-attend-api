package com.geoattend.repository;

import com.geoattend.model.Location;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LocationRepository extends JpaRepository<Location, String> {

    List<Location> findByActiveTrueOrderByName();

    List<Location> findAllByOrderByName();
}
