package com.gathercart.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gathercart.dto.AddToCartRequest;
import com.gathercart.dto.AddressRequest;
import com.gathercart.dto.CreateProductRequest;
import com.gathercart.dto.JoinGroupRequest;
import com.gathercart.dto.LoginRequest;
import com.gathercart.dto.RegisterRequest;
import com.gathercart.dto.SubmitUtrRequest;
import com.gathercart.dto.UpdateFulfillmentRequest;
import com.gathercart.entity.Category;
import com.gathercart.entity.FulfillmentType;
import com.gathercart.entity.GroupParticipant;
import com.gathercart.entity.GroupParticipantStatus;
import com.gathercart.entity.GroupPurchase;
import com.gathercart.entity.GroupPurchaseStatus;
import com.gathercart.entity.Order;
import com.gathercart.entity.Product;
import com.gathercart.entity.User;
import com.gathercart.repository.CategoryRepository;
import com.gathercart.repository.GroupParticipantRepository;
import com.gathercart.repository.GroupPurchaseRepository;
import com.gathercart.repository.OrderRepository;
import com.gathercart.repository.ProductRepository;
import com.gathercart.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase9SecurityAndIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private GroupPurchaseRepository groupPurchaseRepository;

    @Autowired
    private GroupParticipantRepository groupParticipantRepository;

    @Autowired
    private OrderRepository orderRepository;

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private String registerAndGetToken(String prefix) throws Exception {
        String suffix = uniqueSuffix();
        String phone = "+919" + String.format("%09d", Math.abs(suffix.hashCode()) % 1_000_000_000);
        RegisterRequest req = RegisterRequest.builder()
                .fullName(prefix + " " + suffix)
                .email(prefix.toLowerCase() + "." + suffix + "@example.com")
                .phone(phone)
                .password("Password123!")
                .agreedToTerms(true)
                .build();

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.path("data").path("token").asText();
    }

    @Test
    @DisplayName("Health endpoint reports UP and database connection without exposing internals")
    void healthEndpointWorks() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.database", containsString("Connected")));
    }

    @Test
    @DisplayName("Exception handlers sanitize 400/405 responses and do not leak 500 stack traces on bad path IDs")
    void exceptionHandlingConsistentAndSanitized() throws Exception {
        mockMvc.perform(get("/api/v1/products/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid parameter 'id'"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{malformed-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request payload format"));

        String token = registerAndGetToken("UserMethod");
        mockMvc.perform(delete("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("Validation rejects malformed phone, invalid pincode, and oversized password")
    void inputValidationRejectsInvalidPayloads() throws Exception {
        RegisterRequest badRegister = RegisterRequest.builder()
                .fullName("Bad Input")
                .phone("123")
                .email("not-an-email")
                .password("x".repeat(120))
                .agreedToTerms(true)
                .build();

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badRegister)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors[*].field", hasItem("phone")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));

        String token = registerAndGetToken("AddrVal");
        AddressRequest badAddr = AddressRequest.builder()
                .label("Home")
                .addressLine1("Plot 12")
                .pincode("ABCDE")
                .build();

        mockMvc.perform(post("/api/v1/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badAddr)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("pincode")));
    }

    @Test
    @DisplayName("Deactivated user JWT tokens are immediately rejected with 401")
    void deactivatedUserJwtRejected() throws Exception {
        String suffix = uniqueSuffix();
        String email = "disabled." + suffix + "@example.com";
        String phone = "+919" + String.format("%09d", Math.abs(("d" + suffix).hashCode()) % 1_000_000_000);
        RegisterRequest req = RegisterRequest.builder()
                .fullName("Deactivated User")
                .email(email)
                .phone(phone)
                .password("Password123!")
                .agreedToTerms(true)
                .build();

        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("token").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        User user = userRepository.findByEmail(email).orElseThrow();
        user.setIsActive(false);
        userRepository.saveAndFlush(user);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Public batch endpoints redact private PINs/UTRs and paginate accurately by category")
    void publicBatchEndpointsRedactSecretsAndPaginate() throws Exception {
        String token = registerAndGetToken("PublicRedaction");
        GroupPurchase batch = groupPurchaseRepository.findAll().stream()
                .filter(gp -> gp.getStatus() == GroupPurchaseStatus.OPEN
                        && gp.getCurrentQuantity() < gp.getTargetQuantity())
                .findFirst()
                .orElseThrow();

        mockMvc.perform(post("/api/v1/batches/" + batch.getId() + "/pledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(JoinGroupRequest.builder().quantity(1).build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.commitmentCode", notNullValue()));

        // Public participant endpoint MUST redact commitmentCode, utrReference, pickupPin
        mockMvc.perform(get("/api/v1/batches/" + batch.getId() + "/participants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].displayName", notNullValue()))
                .andExpect(jsonPath("$.data[*].commitmentCode", everyItem(nullValue())))
                .andExpect(jsonPath("$.data[*].utrReference", everyItem(nullValue())))
                .andExpect(jsonPath("$.data[*].pickupPin", everyItem(nullValue())));

        MvcResult batchDetailRes = mockMvc.perform(get("/api/v1/batches/" + batch.getId()))
                .andExpect(status().isOk())
                .andReturn();
        long categoryId = objectMapper.readTree(batchDetailRes.getResponse().getContentAsString())
                .path("data").path("product").path("categoryId").asLong();
        mockMvc.perform(get("/api/v1/batches")
                        .param("categoryId", Long.toString(categoryId))
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.totalElements", greaterThan(0)));

        // Fallback batch generation on active product without an OPEN batch uses non-colliding UUID code
        Category cat = categoryRepository.findAll().get(0);
        Product standalone = productRepository.saveAndFlush(Product.builder()
                .name("Test Fallback Grain " + uniqueSuffix())
                .category(cat)
                .unitLabel("5 kg bag")
                .unitWeightKg(new BigDecimal("5.00"))
                .mrp(new BigDecimal("500.00"))
                .groupPrice(new BigDecimal("390.00"))
                .isActive(true)
                .build());

        mockMvc.perform(get("/api/v1/batches/by-product/" + standalone.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.batchCode", startsWith("HYD-" + standalone.getId() + "-")));
    }

    @Test
    @DisplayName("Cross-user ownership isolation and RBAC checks block unauthorized access")
    void crossUserOwnershipAndRbacEnforced() throws Exception {
        String userAToken = registerAndGetToken("OwnerA");
        String userBToken = registerAndGetToken("AttackerB");

        // Owner A creates address
        MvcResult addrRes = mockMvc.perform(post("/api/v1/addresses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(AddressRequest.builder()
                                .label("Home")
                                .addressLine1("Flat 101, Madhapur")
                                .pincode("500081")
                                .build())))
                .andExpect(status().isCreated())
                .andReturn();
        long addrId = objectMapper.readTree(addrRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Owner A joins batch and creates pledge
        GroupPurchase batch = groupPurchaseRepository.findAll().stream()
                .filter(gp -> gp.getStatus() == GroupPurchaseStatus.OPEN
                        && gp.getCurrentQuantity() < gp.getTargetQuantity())
                .findFirst()
                .orElseThrow();
        MvcResult pledgeRes = mockMvc.perform(post("/api/v1/batches/" + batch.getId() + "/pledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(JoinGroupRequest.builder().quantity(1).build())))
                .andExpect(status().isCreated())
                .andReturn();
        long pledgeId = objectMapper.readTree(pledgeRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Owner A checks out order
        Product activeProduct = productRepository.findAll().stream().filter(Product::getIsActive).findFirst().orElseThrow();
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(AddToCartRequest.builder()
                                .productId(activeProduct.getId())
                                .quantity(1)
                                .build())))
                .andExpect(status().isCreated());
        MvcResult orderRes = mockMvc.perform(post("/api/v1/orders/checkout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken))
                .andExpect(status().isCreated())
                .andReturn();
        long orderId = objectMapper.readTree(orderRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // Attacker B attempts to access/mutate Owner A's resources
        mockMvc.perform(get("/api/v1/batches/pledges/" + pledgeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/batches/pledges/" + pledgeId + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitUtrRequest("123456789012"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/orders/" + orderId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/addresses/" + addrId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken))
                .andExpect(status().isNotFound());

        // Customer cannot call ADMIN endpoint
        Category cat = categoryRepository.findAll().get(0);
        CreateProductRequest adminPayload = CreateProductRequest.builder()
                .name("Unauthorized Admin Product")
                .categoryId(cat.getId())
                .unitLabel("1 kg")
                .mrp(new BigDecimal("120.00"))
                .groupPrice(new BigDecimal("95.00"))
                .build();

        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminPayload)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied. Insufficient permissions."));

        // Seeded ADMIN can call ADMIN endpoint
        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin@gathercart.com", "admin123"))))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString()).path("data").path("token").asText();

        mockMvc.perform(post("/api/v1/admin/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminPayload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Unauthorized Admin Product"));
    }

    @Test
    @DisplayName("Business guards enforce active-product checkout, duplicate pledge rejection, and expired payment window")
    void businessGuardsEnforcedEndToEnd() throws Exception {
        String token = registerAndGetToken("Guards");
        Category cat = categoryRepository.findAll().get(0);
        Product disposableProduct = productRepository.saveAndFlush(Product.builder()
                .name("Temp Deactivate Product " + uniqueSuffix())
                .category(cat)
                .unitLabel("2 kg")
                .unitWeightKg(new BigDecimal("2.00"))
                .mrp(new BigDecimal("300.00"))
                .groupPrice(new BigDecimal("220.00"))
                .isActive(true)
                .build());

        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(AddToCartRequest.builder()
                                .productId(disposableProduct.getId())
                                .quantity(1)
                                .build())))
                .andExpect(status().isCreated());

        disposableProduct.setIsActive(false);
        productRepository.saveAndFlush(disposableProduct);

        mockMvc.perform(post("/api/v1/orders/checkout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", containsString("currently unavailable")));

        // Duplicate pledge on same batch blocked; expired paymentDueAt blocked
        GroupPurchase customBatch = groupPurchaseRepository.saveAndFlush(GroupPurchase.builder()
                .batchCode("HYD-GUARD-" + uniqueSuffix())
                .product(productRepository.findAll().stream().filter(Product::getIsActive).findFirst().orElseThrow())
                .targetQuantity(10)
                .currentQuantity(0)
                .householdLimit(3)
                .status(GroupPurchaseStatus.OPEN)
                .deadline(LocalDateTime.now().plusDays(1))
                .build());

        MvcResult pledgeRes = mockMvc.perform(post("/api/v1/batches/" + customBatch.getId() + "/pledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(JoinGroupRequest.builder().quantity(1).build())))
                .andExpect(status().isCreated())
                .andReturn();
        long pledgeId = objectMapper.readTree(pledgeRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/batches/" + customBatch.getId() + "/pledge")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(JoinGroupRequest.builder().quantity(1).build())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", containsString("already have an active pledge")));

        GroupParticipant participant = groupParticipantRepository.findById(pledgeId).orElseThrow();
        participant.setStatus(GroupParticipantStatus.PAYMENT_PENDING);
        participant.setPaymentDueAt(LocalDateTime.now().minusMinutes(5));
        groupParticipantRepository.saveAndFlush(participant);

        mockMvc.perform(post("/api/v1/batches/pledges/" + pledgeId + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitUtrRequest("987654321012"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", containsString("expired")));
    }

    @Test
    @DisplayName("Full workflow (Browse -> Cart volume discount -> Delivery -> Checkout -> UTR Pay -> DB consistency) & CORS")
    void fullWorkflowAndCorsVerified() throws Exception {
        // Verify CORS allows configured origin and blocks untrusted origin
        mockMvc.perform(options("/api/v1/products")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mockMvc.perform(options("/api/v1/products")
                        .header(HttpHeaders.ORIGIN, "https://untrusted-site.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        String token = registerAndGetToken("FullFlow");
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        MvcResult productsRes = mockMvc.perform(get("/api/v1/products")).andExpect(status().isOk()).andReturn();
        long productId = objectMapper.readTree(productsRes.getResponse().getContentAsString())
                .path("data").path("content").get(0).path("id").asLong();

        mockMvc.perform(get("/api/v1/products/" + productId)).andExpect(status().isOk());

        // Add qty 5 to trigger 4% tier volume discount & verify cart pricing
        mockMvc.perform(post("/api/v1/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(AddToCartRequest.builder()
                                .productId(productId)
                                .quantity(5)
                                .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.totalItems").value(5))
                .andExpect(jsonPath("$.data.applicableDiscounts", greaterThan(0.0)));

        // Switch to HOME_DELIVERY with address and verify delivery fee > 0
        mockMvc.perform(put("/api/v1/cart/fulfillment")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateFulfillmentRequest.builder()
                                .fulfillmentType(FulfillmentType.HOME_DELIVERY)
                                .deliveryAddress("Villa 8, Jubilee Hills, Hyderabad 500033")
                                .build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveryFee", greaterThan(0.0)));

        // Checkout creates Order and clears Cart
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/orders/checkout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.orderNumber", startsWith("GC-ORD-")))
                .andExpect(jsonPath("$.data.paymentStatus").value("PENDING"))
                .andReturn();
        long orderId = objectMapper.readTree(checkoutRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/cart")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));

        // Pay order via UTR and verify OrderDetail & persisted Order entity match
        mockMvc.perform(post("/api/v1/orders/" + orderId + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitUtrRequest("429810239410"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.utrReference").value("429810239410"))
                .andExpect(jsonPath("$.data.pickupPin", startsWith("PKP-")));

        Order persistedOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(persistedOrder.getPaymentStatus()).isEqualTo("VERIFIED");
        assertThat(persistedOrder.getUtrReference()).isEqualTo("429810239410");
        assertThat(persistedOrder.getPickupPin()).startsWith("PKP-");

        mockMvc.perform(get("/api/v1/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderNumber").value(persistedOrder.getOrderNumber()))
                .andExpect(jsonPath("$.data.finalTotal").value(persistedOrder.getFinalTotal().doubleValue()));
    }
}
