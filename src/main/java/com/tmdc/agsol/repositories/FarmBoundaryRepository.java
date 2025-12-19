package com.tmdc.agsol.repositories;

import com.tmdc.agsol.models.FarmBoundary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface FarmBoundaryRepository extends JpaRepository<FarmBoundary, UUID> {

}
