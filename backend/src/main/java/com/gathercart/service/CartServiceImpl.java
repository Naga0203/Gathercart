package com.gathercart.service;

import com.gathercart.dto.AddToCartRequest;
import com.gathercart.dto.CartItemResponse;
import com.gathercart.dto.CartResponse;
import com.gathercart.dto.UpdateCartItemRequest;
import com.gathercart.dto.UpdateFulfillmentRequest;
import com.gathercart.entity.Cart;
import com.gathercart.entity.CartItem;
import com.gathercart.entity.FulfillmentType;
import com.gathercart.entity.GroupPurchase;
import com.gathercart.entity.GroupPurchaseStatus;
import com.gathercart.entity.Product;
import com.gathercart.exception.BusinessException;
import com.gathercart.exception.ResourceNotFoundException;
import com.gathercart.repository.CartItemRepository;
import com.gathercart.repository.CartRepository;
import com.gathercart.repository.GroupPurchaseRepository;
import com.gathercart.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class CartServiceImpl implements CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final GroupPurchaseRepository groupPurchaseRepository;
    private final PricingCalculationService pricingCalculationService;

    private static final Long DEFAULT_CLUSTER_ID = 1L;
    private static final String DEFAULT_DELIVERY_NOTE = "Free pickup at Madhapur Community Hub, Hyderabad (Thu 4:00 PM – 7:00 PM)";

    @Override
    public CartResponse getCart(Long userId) {
        Cart cart = getOrCreateCart(userId);
        return mapToCartResponse(cart);
    }

    @Override
    public CartResponse addToCart(Long userId, AddToCartRequest request) {
        Cart cart = getOrCreateCart(userId);

        Product product = productRepository.findById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found with id: " + request.getProductId()));

        if (Boolean.FALSE.equals(product.getIsActive())) {
            throw new BusinessException("Product '" + product.getName() + "' is currently unavailable");
        }

        int maxAllowed = resolveMaxAllowedQuantity(product);

        Optional<CartItem> existingItemOpt = cart.getItems().stream()
                .filter(item -> item.getProduct().getId().equals(product.getId()))
                .findFirst();

        if (existingItemOpt.isPresent()) {
            CartItem existingItem = existingItemOpt.get();
            int newQuantity = existingItem.getQuantity() + request.getQuantity();
            if (newQuantity > maxAllowed) {
                throw new BusinessException("Maximum allowed quantity for '" + product.getName() + "' is " + maxAllowed);
            }
            existingItem.setQuantity(newQuantity);
            cartItemRepository.save(existingItem);
        } else {
            if (request.getQuantity() > maxAllowed) {
                throw new BusinessException("Maximum allowed quantity for '" + product.getName() + "' is " + maxAllowed);
            }

            Long activeGroupPurchaseId = groupPurchaseRepository.findActiveByProductIds(List.of(product.getId())).stream()
                    .filter(b -> b.getStatus() == GroupPurchaseStatus.OPEN
                            && b.getDeadline() != null
                            && b.getDeadline().isAfter(LocalDateTime.now()))
                    .map(GroupPurchase::getId)
                    .findFirst()
                    .orElse(null);

            CartItem newItem = CartItem.builder()
                    .cart(cart)
                    .product(product)
                    .quantity(request.getQuantity())
                    .groupPurchaseId(activeGroupPurchaseId)
                    .build();

            cart.addItem(newItem);
            cartItemRepository.save(newItem);
        }

        cartRepository.save(cart);
        return mapToCartResponse(cart);
    }

    @Override
    public CartResponse updateQuantity(Long userId, Long itemId, UpdateCartItemRequest request) {
        Cart cart = getOrCreateCart(userId);

        CartItem item = cart.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found with id: " + itemId));

        if (request.getQuantity() <= 0) {
            cart.removeItem(item);
            cartItemRepository.delete(item);
        } else {
            Product product = item.getProduct();
            if (Boolean.FALSE.equals(product.getIsActive())) {
                throw new BusinessException("Product '" + product.getName() + "' is currently unavailable");
            }
            int maxAllowed = resolveMaxAllowedQuantity(product);
            if (request.getQuantity() > maxAllowed) {
                throw new BusinessException("Maximum allowed quantity for '" + product.getName() + "' is " + maxAllowed);
            }
            item.setQuantity(request.getQuantity());
            cartItemRepository.save(item);
        }

        cartRepository.save(cart);
        return mapToCartResponse(cart);
    }

    @Override
    public CartResponse removeItem(Long userId, Long itemId) {
        Cart cart = getOrCreateCart(userId);

        CartItem item = cart.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found with id: " + itemId));

        cart.removeItem(item);
        cartItemRepository.delete(item);
        cartRepository.save(cart);

        return mapToCartResponse(cart);
    }

    @Override
    public CartResponse clearCart(Long userId) {
        Cart cart = getOrCreateCart(userId);
        cart.clearItems();
        cartRepository.save(cart);
        return mapToCartResponse(cart);
    }

    @Override
    public CartResponse updateFulfillment(Long userId, UpdateFulfillmentRequest request) {
        Cart cart = getOrCreateCart(userId);
        cart.setFulfillmentType(request.getFulfillmentType());
        if (request.getFulfillmentType() == FulfillmentType.HOME_DELIVERY) {
            cart.setDeliveryAddress(request.getDeliveryAddress());
        }
        cartRepository.save(cart);
        return mapToCartResponse(cart);
    }

    private Cart getOrCreateCart(Long userId) {
        return cartRepository.findByUserId(userId)
                .orElseGet(() -> cartRepository.save(Cart.builder()
                        .userId(userId)
                        .clusterId(DEFAULT_CLUSTER_ID)
                        .fulfillmentType(FulfillmentType.STORE_PICKUP)
                        .build()));
    }

    private int resolveMaxAllowedQuantity(Product product) {
        return 25;
    }

    private CartResponse mapToCartResponse(Cart cart) {
        List<CartItemResponse> itemResponses = new ArrayList<>();
        List<PricingCalculationService.DeliveryItemSpec> deliverySpecs = new ArrayList<>();
        BigDecimal mrpSubtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int totalItems = 0;

        LocalDateTime now = LocalDateTime.now();
        List<Long> productIds = cart.getItems().stream()
                .map(CartItem::getProduct)
                .filter(Objects::nonNull)
                .map(Product::getId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, GroupPurchase> activeBatchByProductId = productIds.isEmpty()
                ? Map.of()
                : groupPurchaseRepository.findActiveByProductIds(productIds).stream()
                        .filter(b -> b.getProduct() != null && b.getProduct().getId() != null)
                        .filter(b -> b.getStatus() == GroupPurchaseStatus.OPEN && b.getDeadline() != null && b.getDeadline().isAfter(now))
                        .collect(Collectors.toMap(
                                b -> b.getProduct().getId(),
                                b -> b,
                                (first, second) -> first));

        for (CartItem item : cart.getItems()) {
            Product product = item.getProduct();
            int qty = item.getQuantity();
            totalItems += qty;
            deliverySpecs.add(new PricingCalculationService.DeliveryItemSpec(qty, product.getUnitWeightKg()));

            BigDecimal mrpUnit = product.getMrp().setScale(2, RoundingMode.HALF_UP);
            GroupPurchase activeBatch = activeBatchByProductId.get(product.getId());

            BigDecimal appliedUnit = pricingCalculationService.calculateEffectiveUnitPrice(
                    mrpUnit, product.getVendorCostPrice(), qty
            );
            boolean isGroupApplied = qty >= 5;
            String batchCode = activeBatch != null ? activeBatch.getBatchCode() : "DIRECT-TIER";

            BigDecimal itemMrpTotal = mrpUnit.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal itemSub = appliedUnit.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal itemSavings = itemMrpTotal.subtract(itemSub).setScale(2, RoundingMode.HALF_UP);

            int savingsPercent = 0;
            if (itemMrpTotal.compareTo(BigDecimal.ZERO) > 0) {
                savingsPercent = itemSavings.multiply(BigDecimal.valueOf(100))
                        .divide(itemMrpTotal, 0, RoundingMode.HALF_UP)
                        .intValue();
            }

            int maxAllowed = resolveMaxAllowedQuantity(product);

            itemResponses.add(CartItemResponse.builder()
                    .id(item.getId())
                    .productId(product.getId())
                    .productName(product.getName())
                    .unitLabel(product.getUnitLabel())
                    .imageUrl(product.getImageUrl())
                    .quantity(qty)
                    .mrpUnitPrice(mrpUnit)
                    .appliedUnitPrice(appliedUnit)
                    .mrpSubtotal(itemMrpTotal)
                    .itemSubtotal(itemSub)
                    .itemSavings(itemSavings)
                    .savingsPercent(savingsPercent)
                    .isGroupPriceApplied(isGroupApplied)
                    .activeBatchCode(batchCode)
                    .maxAllowedQuantity(maxAllowed)
                    .build());

            mrpSubtotal = mrpSubtotal.add(itemMrpTotal);
            subtotal = subtotal.add(itemSub);
        }

        BigDecimal applicableDiscounts = mrpSubtotal.subtract(subtotal).setScale(2, RoundingMode.HALF_UP);
        FulfillmentType fulfillmentType = cart.getFulfillmentType() != null ? cart.getFulfillmentType() : FulfillmentType.STORE_PICKUP;
        BigDecimal deliveryFee = pricingCalculationService.calculateDeliveryFee(fulfillmentType, deliverySpecs);
        BigDecimal estimatedSavings = applicableDiscounts;
        BigDecimal finalEstimatedTotal = subtotal.add(deliveryFee).setScale(2, RoundingMode.HALF_UP);

        String deliveryNote = (fulfillmentType == FulfillmentType.HOME_DELIVERY)
                ? "Home delivery to " + (cart.getDeliveryAddress() != null && !cart.getDeliveryAddress().isBlank() ? cart.getDeliveryAddress() : "your address")
                : DEFAULT_DELIVERY_NOTE;

        return CartResponse.builder()
                .id(cart.getId())
                .userId(cart.getUserId())
                .sessionId(cart.getSessionId())
                .clusterId(cart.getClusterId())
                .items(itemResponses)
                .totalItems(totalItems)
                .itemCount(itemResponses.size())
                .mrpSubtotal(mrpSubtotal)
                .subtotal(subtotal)
                .applicableDiscounts(applicableDiscounts)
                .estimatedSavings(estimatedSavings)
                .deliveryFee(deliveryFee)
                .finalEstimatedTotal(finalEstimatedTotal)
                .deliveryNote(deliveryNote)
                .fulfillmentType(fulfillmentType)
                .deliveryAddress(cart.getDeliveryAddress())
                .build();
    }
}
