package com.escale.transit.repository;

import java.util.List;
import java.util.UUID;

import com.escale.transit.entity.ShippingLineFreeTime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShippingLineFreeTimeRepository extends JpaRepository<ShippingLineFreeTime, UUID> {

    List<ShippingLineFreeTime> findAllByOrderByShippingLineAsc();

    boolean existsByShippingLineIgnoreCase(String shippingLine);

    boolean existsByShippingLineIgnoreCaseAndIdNot(String shippingLine, UUID id);
}
