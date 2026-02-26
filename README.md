# Stockora - Microservices SaaS Inventory Management

Stockora is a complete, production-ready microservices-based inventory and order management SaaS system built with Java 17, Spring Boot, Spring Data JPA, Hibernate, MySQL, and Docker.

## Architecture

The system consists of three independent microservices that communicate via REST APIs (RestTemplate):

1. **Product Service (Port 8081)**: Manages product catalog with pricing and descriptions.
2. **Inventory Service (Port 8082)**: Manages stock levels, validates internal product existence via REST, and provides stock deduction synchronization.
3. **Order Service (Port 8083)**: Manages customer orders, guarantees transactional integrity via declarative `@Transactional`, validates products, and deducts inventory synchronously.

All services share a standard layered architecture (Controller -> Service -> Repository), have centralized GlobalExceptionHandlers, and are secured by a custom `x-api-key` filter.

Each service has its own dedicated MySQL database (`product_db`, `inventory_db`, `order_db`).

---

## Running the Application Locally

The entire system is containerized. You do not need to install Maven, Java, or MySQL on your host machine to run it, only Docker.

### Prerequisites
- Docker and Docker Compose installed.

### Step-by-Step Run Instructions

1. **Navigate to the root directory**:
   ```bash
   cd ./Stockora
   ```

2. **Run Docker Compose**:
   ```bash
   docker-compose up --build -d
   ```
   *Note: This will download MySQL, build the Java binaries via a multi-stage Maven build, and start all services. The `init.sql` script automatically creates the necessary databases.*

3. **Verify Containers**:
   ```bash
   docker-compose ps
   ```
   You should see `stockora-mysql`, `product-service`, `inventory-service`, and `order-service` running.

---

## Testing the APIs

All APIs require the `x-api-key` header set to `stockora-secret-key` (configurable via environment variables).

### 1. Product Service
**Create a Product:**
```bash
curl -X POST http://localhost:8081/api/products \
-H "Content-Type: application/json" \
-H "x-api-key: stockora-secret-key" \
-d '{"sku": "LAP001", "name": "Laptop", "price": 1200.00}'
```
*Note down the returned `id` (e.g., `1`).*

### 2. Inventory Service
**Add Stock:**
```bash
curl -X POST http://localhost:8082/api/inventory/add \
-H "Content-Type: application/json" \
-H "x-api-key: stockora-secret-key" \
-d '{"productId": 1, "quantity": 50}'
```

### 3. Order Service
**Create an Order:**
```bash
curl -X POST http://localhost:8083/api/orders \
-H "Content-Type: application/json" \
-H "x-api-key: stockora-secret-key" \
-d '{
    "items": [
        {"productId": 1, "quantity": 2}
    ]
}'
```
*If successful, the inventory will be reduced implicitly. If you try to order 100 laptops, it will throw a `400 Bad Request` directly sourced from the Inventory Service Exception.*

---

## Deployment Instructions (Render or Railway)

The system is completely 12-factor ready and configurable via Environment Variables.

### 1. Database Provisioning
- Spin up a Managed MySQL instance on Railway or Render.
- Create three distinct logical databases: `product_db`, `inventory_db`, `order_db`.
- Obtain the unified database connection URL.

### 2. Service Deployment
Create a new service for each folder (`product-service`, `inventory-service`, `order-service`).
- Choose **"Deploy from Dockerfile"** on Railway / Render.
- Set the root directory for each respective service (e.g., `product-service`).

### 3. Environment Variables
Inject the following Environment Variables into each deployed App:

**Global variables for all apps:**
- `API_KEY`: Generate a secure UUID or string (e.g., `production-secure-key`).
- `SPRING_DATASOURCE_USERNAME`: your-db-username
- `SPRING_DATASOURCE_PASSWORD`: your-db-password

**Product Service Variables:**
- `SPRING_DATASOURCE_URL`: jdbc:mysql://your-db-host:3306/product_db?...

**Inventory Service Variables:**
- `SPRING_DATASOURCE_URL`: jdbc:mysql://your-db-host:3306/inventory_db?...
- `PRODUCT_SERVICE_URL`: https://[your-deployed-product-service-url]

**Order Service Variables:**
- `SPRING_DATASOURCE_URL`: jdbc:mysql://your-db-host:3306/order_db?...
- `PRODUCT_SERVICE_URL`: https://[your-deployed-product-service-url]
- `INVENTORY_SERVICE_URL`: https://[your-deployed-inventory-service-url]

Deployment will automatically build the images identical to how they run locally and connect them successfully.
