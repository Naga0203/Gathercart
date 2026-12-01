# GatherCart

> **Buy together. Pay less.**  
> Neighbourhood group-buying grocery platform for India.

---

## Key Features

- **Cooperative & Wholesale Sourcing**: Connect direct-from-mill and farmer co-ops with residential apartment clusters.
- **Group Purchase Batches**: Live pooling of item demand with target quotas, lock thresholds, and real-time progress bars.
- **Dynamic Volume Discounting**: Tiered savings curve from 4% at 5 units up to 20% at 25 units, enforced with vendor cost floor protection.
- **Flexible Fulfillment**:
  - *Store / Hub Pickup*: Free pickup at community hubs (e.g. Madhapur Community Hub, Hyderabad).
  - *Home Delivery*: Doorstep delivery with base fee plus dynamic per-kg weight surcharge.
- **Cart & Order Lifecycle**: Persistent shopping cart, atomic checkout, unique order numbering, and order history tracking.
- **Spring Security & JWT Auth**: Stateless Bearer token authentication, BCrypt password hashing, and role-based access control (Customer, Admin).
- **Responsive 3-Mode Theme System**: Light, Warm/Dark, and High-Contrast system-adaptive theme toggle.

---

## UI Gallery & Interactive Walkthrough

Explore the core user journey from collective batch discovery to digital pickup tokens:

| 1. Active Offers (`HomePage`) | 2. User Registration (`RegisterPage`) | 3. Offer Details & Quota (`OfferDetailPage`) |
|:---:|:---:|:---:|
| <img src="Screens/screen1.png" width="260" alt="Home - Group Offers Grid" /> | <img src="Screens/screen2.png" width="260" alt="Neighborhood Member Registration" /> | <img src="Screens/screen3.png" width="260" alt="Offer Detail & Batch Timeline" /> |
| Discover live wholesale batches & cluster metrics | Register with local apartment cluster and phone | Inspect co-op source, batch progress, and deadlines |

| 4. Tiered Pricing & Ledger (`JoinBatchModal`) | 5. Community Sourcing (`HowItWorksPage`) | 6. Digital QR Pickup Pass (`PickupTokenPage`) |
|:---:|:---:|:---:|
| <img src="Screens/screen4.png" width="340" alt="Join Batch Modal & Dynamic Pricing Ledger" /> | <img src="Screens/screen5.png" width="260" alt="How Collective Buying Works" /> | <img src="Screens/screen7.png" width="260" alt="Digital Pickup Token & Verification" /> |
| Dynamic volume discounts (4% to 20%) & live breakdown | Direct mill-to-hub workflow & savings explanation | Contactless verification pass at the Madhapur Hub |

| 7. My Orders & Lifecycle Tracking (`MyOrdersPage`) |
|:---:|
| <img src="Screens/screen6.png" width="300" alt="Orders and Pledges Dashboard" /> |
| Track order statuses from Placed to Confirmed & Ready for Pickup |

---

## Technology Stack

- **Frontend**: React 19, TypeScript 7, Vite 8, Tailwind CSS 3, React Router 7, Lucide React, Axios
- **Backend**: Java 21, Spring Boot 3.3.5, Spring Web, Spring Security (Stateless JWT via JJWT 0.12.6, BCrypt), Spring Data JPA / Hibernate 6.5, Maven
- **Database**: Supabase PostgreSQL 17 (Managed PostgreSQL via `org.postgresql.Driver` & HikariCP; H2 `MODE=MySQL` for isolated test runs)
- **API**: RESTful APIs (`/api/v1`) with standardized `ApiResponse<T>` envelope
- **Testing**: JUnit 5, Mockito, Spring Boot Test (`@WebMvcTest`, `@DataJpaTest`, `@SpringBootTest`) + `oxlint` / Vite production check

---

## Project Structure

```
GatherCart/
├── frontend/             # React + Vite + TypeScript + Tailwind CSS
│   ├── src/
│   │   ├── assets/       # Static assets and icons
│   │   ├── components/   # Shared reusable UI components
│   │   ├── config/       # App constants and configuration
│   │   ├── features/     # Feature-level state and logic (Theme, etc.)
│   │   ├── hooks/        # Custom React hooks
│   │   ├── layouts/      # App shell and page layouts
│   │   ├── pages/        # Route page views
│   │   ├── services/     # Centralized Axios API client and endpoints
│   │   ├── types/        # TypeScript data models and API types
│   │   └── utils/        # Formatting and helper utilities
│   ├── .env              # Frontend API base URL configuration
│   └── package.json
│
├── backend/              # Java 21 + Spring Boot + Supabase PostgreSQL
│   ├── src/main/java/com/gathercart/
│   │   ├── config/       # CORS, WebMvc, Security configurations
│   │   ├── controller/   # REST Controllers (HealthController, RootController, etc.)
│   │   ├── service/      # Business logic service contracts and implementations
│   │   ├── repository/   # Spring Data JPA repositories
│   │   ├── entity/       # JPA entities and BaseEntity audit superclass
│   │   ├── dto/          # Request and Response Data Transfer Objects
│   │   ├── exception/    # GlobalExceptionHandler, BusinessException, ResourceNotFoundException
│   │   ├── mapper/       # Entity to DTO mappers
│   │   ├── validation/   # Custom validators and validation groups
│   │   └── common/       # ApiResponse envelope, shared utilities
│   ├── src/main/resources/
│   │   └── application.yml
│   ├── .env              # Supabase database credentials, API key, and server port
│   ├── .env.example      # Template for environment variables
│   └── pom.xml
│
├── Screens/              # Authoritative UI Reference Screenshots (7 screens)
├── DEVELOPMENT_PLAN.md   # Multi-phase development roadmap
├── DATABASE_DESIGN.md    # Supabase PostgreSQL relational schema & constraints
├── API_CONTRACT.md       # Standardized REST endpoint specifications
└── README.md
```

