package com.gathercart.repository;

import com.gathercart.entity.Cart;
import com.gathercart.entity.CartItem;
import com.gathercart.entity.Category;
import com.gathercart.entity.CoopProfile;
import com.gathercart.entity.FulfillmentType;
import com.gathercart.entity.GroupParticipant;
import com.gathercart.entity.GroupParticipantStatus;
import com.gathercart.entity.GroupPurchase;
import com.gathercart.entity.GroupPurchaseStatus;
import com.gathercart.entity.Order;
import com.gathercart.entity.OrderItem;
import com.gathercart.entity.OrderStatus;
import com.gathercart.entity.Product;
import com.gathercart.entity.ProductImage;
import com.gathercart.entity.User;
import com.gathercart.entity.UserAddress;
import com.gathercart.entity.UserRole;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
class DatabaseConstraintsAndCascadeTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private GroupPurchaseRepository groupPurchaseRepository;

    @Autowired
    private GroupParticipantRepository groupParticipantRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Category createCategory(String name) {
        return em.persistFlushFind(Category.builder()
                .name(name)
                .icon("wheat")
                .displayOrder(1)
                .isActive(true)
                .build());
    }

    private Product createProduct(Category category, String name) {
        return em.persistFlushFind(Product.builder()
                .name(name)
                .category(category)
                .unitLabel("10 kg bag")
                .unitWeightKg(new BigDecimal("10.00"))
                .mrp(new BigDecimal("900.00"))
                .groupPrice(new BigDecimal("650.00"))
                .vendorCostPrice(new BigDecimal("580.00"))
                .isActive(true)
                .build());
    }

    private User createUser(String email, String phone) {
        return em.persistFlushFind(User.builder()
                .fullName("Test User")
                .email(email)
                .phone(phone)
                .passwordHash("$2a$10$dummyhashfortestingonly12345678901234567890")
                .role(UserRole.CUSTOMER)
                .isActive(true)
                .build());
    }

    @Test
    @DisplayName("Should enforce unique constraints across User, Category, CartItem, GroupPurchase, and Order")
    void uniqueConstraintsEnforced() {
        createUser("dup@gathercart.com", "+919000000001");
        Category cat = createCategory("Grains-" + UUID.randomUUID());
        Product prod = createProduct(cat, "Sona Masoori");

        // Duplicate User email
        User dupEmail = User.builder()
                .fullName("Other")
                .email("dup@gathercart.com")
                .phone("+919000000002")
                .passwordHash("hash")
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(dupEmail))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        // Duplicate User phone
        User dupPhone = User.builder()
                .fullName("Other")
                .email("other@gathercart.com")
                .phone("+919000000001")
                .passwordHash("hash")
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(dupPhone))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        // Re-fetch persisted references after clear()
        Category managedCat = categoryRepository.findById(cat.getId()).orElseThrow();
        Product managedProd = productRepository.findById(prod.getId()).orElseThrow();

        // Duplicate Category name
        Category dupCat = Category.builder().name(managedCat.getName()).build();
        assertThatThrownBy(() -> em.persistAndFlush(dupCat))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        // Duplicate (cart_id, product_id) on CartItem
        Cart cart = em.persistFlushFind(Cart.builder().userId(777L).build());
        Product reloadedProd = productRepository.findById(managedProd.getId()).orElseThrow();
        em.persistAndFlush(CartItem.builder().cart(cart).product(reloadedProd).quantity(1).build());
        CartItem dupCartItem = CartItem.builder().cart(cart).product(reloadedProd).quantity(2).build();
        assertThatThrownBy(() -> em.persistAndFlush(dupCartItem))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        // Duplicate batchCode on GroupPurchase
        Product p2 = productRepository.findById(managedProd.getId()).orElseThrow();
        em.persistAndFlush(GroupPurchase.builder()
                .batchCode("BATCH-UNIQ-1")
                .product(p2)
                .targetQuantity(10)
                .deadline(LocalDateTime.now().plusDays(1))
                .build());
        GroupPurchase dupGp = GroupPurchase.builder()
                .batchCode("BATCH-UNIQ-1")
                .product(p2)
                .targetQuantity(10)
                .deadline(LocalDateTime.now().plusDays(1))
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(dupGp))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        // Duplicate orderNumber on Order
        em.persistAndFlush(Order.builder()
                .orderNumber("ORD-UNIQ-1")
                .userId(777L)
                .mrpSubtotal(new BigDecimal("100.00"))
                .discountAmount(BigDecimal.ZERO)
                .subtotal(new BigDecimal("100.00"))
                .deliveryFee(BigDecimal.ZERO)
                .finalTotal(new BigDecimal("100.00"))
                .build());
        Order dupOrder = Order.builder()
                .orderNumber("ORD-UNIQ-1")
                .userId(777L)
                .mrpSubtotal(new BigDecimal("100.00"))
                .discountAmount(BigDecimal.ZERO)
                .subtotal(new BigDecimal("100.00"))
                .deliveryFee(BigDecimal.ZERO)
                .finalTotal(new BigDecimal("100.00"))
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(dupOrder))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    @DisplayName("Should reject null foreign keys on Product.category and UserAddress.user")
    void foreignKeyNotNullConstraintsEnforced() {
        Product orphanProduct = Product.builder()
                .name("Missing Category")
                .unitLabel("1 kg")
                .mrp(new BigDecimal("100.00"))
                .groupPrice(new BigDecimal("80.00"))
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(orphanProduct))
                .isInstanceOf(PersistenceException.class);
        em.clear();

        UserAddress orphanAddress = UserAddress.builder()
                .addressLine1("Plot 10")
                .pincode("500081")
                .build();
        assertThatThrownBy(() -> em.persistAndFlush(orphanAddress))
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    @DisplayName("Should cascade persist/delete and orphan-remove across Product->Images, Cart->Items, Order->Items, Batch->Participants")
    void cascadeAndOrphanRemovalWorkCorrectly() {
        Category cat = createCategory("Pulses-" + UUID.randomUUID());
        CoopProfile coop = em.persistFlushFind(CoopProfile.builder()
                .coopIdCode("COOP-" + UUID.randomUUID().toString().substring(0, 6))
                .name("Telangana Farmers Co-op")
                .build());

        // 1. Product <-> ProductImage cascade + orphanRemoval
        Product product = Product.builder()
                .name("Organic Toor Dal")
                .category(cat)
                .coopProfile(coop)
                .unitLabel("5 kg bag")
                .mrp(new BigDecimal("700.00"))
                .groupPrice(new BigDecimal("520.00"))
                .build();
        ProductImage img1 = ProductImage.builder().imageUrl("https://example.com/1.jpg").displayOrder(0).build();
        ProductImage img2 = ProductImage.builder().imageUrl("https://example.com/2.jpg").displayOrder(1).build();
        product.addImage(img1);
        product.addImage(img2);
        product = productRepository.saveAndFlush(product);
        assertThat(productImageRepository.count()).isEqualTo(2);

        product.removeImage(img1);
        productRepository.saveAndFlush(product);
        assertThat(productImageRepository.count()).isEqualTo(1);

        productRepository.delete(product);
        productRepository.flush();
        assertThat(productImageRepository.count()).isZero();

        // 2. Cart <-> CartItem cascade + clearItems orphanRemoval
        Product product2 = createProduct(cat, "Foxtail Millet");
        Cart cart = Cart.builder().userId(501L).fulfillmentType(FulfillmentType.STORE_PICKUP).build();
        cart.addItem(CartItem.builder().product(product2).quantity(2).build());
        cart = cartRepository.saveAndFlush(cart);
        assertThat(cartItemRepository.count()).isEqualTo(1);

        cart.clearItems();
        cartRepository.saveAndFlush(cart);
        assertThat(cartItemRepository.count()).isZero();

        // 3. Order <-> OrderItem cascade delete
        Order order = Order.builder()
                .orderNumber("GC-ORD-CASCADE-1")
                .userId(501L)
                .status(OrderStatus.PLACED)
                .mrpSubtotal(new BigDecimal("1800.00"))
                .discountAmount(new BigDecimal("500.00"))
                .subtotal(new BigDecimal("1300.00"))
                .deliveryFee(BigDecimal.ZERO)
                .finalTotal(new BigDecimal("1300.00"))
                .build();
        order.addItem(OrderItem.builder()
                .product(product2)
                .productName(product2.getName())
                .unitLabel(product2.getUnitLabel())
                .quantity(2)
                .mrpUnitPrice(product2.getMrp())
                .appliedUnitPrice(product2.getGroupPrice())
                .itemSubtotal(new BigDecimal("1300.00"))
                .savingsAmount(new BigDecimal("500.00"))
                .savingsPercent(28)
                .build());
        order = orderRepository.saveAndFlush(order);
        assertThat(orderItemRepository.count()).isEqualTo(1);

        orderRepository.delete(order);
        orderRepository.flush();
        assertThat(orderItemRepository.count()).isZero();

        // 4. GroupPurchase <-> GroupParticipant cascade delete
        GroupPurchase gp = GroupPurchase.builder()
                .batchCode("HYD-CASC-1")
                .product(product2)
                .targetQuantity(15)
                .currentQuantity(2)
                .deadline(LocalDateTime.now().plusDays(2))
                .build();
        GroupParticipant participant = GroupParticipant.builder()
                .commitmentCode("CMT-CASC-1")
                .groupPurchase(gp)
                .userId(501L)
                .displayName("Test User")
                .phone("+919876543210")
                .quantity(2)
                .unitPrice(new BigDecimal("650.00"))
                .totalAmount(new BigDecimal("1300.00"))
                .mrpTotal(new BigDecimal("1800.00"))
                .savings(new BigDecimal("500.00"))
                .status(GroupParticipantStatus.ACTIVE)
                .pledgedAt(LocalDateTime.now())
                .build();
        gp.getParticipants().add(participant);
        gp = groupPurchaseRepository.saveAndFlush(gp);
        assertThat(groupParticipantRepository.count()).isEqualTo(1);

        groupPurchaseRepository.delete(gp);
        groupPurchaseRepository.flush();
        assertThat(groupParticipantRepository.count()).isZero();
    }

    @Test
    @DisplayName("Should execute SQL-level Specification filtering and pagination accurately on products and batches")
    void sqlSpecificationsAndEntityGraphsReturnAccuratePages() {
        Category cat1 = createCategory("Oil-" + UUID.randomUUID());
        Category cat2 = createCategory("Spice-" + UUID.randomUUID());
        Product oil = createProduct(cat1, "Cold Pressed Groundnut Oil");
        Product spice = createProduct(cat2, "Guntur Chilli Powder");

        groupPurchaseRepository.saveAndFlush(GroupPurchase.builder()
                .batchCode("HYD-OIL-1")
                .product(oil)
                .clusterName("Madhapur")
                .targetQuantity(20)
                .status(GroupPurchaseStatus.OPEN)
                .deadline(LocalDateTime.now().plusDays(1))
                .build());
        groupPurchaseRepository.saveAndFlush(GroupPurchase.builder()
                .batchCode("HYD-OIL-2")
                .product(oil)
                .clusterName("Gachibowli")
                .targetQuantity(25)
                .status(GroupPurchaseStatus.OPEN)
                .deadline(LocalDateTime.now().plusDays(1))
                .build());
        groupPurchaseRepository.saveAndFlush(GroupPurchase.builder()
                .batchCode("HYD-SPICE-1")
                .product(spice)
                .clusterName("Madhapur")
                .targetQuantity(15)
                .status(GroupPurchaseStatus.OPEN)
                .deadline(LocalDateTime.now().plusDays(1))
                .build());
        em.clear();

        Specification<GroupPurchase> cat1Spec = (root, query, cb) ->
                cb.equal(root.get("product").get("category").get("id"), cat1.getId());
        Page<GroupPurchase> page = groupPurchaseRepository.findAll(cat1Spec, PageRequest.of(0, 1));
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent().get(0).getProduct().getCategory().getName()).isEqualTo(cat1.getName());

        Specification<Product> oilSpec = (root, query, cb) ->
                cb.and(cb.isTrue(root.get("isActive")),
                        cb.like(cb.lower(root.get("name")), "%groundnut%"));
        Page<Product> productPage = productRepository.findAll(oilSpec, PageRequest.of(0, 10));
        assertThat(productPage.getTotalElements()).isEqualTo(1);
        assertThat(productPage.getContent().get(0).getName()).isEqualTo("Cold Pressed Groundnut Oil");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("Should roll back database writes completely when runtime exception occurs inside a transaction")
    void transactionRollsBackOnRuntimeException() {
        String email = "rollback-" + UUID.randomUUID() + "@gathercart.com";

        assertThatThrownBy(() -> transactionTemplate.execute(status -> {
            userRepository.saveAndFlush(User.builder()
                    .fullName("Rollback User")
                    .email(email)
                    .phone("+919" + String.format("%09d", Math.abs(email.hashCode()) % 1000000000))
                    .passwordHash("hash")
                    .build());
            throw new IllegalStateException("Simulated failure mid-transaction");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findByEmail(email)).isEmpty();
    }
}
