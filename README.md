# Sistem Microservices Order & Product

Proyek ini adalah implementasi arsitektur **Microservices** menggunakan **Spring Boot** untuk sistem manajemen Order dan Product. Sistem ini mendemonstrasikan komunikasi antar service menggunakan **OpenFeign** (synchronous) dan **RabbitMQ** (asynchronous messaging).

---

## 📋 Daftar Isi

- [Arsitektur Sistem](#-arsitektur-sistem)
- [Flow Aplikasi](#-flow-aplikasi)
- [Teknologi yang Digunakan](#-teknologi-yang-digunakan)
- [Struktur Proyek](#-struktur-proyek)
- [Prasyarat](#-prasyarat)
- [Cara Menjalankan Aplikasi](#-cara-menjalankan-aplikasi)
- [API Endpoints](#-api-endpoints)
- [Contoh Testing dengan cURL](#-contoh-testing-dengan-curl)
- [Akses H2 Database Console](#-akses-h2-database-console)
- [Akses RabbitMQ Management UI](#-akses-rabbitmq-management-ui)
- [Penjelasan Detail Flow](#-penjelasan-detail-flow)
- [Troubleshooting](#-troubleshooting)

---

## 🏗 Arsitektur Sistem

Sistem ini terdiri dari 2 microservices yang berkomunikasi menggunakan 2 pattern berbeda:

```
┌─────────────────────────────────────────────────────────────────┐
│                      MICROSERVICES ARCHITECTURE                  │
└─────────────────────────────────────────────────────────────────┘

┌──────────────────┐                           ┌──────────────────┐
│                  │                           │                  │
│  ORDER SERVICE   │                           │ PRODUCT SERVICE  │
│  (Port: 8083)    │                           │  (Port: 8082)    │
│                  │                           │                  │
│  - Create Order  │                           │  - CRUD Product  │
│  - Check Order   │                           │  - Update Stock  │
│                  │                           │  - Get Product   │
└────────┬─────────┘                           └─────────┬────────┘
         │                                               │
         │                                               │
         │  1️⃣ Synchronous Call (OpenFeign)            │
         │  GET /api/products/{id}                      │
         │  (Cek ketersediaan stock)                    │
         └─────────────────────────────────────────────►│
         │                                               │
         │  2️⃣ Response (Product Data)                 │
         │◄─────────────────────────────────────────────┘
         │                                               │
         │                                               │
         │              ┌──────────────────┐             │
         │              │                  │             │
         │              │    RABBITMQ      │             │
         │              │  (Port: 5672)    │             │
         │              │                  │             │
         │              │  Exchange:       │             │
         │              │  stock.exchange  │             │
         │              │                  │             │
         │              │  Queue:          │             │
         │              │  stock.queue     │             │
         │              └────────┬─────────┘             │
         │                       │                       │
         │  3️⃣ Publish Message   │                      │
         │  (Stock Update)       │                       │
         └──────────────────────►│                       │
                                 │                       │
                                 │  4️⃣ Consume Message  │
                                 │  (Update Stock in DB) │
                                 └──────────────────────►│
         
┌──────────────────┐                           ┌──────────────────┐
│                  │                           │                  │
│  H2 Database     │                           │  H2 Database     │
│  (orderdb)       │                           │  (productdb)     │
│                  │                           │                  │
└──────────────────┘                           └──────────────────┘
```

### Penjelasan Arsitektur:

1. **Order Service**: Bertanggung jawab untuk menangani pembuatan order
2. **Product Service**: Bertanggung jawab untuk mengelola produk dan stok
3. **OpenFeign**: Digunakan untuk komunikasi synchronous (Order → Product)
4. **RabbitMQ**: Digunakan untuk komunikasi asynchronous (Order → Product)
5. **H2 Database**: Database in-memory untuk masing-masing service

---

## 🔄 Flow Aplikasi

### Flow Pembuatan Order:

```
┌─────────┐
│ Client  │
└────┬────┘
     │
     │ POST /api/orders
     │ { "productId": 1, "quantity": 2 }
     ▼
┌────────────────────────────────────────────┐
│ ORDER SERVICE                              │
│                                            │
│ 1️⃣ Terima request create order            │
│    ├─ Validasi request                    │
│    └─ Extract productId & quantity        │
└────┬───────────────────────────────────────┘
     │
     │ 2️⃣ Call Product Service (OpenFeign)
     │    GET /api/products/{productId}
     ▼
┌────────────────────────────────────────────┐
│ PRODUCT SERVICE                            │
│                                            │
│ 3️⃣ Cari product di database               │
│    ├─ Validasi product exists             │
│    ├─ Cek stock tersedia                  │
│    └─ Return product data                 │
└────┬───────────────────────────────────────┘
     │
     │ 4️⃣ Response Product Data
     ▼
┌────────────────────────────────────────────┐
│ ORDER SERVICE                              │
│                                            │
│ 5️⃣ Validasi stock mencukupi               │
│    ├─ Jika stock < quantity → Error       │
│    └─ Jika stock >= quantity → Lanjut     │
│                                            │
│ 6️⃣ Simpan order ke database               │
│    ├─ Status: PENDING                     │
│    └─ Calculate total price               │
│                                            │
│ 7️⃣ Publish message ke RabbitMQ            │
│    ├─ Exchange: stock.exchange            │
│    ├─ Routing Key: stock.update           │
│    └─ Payload: {productId, quantity}      │
└────┬───────────────────────────────────────┘
     │
     │ 8️⃣ Message dikirim ke RabbitMQ
     ▼
┌────────────────────────────────────────────┐
│ RABBITMQ                                   │
│                                            │
│ 9️⃣ Route message ke queue                 │
│    └─ Queue: stock.queue                  │
└────┬───────────────────────────────────────┘
     │
     │ 🔟 Consume message
     ▼
┌────────────────────────────────────────────┐
│ PRODUCT SERVICE                            │
│                                            │
│ 1️⃣1️⃣ StockUpdateConsumer menerima message│
│    ├─ Extract productId & quantity        │
│    ├─ Cari product di database            │
│    ├─ Kurangi stock                       │
│    │   newStock = currentStock - quantity │
│    └─ Update product di database          │
└────────────────────────────────────────────┘
```

---

## 🛠 Teknologi yang Digunakan

| Teknologi | Versi | Kegunaan |
|-----------|-------|----------|
| **Java** | 17 | Programming Language |
| **Spring Boot** | 3.2.1 | Framework untuk microservices |
| **Spring Cloud OpenFeign** | 2023.0.x | Synchronous REST communication |
| **Spring AMQP** | - | RabbitMQ integration |
| **RabbitMQ** | 3-management | Message broker untuk asynchronous communication |
| **H2 Database** | - | In-memory database |
| **Lombok** | 1.18.30 | Mengurangi boilerplate code |
| **Maven** | - | Build tool & dependency management |
| **Docker Compose** | 3.8 | Container orchestration untuk RabbitMQ |

---

## 📁 Struktur Proyek

```
microservices-product/
│
├── docker-compose.yml          # RabbitMQ container configuration
│
├── order/                      # Order Service
│   ├── src/
│   │   └── main/
│   │       ├── java/com/fanxan/order/
│   │       │   ├── controller/
│   │       │   │   └── OrderController.java
│   │       │   ├── service/
│   │       │   │   └── OrderService.java
│   │       │   ├── repository/
│   │       │   │   └── OrderRepository.java
│   │       │   ├── entity/
│   │       │   │   └── Order.java
│   │       │   ├── dto/
│   │       │   │   ├── CreateOrderRequest.java
│   │       │   │   ├── OrderResponse.java
│   │       │   │   ├── ProductResponse.java
│   │       │   │   ├── StockUpdateMessage.java
│   │       │   │   └── ApiResponse.java
│   │       │   ├── config/
│   │       │   │   ├── ProductServiceClient.java  # OpenFeign Client
│   │       │   │   └── RabbitMQConfig.java
│   │       │   ├── exception/
│   │       │   │   ├── GlobalExceptionHandler.java
│   │       │   │   ├── ProductNotFoundException.java
│   │       │   │   └── InsufficientStockException.java
│   │       │   └── OrderApplication.java
│   │       └── resources/
│   │           └── application.yaml
│   └── pom.xml
│
└── product/                    # Product Service
    ├── src/
    │   └── main/
    │       ├── java/com/fanxan/product/
    │       │   ├── controller/
    │       │   │   └── ProductController.java
    │       │   ├── service/
    │       │   │   └── ProductService.java
    │       │   ├── repository/
    │       │   │   └── ProductRepository.java
    │       │   ├── entity/
    │       │   │   └── Product.java
    │       │   ├── dto/
    │       │   │   ├── CreateProductRequest.java
    │       │   │   ├── ProductResponse.java
    │       │   │   ├── StockUpdateMessage.java
    │       │   │   └── ApiResponse.java
    │       │   ├── config/
    │       │   │   └── RabbitMQConfig.java
    │       │   ├── messaging/
    │       │   │   └── StockUpdateConsumer.java  # RabbitMQ Consumer
    │       │   ├── exception/
    │       │   │   ├── GlobalExceptionHandler.java
    │       │   │   ├── ProductNotFoundException.java
    │       │   │   └── InsufficientStockException.java
    │       │   └── ProductApplication.java
    │       └── resources/
    │           └── application.yaml
    └── pom.xml
```

---

## 📦 Prasyarat

Pastikan sistem Anda sudah terinstall:

- **Java 17** atau lebih tinggi - [Download](https://www.oracle.com/java/technologies/javase/jdk17-archive-downloads.html)
- **Maven 3.6+** - [Download](https://maven.apache.org/download.cgi)
- **Docker & Docker Compose** - [Download](https://www.docker.com/products/docker-desktop)

Verifikasi instalasi:

```bash
java -version    # Output: java version "17.x.x"
mvn -version     # Output: Apache Maven 3.x.x
docker --version # Output: Docker version 20.x.x
```

---

## 🚀 Cara Menjalankan Aplikasi

### Step 1: Clone atau Navigate ke Project Directory

```bash
cd /Users/fannanfauzan/Documents/fan-code/materi/microservices-product
```

### Step 2: Jalankan RabbitMQ dengan Docker Compose

```bash
# Jalankan RabbitMQ di background
docker-compose up -d

# Verifikasi RabbitMQ berjalan
docker ps
```

Output yang diharapkan:
```
CONTAINER ID   IMAGE                   STATUS         PORTS
xxx            rabbitmq:3-management   Up 10 seconds  0.0.0.0:5672->5672/tcp, 0.0.0.0:15672->15672/tcp
```

### Step 3: Build Semua Services

```bash
# Build Product Service
cd product
mvn clean install
cd ..

# Build Order Service
cd order
mvn clean install
cd ..
```

### Step 4: Jalankan Product Service (HARUS DIJALANKAN PERTAMA)

Buka terminal baru dan jalankan:

```bash
cd product
mvn spring-boot:run
```

Tunggu sampai muncul log:
```
Started ProductApplication in X.XXX seconds
```

> ⚠️ **PENTING**: Product Service harus dijalankan PERTAMA karena Order Service akan memanggil Product Service saat startup untuk validasi.

### Step 5: Jalankan Order Service

Buka terminal baru lagi dan jalankan:

```bash
cd order
mvn spring-boot:run
```

Tunggu sampai muncul log:
```
Started OrderApplication in X.XXX seconds
```

### Step 6: Verifikasi Semua Service Berjalan

Anda sekarang memiliki:
- ✅ **RabbitMQ** berjalan di port `5672` (AMQP) dan `15672` (Management UI)
- ✅ **Product Service** berjalan di port `8082`
- ✅ **Order Service** berjalan di port `8083`

---

## 📡 API Endpoints

### Product Service (Port 8082)

| Method | Endpoint | Deskripsi | Request Body |
|--------|----------|-----------|--------------|
| `POST` | `/api/products` | Membuat produk baru | `CreateProductRequest` |
| `GET` | `/api/products` | Mendapatkan semua produk | - |
| `GET` | `/api/products/{id}` | Mendapatkan produk berdasarkan ID | - |
| `PUT` | `/api/products/{id}/stock` | Update stock produk | Query param: `stock` |

### Order Service (Port 8083)

| Method | Endpoint | Deskripsi | Request Body |
|--------|----------|-----------|--------------|
| `POST` | `/api/orders` | Membuat order baru | `CreateOrderRequest` |

### Request/Response Format

#### CreateProductRequest
```json
{
  "name": "Laptop Gaming",
  "price": 15000000,
  "stock": 10
}
```

#### CreateOrderRequest
```json
{
  "productId": 1,
  "quantity": 2
}
```

#### ApiResponse (Success)
```json
{
  "success": true,
  "message": "Product created successfully",
  "data": {
    "id": 1,
    "name": "Laptop Gaming",
    "price": 15000000,
    "stock": 10
  }
}
```

#### ApiResponse (Error)
```json
{
  "success": false,
  "message": "Product not found with id: 99",
  "data": null
}
```

---

## 🧪 Contoh Testing dengan cURL

### 1. Membuat Produk Baru

```bash
curl -X POST http://localhost:8082/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Laptop Gaming ROG",
    "price": 25000000,
    "stock": 15
  }'
```

**Response:**
```json
{
  "success": true,
  "message": "Product created successfully",
  "data": {
    "id": 1,
    "name": "Laptop Gaming ROG",
    "price": 25000000,
    "stock": 15
  }
}
```

### 2. Membuat Produk Lainnya

```bash
curl -X POST http://localhost:8082/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "iPhone 15 Pro Max",
    "price": 20000000,
    "stock": 25
  }'
```

```bash
curl -X POST http://localhost:8082/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Samsung Galaxy S24 Ultra",
    "price": 18000000,
    "stock": 30
  }'
```

### 3. Mendapatkan Semua Produk

```bash
curl -X GET http://localhost:8082/api/products
```

**Response:**
```json
{
  "success": true,
  "message": "Products retrieved successfully",
  "data": [
    {
      "id": 1,
      "name": "Laptop Gaming ROG",
      "price": 25000000,
      "stock": 15
    },
    {
      "id": 2,
      "name": "iPhone 15 Pro Max",
      "price": 20000000,
      "stock": 25
    },
    {
      "id": 3,
      "name": "Samsung Galaxy S24 Ultra",
      "price": 18000000,
      "stock": 30
    }
  ]
}
```

### 4. Mendapatkan Produk Berdasarkan ID

```bash
curl -X GET http://localhost:8082/api/products/1
```

**Response:**
```json
{
  "success": true,
  "message": "Product retrieved successfully",
  "data": {
    "id": 1,
    "name": "Laptop Gaming ROG",
    "price": 25000000,
    "stock": 15
  }
}
```

### 5. Membuat Order (Happy Path - Stock Mencukupi)

```bash
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "productId": 1,
    "quantity": 3
  }'
```

**Response:**
```json
{
  "success": true,
  "message": "Order created successfully",
  "data": {
    "id": 1,
    "productId": 1,
    "productName": "Laptop Gaming ROG",
    "quantity": 3,
    "pricePerUnit": 25000000,
    "totalPrice": 75000000,
    "status": "PENDING"
  }
}
```

**Apa yang terjadi di backend:**
1. ✅ Order Service menerima request
2. ✅ Order Service memanggil Product Service via OpenFeign untuk cek produk
3. ✅ Product Service mengembalikan data produk dengan stock = 15
4. ✅ Order Service validasi: 3 <= 15 (OK)
5. ✅ Order disimpan ke database dengan status PENDING
6. ✅ Order Service mengirim message ke RabbitMQ
7. ✅ Product Service consumer menerima message
8. ✅ Product Service update stock: 15 - 3 = 12

### 6. Verifikasi Stock Berkurang

```bash
curl -X GET http://localhost:8082/api/products/1
```

**Response:**
```json
{
  "success": true,
  "message": "Product retrieved successfully",
  "data": {
    "id": 1,
    "name": "Laptop Gaming ROG",
    "price": 25000000,
    "stock": 12    // ✅ Stock berkurang dari 15 menjadi 12
  }
}
```

### 7. Membuat Order dengan Stock Tidak Mencukupi

```bash
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "productId": 1,
    "quantity": 20
  }'
```

**Response:**
```json
{
  "success": false,
  "message": "Insufficient stock for product: Laptop Gaming ROG. Available: 12, Requested: 20",
  "data": null
}
```

**Apa yang terjadi:**
- ❌ Order Service validasi gagal karena stock (12) < quantity (20)
- ❌ Order TIDAK dibuat
- ❌ Message TIDAK dikirim ke RabbitMQ
- ❌ Stock TIDAK berubah

### 8. Membuat Order dengan Product Tidak Ditemukan

```bash
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{
    "productId": 999,
    "quantity": 1
  }'
```

**Response:**
```json
{
  "success": false,
  "message": "Product not found with id: 999",
  "data": null
}
```

### 9. Update Stock Manual (Opsional)

```bash
curl -X PUT "http://localhost:8082/api/products/1/stock?stock=50"
```

**Response:**
```json
{
  "success": true,
  "message": "Stock updated successfully",
  "data": {
    "id": 1,
    "name": "Laptop Gaming ROG",
    "price": 25000000,
    "stock": 50    // Stock di-update manual menjadi 50
  }
}
```

### 10. Testing dengan Multiple Orders

```bash
# Order 1
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 2, "quantity": 5}'

# Order 2
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 2, "quantity": 3}'

# Order 3
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 3, "quantity": 10}'
```

### 11. Testing Validation Error

```bash
# Missing quantity
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 1}'

# Quantity harus lebih dari 0
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 1, "quantity": 0}'

# Quantity negative
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 1, "quantity": -5}'
```

---

## 🗄 Akses H2 Database Console

### Product Service Database

URL: http://localhost:8082/h2-console

**JDBC URL**: `jdbc:h2:mem:productdb`  
**Username**: `sa`  
**Password**: (kosong)

Query untuk cek data:
```sql
SELECT * FROM product;
```

### Order Service Database

URL: http://localhost:8083/h2-console

**JDBC URL**: `jdbc:h2:mem:orderdb`  
**Username**: `sa`  
**Password**: (kosong)

Query untuk cek data:
```sql
SELECT * FROM orders;
```

---

## 🐰 Akses RabbitMQ Management UI

URL: http://localhost:15672

**Username**: `guest`  
**Password**: `guest`

### Apa yang bisa dilihat di RabbitMQ UI:

1. **Queues**: Lihat queue `stock.queue` dan jumlah message yang pending
2. **Exchanges**: Lihat exchange `stock.exchange` dan routing
3. **Connections**: Lihat koneksi dari Order Service dan Product Service
4. **Channels**: Lihat channel yang aktif

### Cara Monitoring Message:

1. Buka tab **Queues**
2. Klik `stock.queue`
3. Lihat **Messages** untuk melihat jumlah message
4. Click **Get messages** untuk melihat isi message

---

## 🔍 Penjelasan Detail Flow

### 1️⃣ Synchronous Communication (OpenFeign)

**Kenapa menggunakan OpenFeign?**
- Order Service perlu mendapatkan data produk secara **real-time**
- Perlu **validasi langsung** apakah produk ada dan stock mencukupi
- Jika gagal, Order Service bisa langsung **return error** ke client

**Konfigurasi OpenFeign:**

File: `order/src/main/java/com/fanxan/order/config/ProductServiceClient.java`

```java
@FeignClient(
    name = "product-service",
    url = "${product.service.url}"  // http://localhost:8082
)
public interface ProductServiceClient {
    
    @GetMapping("/api/products/{id}")
    ApiResponse<ProductResponse> getProductById(@PathVariable Long id);
}
```

**Flow:**
```
Order Service → HTTP GET → Product Service
              ← Response ←
```

### 2️⃣ Asynchronous Communication (RabbitMQ)

**Kenapa menggunakan RabbitMQ?**
- Update stock adalah operasi yang bisa dilakukan **asynchronous**
- Client tidak perlu **menunggu** stock di-update
- Jika Product Service sedang down, message akan **di-queue** dan diproses nanti
- **Loose coupling** antara services

**Konfigurasi RabbitMQ:**

Order Service (Publisher):
```java
@Configuration
public class RabbitMQConfig {
    @Value("${rabbitmq.exchange.name}")
    private String exchangeName;  // stock.exchange
    
    @Bean
    public TopicExchange exchange() {
        return new TopicExchange(exchangeName);
    }
}
```

Product Service (Consumer):
```java
@Component
public class StockUpdateConsumer {
    
    @RabbitListener(queues = "${rabbitmq.queue.name}")
    public void handleStockUpdate(StockUpdateMessage message) {
        // Update stock di database
    }
}
```

**Flow:**
```
Order Service → Publish Message → RabbitMQ Exchange → Queue → Product Service Consumer
```

### 3️⃣ Error Handling

Aplikasi ini memiliki **Global Exception Handler** yang menangani semua error:

**File**: `GlobalExceptionHandler.java` (ada di kedua service)

**Error Scenarios:**

| Error | HTTP Status | Message |
|-------|-------------|---------|
| Product Not Found | 404 | `Product not found with id: {id}` |
| Insufficient Stock | 400 | `Insufficient stock for product: {name}. Available: {available}, Requested: {requested}` |
| Validation Error | 400 | Pesan validasi dari bean validation |
| Other Errors | 500 | `An error occurred: {message}` |

**Contoh Response Error:**
```json
{
  "success": false,
  "message": "Insufficient stock for product: Laptop Gaming ROG. Available: 5, Requested: 10",
  "data": null
}
```

### 4️⃣ Data Persistence

**H2 Database Configuration:**

Kedua service menggunakan H2 in-memory database dengan konfigurasi:

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:productdb  # atau orderdb
    driver-class-name: org.h2.Driver
    username: sa
    password:
    
  jpa:
    hibernate:
      ddl-auto: create-drop  # Schema di-create saat startup, di-drop saat shutdown
    show-sql: true           # Log semua SQL query
```

**Catatan:** 
- Data akan **hilang** setiap kali aplikasi di-restart
- Cocok untuk development dan testing
- Untuk production, gunakan database permanen seperti PostgreSQL atau MySQL

---

## 🔧 Troubleshooting

### Problem 1: RabbitMQ Connection Refused

**Error:**
```
java.net.ConnectException: Connection refused
```

**Solution:**
```bash
# Pastikan RabbitMQ berjalan
docker ps

# Jika tidak berjalan, jalankan lagi
docker-compose up -d

# Cek logs
docker logs rabbitmq
```

### Problem 2: Port Already in Use

**Error:**
```
Port 8082 is already in use
```

**Solution:**
```bash
# Cek process yang menggunakan port
lsof -i :8082

# Kill process
kill -9 <PID>

# Atau ubah port di application.yaml
server:
  port: 8085  # Ganti dengan port lain
```

### Problem 3: Product Service Not Found (Feign Error)

**Error:**
```
feign.RetryableException: Connection refused executing GET http://localhost:8082/api/products/1
```

**Solution:**
- Pastikan **Product Service berjalan** di port 8082
- Cek logs Product Service untuk error startup
- Verifikasi URL di `order/src/main/resources/application.yaml`:
  ```yaml
  product:
    service:
      url: http://localhost:8082
  ```

### Problem 4: Stock Tidak Berkurang Setelah Order

**Possible Causes:**
1. RabbitMQ tidak berjalan
2. Product Service consumer tidak berjalan
3. Exchange/Queue configuration salah

**Debug Steps:**

```bash
# 1. Cek RabbitMQ Management UI
open http://localhost:15672

# 2. Cek apakah message masuk ke queue
# Buka Queues → stock.queue → lihat Messages

# 3. Cek logs Product Service
# Harusnya ada log: "Received stock update message..."
```

### Problem 5: Maven Build Failed

**Error:**
```
Failed to execute goal org.apache.maven.plugins:maven-compiler-plugin
```

**Solution:**
```bash
# Pastikan Java 17 terinstall
java -version

# Clean dan rebuild
mvn clean install -U

# Skip tests jika diperlukan
mvn clean install -DskipTests
```

### Problem 6: H2 Console Tidak Bisa Diakses

**Solution:**

Pastikan konfigurasi di `application.yaml`:
```yaml
spring:
  h2:
    console:
      enabled: true
      path: /h2-console
```

Pastikan menggunakan JDBC URL yang benar:
- Product: `jdbc:h2:mem:productdb`
- Order: `jdbc:h2:mem:orderdb`

---

## 📚 Konsep yang Dipelajari

Dari proyek ini, Anda akan memahami:

1. ✅ **Microservices Architecture Pattern**
   - Service decomposition
   - Database per service
   - Independent deployment

2. ✅ **Synchronous Communication**
   - REST API
   - OpenFeign declarative client
   - Request-Response pattern

3. ✅ **Asynchronous Communication**
   - Message Broker (RabbitMQ)
   - Publisher-Subscriber pattern
   - Event-driven architecture

4. ✅ **Spring Boot Best Practices**
   - Layered architecture (Controller → Service → Repository)
   - DTO pattern
   - Exception handling
   - Bean validation

5. ✅ **Docker & Containerization**
   - Docker Compose untuk development
   - Container networking

---

## 🎯 Skenario Testing Lengkap

Untuk memahami flow secara menyeluruh, ikuti skenario testing ini:

### Skenario 1: Happy Path - Order Success

```bash
# 1. Buat produk baru
curl -X POST http://localhost:8082/api/products \
  -H "Content-Type: application/json" \
  -d '{"name": "MacBook Pro M3", "price": 35000000, "stock": 10}'

# Output: Product ID = 1, Stock = 10

# 2. Cek produk
curl -X GET http://localhost:8082/api/products/1
# Output: Stock = 10

# 3. Buat order
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 1, "quantity": 3}'

# Output: Order created, Total = 105000000

# 4. Tunggu 2-3 detik (untuk RabbitMQ processing)

# 5. Cek produk lagi
curl -X GET http://localhost:8082/api/products/1
# Output: Stock = 7 (berkurang 3)

# 6. Cek RabbitMQ UI
# http://localhost:15672 → Queues → stock.queue
# Messages should be 0 (sudah diproses)
```

### Skenario 2: Error - Insufficient Stock

```bash
# 1. Order dengan quantity > stock
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 1, "quantity": 20}'

# Output: 400 Bad Request
# Message: "Insufficient stock... Available: 7, Requested: 20"

# 2. Stock tidak berubah
curl -X GET http://localhost:8082/api/products/1
# Output: Stock masih 7
```

### Skenario 3: Error - Product Not Found

```bash
# Order dengan product yang tidak ada
curl -X POST http://localhost:8083/api/orders \
  -H "Content-Type: application/json" \
  -d '{"productId": 999, "quantity": 1}'

# Output: 404 Not Found
# Message: "Product not found with id: 999"
```

### Skenario 4: Multiple Concurrent Orders

```bash
# Jalankan beberapa order bersamaan
for i in {1..5}; do
  curl -X POST http://localhost:8083/api/orders \
    -H "Content-Type: application/json" \
    -d '{"productId": 1, "quantity": 1}' &
done

# Tunggu semua selesai
wait

# Cek stock
curl -X GET http://localhost:8082/api/products/1
# Stock seharusnya berkurang 5
```

---

## 📝 Catatan Penting

1. **Order Service HARUS dijalankan SETELAH Product Service** karena memiliki OpenFeign client yang memanggil Product Service.

2. **RabbitMQ harus berjalan SEBELUM kedua service**, karena kedua service akan connect ke RabbitMQ saat startup.

3. **Stock update bersifat asynchronous**, jadi ada delay kecil (1-2 detik) antara order created dengan stock berkurang.

4. **H2 Database in-memory** berarti data akan hilang setiap restart. Untuk persist data, ganti dengan PostgreSQL/MySQL.

5. **Global Exception Handler** memastikan semua error di-return dengan format yang konsisten.

---

## 🚀 Next Steps

Setelah memahami proyek ini, Anda bisa mencoba:

1. **Tambahkan Eureka Server** untuk service discovery
2. **Tambahkan API Gateway** (Spring Cloud Gateway)
3. **Implementasi JWT Authentication**
4. **Tambahkan Circuit Breaker** (Resilience4j)
5. **Ganti H2 dengan PostgreSQL** untuk production
6. **Tambahkan Distributed Tracing** (Zipkin/Jaeger)
7. **Implementasi Saga Pattern** untuk distributed transactions
8. **Tambahkan Redis** untuk caching
9. **Setup Kubernetes** untuk deployment
10. **Tambahkan Monitoring** (Prometheus + Grafana)

---

## 👨‍💻 Author

**Fannan Fauzan**

Repository: `/Users/fannanfauzan/Documents/fan-code/materi/microservices-product`

---

## 📄 License

Proyek ini dibuat untuk keperluan pembelajaran dan development.

---

## ❓ FAQ

### Q: Kenapa menggunakan H2 Database?
**A:** H2 adalah in-memory database yang ringan dan cocok untuk development/testing. Tidak perlu setup database server terpisah.

### Q: Apa bedanya OpenFeign dengan RestTemplate?
**A:** OpenFeign adalah declarative HTTP client yang lebih simple dan readable. Anda cukup define interface, Spring akan generate implementasinya.

### Q: Kenapa tidak langsung update stock di Order Service?
**A:** Karena melanggar prinsip microservices. Setiap service harus bertanggung jawab atas datanya sendiri. Order Service tidak boleh langsung akses database Product Service.

### Q: Apa yang terjadi jika RabbitMQ down saat Order dibuat?
**A:** Order akan tetap di-create, tapi message gagal dikirim. Stock tidak akan berkurang. Perlu implement retry mechanism atau dead letter queue untuk handle ini.

### Q: Bagaimana cara scale aplikasi ini?
**A:** Karena menggunakan message broker, Anda bisa run multiple instance dari Product Service dan mereka akan consume message dari queue secara distributed.

---

**Selamat mencoba! Jika ada pertanyaan atau error, silakan cek bagian Troubleshooting di atas.** 🚀
