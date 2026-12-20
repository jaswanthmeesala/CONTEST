package com.cartpool.pool;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface PoolRepository extends Repository<OrderPool, UUID> {
    Optional<OrderPool> findById(UUID id);
    OrderPool save(OrderPool pool);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from OrderPool p where p.id = :id")
    Optional<OrderPool> lockById(UUID id);
}