---

## Quick Start (Local Development)

### 1. Prerequisites
- **Java 21 LTS**
- **Maven 3.9+**
- **Node.js 20+** and **npm**
- **Supabase PostgreSQL** project (or a local PostgreSQL 15+ instance).
  > *Note on MySQL vs PostgreSQL*: Phase 0 initially planned MySQL, and Phase 1 migrated the backend driver/dialect to **Supabase PostgreSQL** (`org.postgresql.Driver`). No `mysql-connector-j` driver is bundled; automated tests use in-memory **H2** (`MODE=MySQL`) via `backend/src/test/resources/application-test.yml`. To use MySQL instead, add `com.mysql:mysql-connector-j` to `backend/pom.xml` and override `DATABASE_DRIVER=com.mysql.cj.jdbc.Driver` and `HIBERNATE_DIALECT=org.hibernate.dialect.MySQLDialect`.

---

### 2. Install Dependencies & Configure Environment

#### Backend Dependencies & Configuration
1. Resolve Maven dependencies:
   ```bash
   cd backend
   mvn dependency:resolve
   ```
2. Copy `backend/.env.example` to `backend/.env` and populate your database and JWT credentials:
   ```env
   SERVER_PORT=8081
   SUPABASE_URL=https://your-project-id.supabase.co
   SUPABASE_KEY=your-supabase-anon-or-service-role-key
   DATABASE_URL=jdbc:postgresql://aws-0-ap-south-1.pooler.supabase.com:6543/postgres?sslmode=require&prepareThreshold=0
   DATABASE_USERNAME=postgres
   DATABASE_PASSWORD=your-database-password
   DATABASE_DRIVER=org.postgresql.Driver
   JPA_DDL_AUTO=update
   JPA_SHOW_SQL=false
   HIBERNATE_DIALECT=org.hibernate.dialect.PostgreSQLDialect
   CORS_ALLOWED_ORIGINS=http://localhost:5173,http://localhost:3000
   JWT_SECRET=replace-with-a-strong-random-secret-at-least-32-characters
   JWT_EXPIRATION_MS=86400000
   ```
   > Never commit `.env` files or real credentials. Using Supabase's transaction pooler on port `6543` requires `?sslmode=require&prepareThreshold=0`.

#### Frontend Dependencies & Configuration
1. Install npm packages and configure `.env` from `frontend/.env.example`:
   ```bash
   cd frontend
   npm install
   ```
2. Ensure `frontend/.env` sets:
   ```env
   VITE_API_BASE_URL=http://localhost:8081/api/v1
   ```

---

### 3. Run the Backend

```bash
cd backend
mvn spring-boot:run
```

- API Base: `http://localhost:8081/api/v1`
- Root Info: `http://localhost:8081/`
- Health check: `http://localhost:8081/api/v1/health`

On startup against an empty schema, `DataInitializer` seeds categories, co-op profiles, 6 sample products, active group batches, and demo accounts (`ananya.sharma@example.com` and `admin@gathercart.com`) for local verification.

---

### 4. Run the Frontend

```bash
cd frontend
npm run dev
```

- UI starts at: `http://localhost:5173`

---

### 5. Execute Tests & Verification

#### Backend Tests (120 automated JUnit / Mockito / JPA / Security Integration Tests)
```bash
cd backend
mvn test
```
Runs 120 tests across controller slices (`@WebMvcTest`), services & pricing curves (Mockito), database constraints/cascades/rollbacks (`@DataJpaTest` with H2), and end-to-end security & workflow integration (`@SpringBootTest` + `MockMvc`).

#### Frontend Typecheck, Production Build & Lint
```bash
cd frontend
npm run build
npm run lint
```
Validates TypeScript compilation (`tsc -b`), builds the Vite bundle into `dist/`, and runs `oxlint`.

---

## Development Milestones

| Phase | Description | Status |
|-------|-------------|--------|
| **Phase 0** | Project Discovery, UI Analysis, Planning Documents | ✅ Complete |
| **Phase 1** | Full-Stack Foundation (React + Vite + Spring Boot + Supabase PostgreSQL) | ✅ Complete |
| **Phase 2** | UI Foundation, Shell & 3-Mode Theme System | ✅ Complete |
| **Phase 3** | Product Discovery & Catalog Browsing | ✅ Complete |
| **Phase 4** | Batches & Group Buying (Pledges, Locking, Limits) | ✅ Complete |
| **Phase 5** | My Orders & Order Lifecycle Dashboard | ✅ Complete |
| **Phase 6** | Fulfillment, Volume Discounting & Delivery Pricing | ✅ Complete |
| **Phase 7** | Spring Security & JWT Authentication | ✅ Complete |
| **Phase 8** | Application Enhancements & Edge Cases | ✅ Complete |
| **Phase 9** | Integration Testing, Security Audit & Stabilization | ✅ Backend/API/Security Verified (Live Chrome UI walkthrough blocked on missing `DevToolsActivePort`) |
