package com.gathercart.repository;

import com.gathercart.entity.GroupParticipant;
import com.gathercart.entity.GroupParticipantStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface GroupParticipantRepository extends JpaRepository<GroupParticipant, Long> {

    List<GroupParticipant> findByGroupPurchaseIdAndStatusOrderByPledgedAtDesc(Long groupPurchaseId, GroupParticipantStatus status);

    List<GroupParticipant> findByGroupPurchaseIdInAndStatusInOrderByPledgedAtDesc(
            List<Long> groupPurchaseIds, List<GroupParticipantStatus> statuses);

    Optional<GroupParticipant> findByGroupPurchaseIdAndUserIdAndStatus(Long groupPurchaseId, Long userId, GroupParticipantStatus status);

    Optional<GroupParticipant> findByGroupPurchaseIdAndPhoneAndStatus(Long groupPurchaseId, String phone, GroupParticipantStatus status);

    @Query("SELECT COALESCE(SUM(gp.quantity), 0) FROM GroupParticipant gp WHERE gp.groupPurchase.id = :groupPurchaseId AND gp.phone = :phone AND gp.status IN ('ACTIVE', 'PAYMENT_PENDING', 'PAID')")
    Integer sumQuantityByGroupPurchaseIdAndPhone(@Param("groupPurchaseId") Long groupPurchaseId, @Param("phone") String phone);

    Optional<GroupParticipant> findByCommitmentCode(String commitmentCode);

    List<GroupParticipant> findByUserIdOrderByPledgedAtDesc(Long userId);

    List<GroupParticipant> findByUserIdAndStatusNotOrderByPledgedAtDesc(Long userId, GroupParticipantStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT gp FROM GroupParticipant gp WHERE gp.id = :id")
    Optional<GroupParticipant> findByIdWithLock(@Param("id") Long id);
}
