package com.gathercart.repository;

import com.gathercart.entity.GroupPurchase;
import com.gathercart.entity.GroupPurchaseStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GroupPurchaseRepository extends JpaRepository<GroupPurchase, Long>, JpaSpecificationExecutor<GroupPurchase> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT gp FROM GroupPurchase gp WHERE gp.id = :id")
    Optional<GroupPurchase> findByIdWithLock(@Param("id") Long id);

    Optional<GroupPurchase> findByBatchCode(String batchCode);

    List<GroupPurchase> findByProductIdAndStatus(Long productId, GroupPurchaseStatus status);

    @Query("SELECT gp FROM GroupPurchase gp WHERE gp.product.id = :productId AND gp.status = 'OPEN' AND gp.deadline > CURRENT_TIMESTAMP ORDER BY gp.createdAt DESC")
    List<GroupPurchase> findActiveByProductId(@Param("productId") Long productId);

    @Query("SELECT gp FROM GroupPurchase gp WHERE gp.product.id IN :productIds AND gp.status = 'OPEN' AND gp.deadline > CURRENT_TIMESTAMP ORDER BY gp.createdAt DESC")
    List<GroupPurchase> findActiveByProductIds(@Param("productIds") List<Long> productIds);

    @Override
    @EntityGraph(attributePaths = {"product", "product.category"})
    Page<GroupPurchase> findAll(Specification<GroupPurchase> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"product", "product.category"})
    Page<GroupPurchase> findByStatus(GroupPurchaseStatus status, Pageable pageable);
}
