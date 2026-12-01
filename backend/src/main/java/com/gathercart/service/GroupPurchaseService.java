package com.gathercart.service;

import com.gathercart.dto.CreateGroupPurchaseRequest;
import com.gathercart.dto.GroupParticipantResponse;
import com.gathercart.dto.GroupPurchaseResponse;
import com.gathercart.dto.JoinGroupRequest;
import com.gathercart.dto.PageResponse;
import com.gathercart.dto.ProductSummaryResponse;
import com.gathercart.dto.SubmitUtrRequest;
import com.gathercart.entity.GroupParticipant;
import com.gathercart.entity.GroupParticipantStatus;
import com.gathercart.entity.GroupPurchase;
import com.gathercart.entity.GroupPurchaseStatus;
import com.gathercart.entity.Product;
import com.gathercart.exception.BusinessException;
import com.gathercart.exception.ResourceNotFoundException;
import com.gathercart.repository.GroupParticipantRepository;
import com.gathercart.repository.GroupPurchaseRepository;
import com.gathercart.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class GroupPurchaseService {

    private final GroupPurchaseRepository groupPurchaseRepository;
    private final GroupParticipantRepository groupParticipantRepository;
    private final ProductRepository productRepository;
    private final PricingCalculationService pricingCalculationService;

    @Transactional
    public GroupPurchaseResponse createGroupPurchase(CreateGroupPurchaseRequest request) {
        log.info("Creating new group purchase for productId: {}", request.getProductId());

        Product product = productRepository.findById(request.getProductId())
                .orElseThrow(
                        () -> new ResourceNotFoundException("Product not found with ID: " + request.getProductId()));

        String batchCode = "GP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        GroupPurchase groupPurchase = GroupPurchase.builder()
                .batchCode(batchCode)
                .product(product)
                .clusterName(request.getClusterName() != null ? request.getClusterName() : "Community Hub")
                .targetQuantity(request.getTargetQuantity())
                .currentQuantity(0)
                .householdLimit(request.getHouseholdLimit() != null ? request.getHouseholdLimit() : 25)
                .status(GroupPurchaseStatus.OPEN)
                .deadline(request.getDeadline())
                .paymentWindowMins(10)
                .leadOrganiser(request.getLeadOrganiser())
                .hubDropLocation(request.getHubDropLocation())
                .isFreeDelivery(true)
                .participants(new ArrayList<>())
                .build();

        GroupPurchase saved = groupPurchaseRepository.save(groupPurchase);
        log.info("Created group purchase batch {} with ID: {}", saved.getBatchCode(), saved.getId());
        return mapToGroupPurchaseResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<GroupPurchaseResponse> getGroupPurchases(
            GroupPurchaseStatus status,
            String filter,
            Long categoryId,
            Pageable pageable) {
        if (pageable == null) {
            pageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        }

        GroupPurchaseStatus effectiveStatus = status;
        if (effectiveStatus == null && filter != null && !filter.isBlank()) {
            try {
                effectiveStatus = GroupPurchaseStatus.valueOf(filter.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // filter is a text search string, not a status enum
            }
        }

        String lowerTextFilter = (filter != null && !filter.isBlank() && effectiveStatus == null)
                ? filter.trim().toLowerCase()
                : null;

        Page<GroupPurchase> page;
        if (categoryId != null || lowerTextFilter != null) {
            final GroupPurchaseStatus statusFilter = effectiveStatus;
            org.springframework.data.jpa.domain.Specification<GroupPurchase> spec = (root, query, cb) -> {
                var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
                if (statusFilter != null) {
                    predicates.add(cb.equal(root.get("status"), statusFilter));
                }
                if (categoryId != null) {
                    predicates.add(cb.equal(root.get("product").get("category").get("id"), categoryId));
                }
                if (lowerTextFilter != null) {
                    String pattern = "%" + lowerTextFilter + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.get("product").get("name")), pattern),
                            cb.like(cb.lower(root.get("clusterName")), pattern),
                            cb.like(cb.lower(root.get("batchCode")), pattern)
                    ));
                }
                return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
            };
            page = groupPurchaseRepository.findAll(spec, pageable);
        } else if (effectiveStatus != null) {
            page = groupPurchaseRepository.findByStatus(effectiveStatus, pageable);
        } else {
            page = groupPurchaseRepository.findAll(pageable);
        }

        List<GroupPurchase> list = page.getContent();

        List<Long> batchIds = list.stream()
                .map(GroupPurchase::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, List<GroupParticipant>> participantsByBatch = batchIds.isEmpty()
                ? Collections.emptyMap()
                : groupParticipantRepository.findByGroupPurchaseIdInAndStatusInOrderByPledgedAtDesc(
                        batchIds,
                        List.of(GroupParticipantStatus.ACTIVE, GroupParticipantStatus.PAYMENT_PENDING,
                                GroupParticipantStatus.PAID))
                        .stream()
                        .filter(p -> p.getGroupPurchase() != null && p.getGroupPurchase().getId() != null)
                        .collect(Collectors.groupingBy(p -> p.getGroupPurchase().getId()));

        List<GroupPurchaseResponse> responses = list.stream()
                .map(gp -> mapToGroupPurchaseResponse(gp,
                        participantsByBatch.getOrDefault(gp.getId(), Collections.emptyList())))
                .collect(Collectors.toList());

        return PageResponse.from(page, responses);
    }

    @Transactional(readOnly = true)
    public GroupPurchaseResponse getGroupPurchaseById(Long id) {
        GroupPurchase groupPurchase = groupPurchaseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Group purchase not found with ID: " + id));
        return mapToGroupPurchaseResponse(groupPurchase);
    }

    @Transactional
    public GroupPurchaseResponse getActiveGroupByProductId(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with ID: " + productId));

        List<GroupPurchase> activeList = groupPurchaseRepository.findActiveByProductId(productId);
        if (activeList != null && !activeList.isEmpty()) {
            return mapToGroupPurchaseResponse(activeList.get(0));
        }

        // Auto-provision an OPEN batch for active products so group reservations are
        // never blocked
        if (Boolean.TRUE.equals(product.getIsActive())) {
            String autoCode = "HYD-" + product.getId() + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
            GroupPurchase autoBatch = GroupPurchase.builder()
                    .batchCode(autoCode)
                    .product(product)
                    .clusterName("Madhapur, Hyderabad")
                    .targetQuantity(25)
                    .currentQuantity(0)
                    .householdLimit(25)
                    .status(GroupPurchaseStatus.OPEN)
                    .deadline(LocalDateTime.now().plusDays(3))
                    .paymentWindowMins(120)
                    .leadOrganiser("Ananya S. (Cyber Towers Hub)")
                    .hubDropLocation("Madhapur Community Hub – Gate 1, Near Cyber Towers, Hyderabad")
                    .isFreeDelivery(true)
                    .participants(new ArrayList<>())
                    .build();
            GroupPurchase saved = groupPurchaseRepository.save(autoBatch);
            log.info("Auto-provisioned open batch {} for product ID: {}", saved.getBatchCode(), productId);
            return mapToGroupPurchaseResponse(saved);
        }

        throw new ResourceNotFoundException("No active group purchase found for product ID: " + productId);
    }

    @Transactional
    public GroupParticipantResponse joinGroup(Long groupPurchaseId, JoinGroupRequest request) {
        log.info("User/phone {} attempting to join group purchase {}", request.getPhone(), groupPurchaseId);

        // Pessimistic lock
        GroupPurchase groupPurchase = groupPurchaseRepository.findByIdWithLock(groupPurchaseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group purchase not found with ID: " + groupPurchaseId));

        if (groupPurchase.getStatus() != GroupPurchaseStatus.OPEN) {
            throw new BusinessException(
                    "Group purchase is not open for pledges (status: " + groupPurchase.getStatus() + ")");
        }
        if (groupPurchase.getDeadline() != null && !LocalDateTime.now().isBefore(groupPurchase.getDeadline())) {
            throw new BusinessException("Group purchase deadline has passed");
        }

        // Ownership enforcement: userId is required for joining
        if (request.getUserId() == null) {
            throw new BusinessException("User ID is required for joining a group purchase");
        }

        // Duplicate non-cancelled pledge validation (ACTIVE, PAYMENT_PENDING, or PAID)
        for (GroupParticipantStatus activeStatus : List.of(
                GroupParticipantStatus.ACTIVE, GroupParticipantStatus.PAYMENT_PENDING, GroupParticipantStatus.PAID)) {
            boolean duplicatePhone = groupParticipantRepository.findByGroupPurchaseIdAndPhoneAndStatus(
                    groupPurchaseId, request.getPhone(), activeStatus).isPresent();
            boolean duplicateUser = request.getUserId() != null
                    && groupParticipantRepository.findByGroupPurchaseIdAndUserIdAndStatus(
                            groupPurchaseId, request.getUserId(), activeStatus).isPresent();
            if (duplicatePhone || duplicateUser) {
                throw new BusinessException(
                        "You already have an active pledge in this group. Please update your existing pledge.");
            }
        }

        // Household limit validation
        Integer phoneQty = groupParticipantRepository.sumQuantityByGroupPurchaseIdAndPhone(groupPurchaseId,
                request.getPhone());
        int currentPhoneTotal = (phoneQty != null) ? phoneQty : 0;
        if (currentPhoneTotal + request.getQuantity() > groupPurchase.getHouseholdLimit()) {
            throw new BusinessException(
                    "Requested quantity exceeds household limit of " + groupPurchase.getHouseholdLimit());
        }

        // Remaining capacity validation
        int remainingCapacity = groupPurchase.getTargetQuantity() - groupPurchase.getCurrentQuantity();
        if (request.getQuantity() > remainingCapacity) {
            throw new BusinessException("Requested quantity (" + request.getQuantity()
                    + ") exceeds remaining capacity of " + remainingCapacity);
        }

        // Authoritative calculations
        Product product = groupPurchase.getProduct();
        BigDecimal unitPrice = calculatePledgeUnitPrice(product, request.getQuantity());
        BigDecimal totalAmount = unitPrice.multiply(BigDecimal.valueOf(request.getQuantity()));
        BigDecimal mrpTotal = product.getMrp().multiply(BigDecimal.valueOf(request.getQuantity()));
        BigDecimal savings = mrpTotal.subtract(totalAmount);

        // Commitment code format
        String productName = (product.getName() != null && !product.getName().isBlank()) ? product.getName() : "PROD";
        String firstWord = productName.trim().split("\\s+")[0].replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
        if (firstWord.isEmpty())
            firstWord = "PROD";
        String commitmentCode = "NB-CMT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase() + "-"
                + firstWord;

        GroupParticipant participant = GroupParticipant.builder()
                .commitmentCode(commitmentCode)
                .groupPurchase(groupPurchase)
                .userId(request.getUserId())
                .displayName(request.getDisplayName() != null ? request.getDisplayName() : "Neighbor")
                .phone(request.getPhone())
                .location(request.getLocation())
                .quantity(request.getQuantity())
                .unitPrice(unitPrice)
                .totalAmount(totalAmount)
                .mrpTotal(mrpTotal)
                .savings(savings)
                .status(GroupParticipantStatus.ACTIVE)
                .pledgedAt(LocalDateTime.now())
                .build();

        groupPurchase.setCurrentQuantity(groupPurchase.getCurrentQuantity() + request.getQuantity());

        // Status automation: target quantity reached
        if (groupPurchase.getCurrentQuantity().equals(groupPurchase.getTargetQuantity())) {
            log.info("Group purchase {} reached target quantity {}. Transitioning to CONFIRMED.", groupPurchase.getId(),
                    groupPurchase.getTargetQuantity());
            groupPurchase.setStatus(GroupPurchaseStatus.CONFIRMED);
            int windowMins = groupPurchase.getPaymentWindowMins() != null ? groupPurchase.getPaymentWindowMins() : 10;
            LocalDateTime paymentDeadline = LocalDateTime.now().plusMinutes(windowMins);
            groupPurchase.setPaymentDeadline(paymentDeadline);

            List<GroupParticipant> activeParticipants = groupParticipantRepository
                    .findByGroupPurchaseIdAndStatusOrderByPledgedAtDesc(groupPurchaseId, GroupParticipantStatus.ACTIVE);
            for (GroupParticipant p : activeParticipants) {
                p.setStatus(GroupParticipantStatus.PAYMENT_PENDING);
                p.setPaymentDueAt(paymentDeadline);
                groupParticipantRepository.save(p);
            }

            participant.setStatus(GroupParticipantStatus.PAYMENT_PENDING);
            participant.setPaymentDueAt(paymentDeadline);
        }

        participant = groupParticipantRepository.save(participant);
        groupPurchaseRepository.save(groupPurchase);

        return mapToParticipantResponse(participant);
    }

    @Transactional(readOnly = true)
    public List<GroupParticipantResponse> getUserParticipations(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<GroupParticipant> list = groupParticipantRepository.findByUserIdOrderByPledgedAtDesc(userId);
        return list.stream()
                .map(this::mapToParticipantResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public GroupParticipantResponse updateQuantity(Long participantId, int newQuantity) {
        return updateQuantity(participantId, newQuantity, null);
    }

    @Transactional
    public GroupParticipantResponse updateQuantity(Long participantId, int newQuantity, Long requestingUserId) {
        if (newQuantity <= 0) {
            throw new BusinessException("Quantity must be at least 1");
        }

        GroupParticipant participant = groupParticipantRepository.findByIdWithLock(participantId)
                .or(() -> groupParticipantRepository.findById(participantId))
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group participant not found with ID: " + participantId));

        if (requestingUserId != null && participant.getUserId() != null
                && !participant.getUserId().equals(requestingUserId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You do not have permission to modify this pledge");
        }

        final Long groupPurchaseId = participant.getGroupPurchase().getId();
        GroupPurchase groupPurchase = groupPurchaseRepository.findByIdWithLock(groupPurchaseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group purchase not found with ID: " + groupPurchaseId));

        if (groupPurchase.getStatus() != GroupPurchaseStatus.OPEN) {
            throw new BusinessException(
                    "Group purchase is not open for updates (status: " + groupPurchase.getStatus() + ")");
        }
        if (groupPurchase.getDeadline() != null && !LocalDateTime.now().isBefore(groupPurchase.getDeadline())) {
            throw new BusinessException("Group purchase deadline has passed");
        }
        if (participant.getStatus() != GroupParticipantStatus.ACTIVE) {
            throw new BusinessException("Cannot update quantity for pledge in status: " + participant.getStatus());
        }

        int delta = newQuantity - participant.getQuantity();
        if (delta != 0) {
            if (delta > 0) {
                Integer phoneQty = groupParticipantRepository
                        .sumQuantityByGroupPurchaseIdAndPhone(groupPurchase.getId(), participant.getPhone());
                int currentPhoneTotal = (phoneQty != null) ? phoneQty : 0;
                if (currentPhoneTotal + delta > groupPurchase.getHouseholdLimit()) {
                    throw new BusinessException(
                            "Updated quantity exceeds household limit of " + groupPurchase.getHouseholdLimit());
                }
                int remainingCapacity = groupPurchase.getTargetQuantity() - groupPurchase.getCurrentQuantity();
                if (delta > remainingCapacity) {
                    throw new BusinessException("Requested quantity delta (" + delta
                            + ") exceeds remaining capacity of " + remainingCapacity);
                }
            }

            groupPurchase.setCurrentQuantity(groupPurchase.getCurrentQuantity() + delta);
            participant.setQuantity(newQuantity);

            Product product = groupPurchase.getProduct();
            BigDecimal unitPrice = calculatePledgeUnitPrice(product, newQuantity);
            participant.setUnitPrice(unitPrice);
            participant.setTotalAmount(unitPrice.multiply(BigDecimal.valueOf(newQuantity)));
            participant.setMrpTotal(product.getMrp().multiply(BigDecimal.valueOf(newQuantity)));
            participant.setSavings(participant.getMrpTotal().subtract(participant.getTotalAmount()));

            if (groupPurchase.getCurrentQuantity().equals(groupPurchase.getTargetQuantity())) {
                groupPurchase.setStatus(GroupPurchaseStatus.CONFIRMED);
                int windowMins = groupPurchase.getPaymentWindowMins() != null ? groupPurchase.getPaymentWindowMins()
                        : 10;
                LocalDateTime paymentDeadline = LocalDateTime.now().plusMinutes(windowMins);
                groupPurchase.setPaymentDeadline(paymentDeadline);

                List<GroupParticipant> activeParticipants = groupParticipantRepository
                        .findByGroupPurchaseIdAndStatusOrderByPledgedAtDesc(groupPurchase.getId(),
                                GroupParticipantStatus.ACTIVE);
                for (GroupParticipant p : activeParticipants) {
                    if (!p.getId().equals(participant.getId())) {
                        p.setStatus(GroupParticipantStatus.PAYMENT_PENDING);
                        p.setPaymentDueAt(paymentDeadline);
                        groupParticipantRepository.save(p);
                    }
                }

                participant.setStatus(GroupParticipantStatus.PAYMENT_PENDING);
                participant.setPaymentDueAt(paymentDeadline);
            }

            groupPurchaseRepository.save(groupPurchase);
            participant = groupParticipantRepository.save(participant);
        }

        return mapToParticipantResponse(participant);
    }

    @Transactional
    public void cancelParticipation(Long participantId) {
        cancelParticipation(participantId, null);
    }

    @Transactional
    public void cancelParticipation(Long participantId, Long requestingUserId) {
        GroupParticipant participant = groupParticipantRepository.findByIdWithLock(participantId)
                .or(() -> groupParticipantRepository.findById(participantId))
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group participant not found with ID: " + participantId));

        if (requestingUserId != null && participant.getUserId() != null
                && !participant.getUserId().equals(requestingUserId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You do not have permission to cancel this pledge");
        }

        final Long groupPurchaseId = participant.getGroupPurchase().getId();
        GroupPurchase groupPurchase = groupPurchaseRepository.findByIdWithLock(groupPurchaseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group purchase not found with ID: " + groupPurchaseId));

        if (participant.getStatus() == GroupParticipantStatus.CANCELLED) {
            throw new BusinessException("Pledge is already cancelled");
        }
        if (participant.getStatus() != GroupParticipantStatus.ACTIVE
                && participant.getStatus() != GroupParticipantStatus.PAYMENT_PENDING) {
            throw new BusinessException("Cannot cancel pledge with status: " + participant.getStatus());
        }
        if (groupPurchase.getDeadline() != null && !LocalDateTime.now().isBefore(groupPurchase.getDeadline())) {
            throw new BusinessException("Cannot cancel after deadline has passed");
        }

        int participantQty = participant.getQuantity();
        groupPurchase.setCurrentQuantity(Math.max(0, groupPurchase.getCurrentQuantity() - participantQty));

        participant.setStatus(GroupParticipantStatus.CANCELLED);
        participant.setCancelledAt(LocalDateTime.now());
        groupParticipantRepository.save(participant);

        if (groupPurchase.getStatus() == GroupPurchaseStatus.CONFIRMED &&
                groupPurchase.getCurrentQuantity() < groupPurchase.getTargetQuantity()) {
            if (groupPurchase.getDeadline() == null || LocalDateTime.now().isBefore(groupPurchase.getDeadline())) {
                groupPurchase.setStatus(GroupPurchaseStatus.OPEN);
                groupPurchase.setPaymentDeadline(null);

                List<GroupParticipant> pendingParticipants = groupParticipantRepository
                        .findByGroupPurchaseIdAndStatusOrderByPledgedAtDesc(groupPurchase.getId(),
                                GroupParticipantStatus.PAYMENT_PENDING);
                for (GroupParticipant p : pendingParticipants) {
                    if (!p.getId().equals(participant.getId())) {
                        p.setStatus(GroupParticipantStatus.ACTIVE);
                        p.setPaymentDueAt(null);
                        groupParticipantRepository.save(p);
                    }
                }
            }
        }

        groupPurchaseRepository.save(groupPurchase);
        log.info("Participant {} cancelled. Group {} quantity reduced by {} to {}",
                participantId, groupPurchase.getId(), participantQty, groupPurchase.getCurrentQuantity());
    }

    @Transactional(readOnly = true)
    public List<GroupParticipantResponse> getParticipants(Long groupPurchaseId) {
        GroupPurchase groupPurchase = groupPurchaseRepository.findById(groupPurchaseId)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Group purchase not found with ID: " + groupPurchaseId));

        List<GroupParticipant> list;
        if (groupPurchase.getParticipants() != null
                && org.hibernate.Hibernate.isInitialized(groupPurchase.getParticipants())
                && !groupPurchase.getParticipants().isEmpty()) {
            list = groupPurchase.getParticipants().stream()
                    .filter(p -> p.getStatus() != GroupParticipantStatus.CANCELLED)
                    .sorted(Comparator.comparing(GroupParticipant::getPledgedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .collect(Collectors.toList());
        } else {
            list = groupParticipantRepository.findByGroupPurchaseIdInAndStatusInOrderByPledgedAtDesc(
                    List.of(groupPurchaseId),
                    List.of(GroupParticipantStatus.ACTIVE, GroupParticipantStatus.PAYMENT_PENDING,
                            GroupParticipantStatus.PAID));
        }

        return list.stream()
                .map(this::mapToPublicParticipantResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public GroupParticipantResponse getParticipantById(Long participantId, Long userId) {
        GroupParticipant participant = groupParticipantRepository.findById(participantId)
                .orElseThrow(() -> new ResourceNotFoundException("Pledge not found with ID: " + participantId));
        if (participant.getUserId() == null || !participant.getUserId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You are not authorized to view this pledge");
        }
        return mapToParticipantResponse(participant);
    }

    @Transactional
    public GroupParticipantResponse submitPledgePayment(Long participantId, Long userId, String utrReference) {
        GroupParticipant participant = groupParticipantRepository.findByIdWithLock(participantId)
                .orElseThrow(() -> new ResourceNotFoundException("Pledge not found with ID: " + participantId));
        if (participant.getUserId() == null || !participant.getUserId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You are not authorized to pay for this pledge");
        }
        if (participant.getStatus() == GroupParticipantStatus.PAID) {
            throw new BusinessException("Payment has already been verified for this pledge");
        }
        if (participant.getStatus() != GroupParticipantStatus.PAYMENT_PENDING) {
            throw new BusinessException("Payment is only open once the batch reaches its target quota");
        }
        if (participant.getPaymentDueAt() != null && LocalDateTime.now().isAfter(participant.getPaymentDueAt())) {
            throw new BusinessException("Payment window has expired for this pledge");
        }

        String cleanedUtr = SubmitUtrRequest.normalizeAndValidate(utrReference);
        participant.setUtrReference(cleanedUtr);
        participant.setStatus(GroupParticipantStatus.PAID);
        participant.setPaidAt(LocalDateTime.now());
        if (participant.getPickupPin() == null || participant.getPickupPin().isBlank()) {
            participant.setPickupPin(SubmitUtrRequest.generatePickupPin());
        }

        participant = groupParticipantRepository.save(participant);
        log.info("Pledge {} payment UTR {} verified for user {}", participantId, cleanedUtr, userId);
        return mapToParticipantResponse(participant);
    }

    private BigDecimal calculatePledgeUnitPrice(Product product, int quantity) {
        BigDecimal groupPrice = product.getGroupPrice();
        if (pricingCalculationService == null || quantity < 5) {
            return groupPrice;
        }
        BigDecimal volumePrice = pricingCalculationService.calculateEffectiveUnitPrice(
                product.getMrp(), product.getVendorCostPrice(), quantity);
        return groupPrice != null ? volumePrice.min(groupPrice) : volumePrice;
    }

    public GroupPurchaseResponse mapToGroupPurchaseResponse(GroupPurchase gp) {
        return mapToGroupPurchaseResponse(gp, null);
    }

    private GroupPurchaseResponse mapToGroupPurchaseResponse(GroupPurchase gp,
            List<GroupParticipant> prefetchedParticipants) {
        if (gp == null)
            return null;

        int target = gp.getTargetQuantity() != null ? gp.getTargetQuantity() : 0;
        int current = gp.getCurrentQuantity() != null ? gp.getCurrentQuantity() : 0;
        int remaining = Math.max(0, target - current);
        int progressPercent = target > 0 ? (current * 100) / target : 0;

        List<GroupParticipant> nonCancelled;
        if (prefetchedParticipants != null) {
            nonCancelled = (!prefetchedParticipants.isEmpty()
                    || !org.hibernate.Hibernate.isInitialized(gp.getParticipants())
                    || gp.getParticipants() == null
                    || gp.getParticipants().isEmpty())
                            ? prefetchedParticipants
                            : gp.getParticipants().stream()
                                    .filter(p -> p.getStatus() != GroupParticipantStatus.CANCELLED)
                                    .sorted(Comparator.comparing(GroupParticipant::getPledgedAt,
                                            Comparator.nullsLast(Comparator.reverseOrder())))
                                    .collect(Collectors.toList());
        } else if (gp.getParticipants() != null
                && org.hibernate.Hibernate.isInitialized(gp.getParticipants())
                && !gp.getParticipants().isEmpty()) {
            nonCancelled = gp.getParticipants().stream()
                    .filter(p -> p.getStatus() != GroupParticipantStatus.CANCELLED)
                    .sorted(Comparator.comparing(GroupParticipant::getPledgedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .collect(Collectors.toList());
        } else if (gp.getId() != null) {
            nonCancelled = groupParticipantRepository.findByGroupPurchaseIdInAndStatusInOrderByPledgedAtDesc(
                    List.of(gp.getId()),
                    List.of(GroupParticipantStatus.ACTIVE, GroupParticipantStatus.PAYMENT_PENDING,
                            GroupParticipantStatus.PAID));
        } else {
            nonCancelled = Collections.emptyList();
        }

        int totalParticipants = nonCancelled.size();
        List<GroupParticipantResponse> recent = nonCancelled.stream()
                .limit(5)
                .map(this::mapToPublicParticipantResponse)
                .collect(Collectors.toList());

        return GroupPurchaseResponse.builder()
                .id(gp.getId())
                .batchCode(gp.getBatchCode())
                .product(ProductSummaryResponse.fromEntity(gp.getProduct()))
                .clusterName(gp.getClusterName())
                .targetQuantity(target)
                .currentQuantity(current)
                .remainingQuantity(remaining)
                .progressPercent(progressPercent)
                .householdLimit(gp.getHouseholdLimit())
                .status(gp.getStatus())
                .deadline(gp.getDeadline())
                .paymentWindowMins(gp.getPaymentWindowMins())
                .paymentDeadline(gp.getPaymentDeadline())
                .leadOrganiser(gp.getLeadOrganiser())
                .hubDropLocation(gp.getHubDropLocation())
                .isFreeDelivery(gp.getIsFreeDelivery())
                .contextMessage(computeContextMessage(gp.getStatus(), remaining))
                .totalParticipants(totalParticipants)
                .recentParticipants(recent)
                .build();
    }

    private GroupParticipantResponse mapToPublicParticipantResponse(GroupParticipant participant) {
        GroupParticipantResponse response = mapToParticipantResponse(participant);
        if (response != null) {
            // Strip owner-sensitive settlement and pickup credentials from public endpoints
            response.setCommitmentCode(null);
            response.setUtrReference(null);
            response.setPickupPin(null);
        }
        return response;
    }

    public GroupParticipantResponse mapToParticipantResponse(GroupParticipant participant) {
        if (participant == null)
            return null;

        Long productId = null;
        String productName = null;
        String productImageUrl = null;
        String unitLabel = null;
        if (participant.getGroupPurchase() != null && participant.getGroupPurchase().getProduct() != null) {
            Product p = participant.getGroupPurchase().getProduct();
            productId = p.getId();
            productName = p.getName();
            productImageUrl = p.getImageUrl();
            unitLabel = p.getUnitLabel();
        }

        return GroupParticipantResponse.builder()
                .id(participant.getId())
                .commitmentCode(participant.getCommitmentCode())
                .groupPurchaseId(participant.getGroupPurchase() != null ? participant.getGroupPurchase().getId() : null)
                .productId(productId)
                .batchCode(
                        participant.getGroupPurchase() != null ? participant.getGroupPurchase().getBatchCode() : null)
                .displayName(participant.getDisplayName())
                .initials(extractInitials(participant.getDisplayName()))
                .location(participant.getLocation())
                .quantity(participant.getQuantity())
                .unitPrice(participant.getUnitPrice())
                .totalAmount(participant.getTotalAmount())
                .mrpTotal(participant.getMrpTotal())
                .savings(participant.getSavings())
                .status(participant.getStatus())
                .pledgedAt(participant.getPledgedAt())
                .paidAt(participant.getPaidAt())
                .utrReference(participant.getUtrReference())
                .pickupPin(participant.getPickupPin())
                .timeAgo(formatTimeAgo(participant.getPledgedAt()))
                .isCurrentUser(false)
                .productName(productName)
                .productImageUrl(productImageUrl)
                .unitLabel(unitLabel)
                .build();
    }

    public String computeContextMessage(GroupPurchaseStatus status, int remainingQuantity) {
        if (status == GroupPurchaseStatus.CONFIRMED || status == GroupPurchaseStatus.DISPATCHED
                || status == GroupPurchaseStatus.DELIVERED) {
            return "Locked & dispatched for delivery";
        } else if (status == GroupPurchaseStatus.EXPIRED || status == GroupPurchaseStatus.CANCELLED) {
            return "Target not met • No money was charged to anyone";
        } else if (remainingQuantity <= 5) {
            return "Group goal almost reached! Fast locking";
        } else {
            return "Offer just opened today";
        }
    }

    public String extractInitials(String displayName) {
        if (displayName == null || displayName.trim().isEmpty()) {
            return "NB";
        }
        String cleaned = displayName.trim();
        String[] parts = cleaned.split("\\s+");
        StringBuilder initials = new StringBuilder();
        for (String part : parts) {
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                if (Character.isLetter(c)) {
                    initials.append(Character.toUpperCase(c));
                    break;
                }
            }
            if (initials.length() >= 2) {
                break;
            }
        }
        if (initials.length() == 0) {
            return "NB";
        }
        return initials.toString();
    }

    public String formatTimeAgo(LocalDateTime dateTime) {
        if (dateTime == null) {
            return "just now";
        }
        Duration duration = Duration.between(dateTime, LocalDateTime.now());
        long seconds = Math.abs(duration.getSeconds());
        if (seconds < 60) {
            return "just now";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes == 1 ? "1 min ago" : minutes + " mins ago";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours == 1 ? "1 hour ago" : hours + " hours ago";
        }
        long days = hours / 24;
        return days == 1 ? "1 day ago" : days + " days ago";
    }
}
