# 🛡️ Secure API Gateway — Microservices Architecture

A production-grade **API Gateway** built with **Spring Cloud Gateway** and **WebFlux (Reactive)**, featuring AI-powered threat detection, rate limiting, JWT authentication, circuit breaking, and full observability via Prometheus + Grafana.

---

## 📐 System Architecture

```
                        ┌─────────────────────────────────────┐
                        │           CLIENT / POSTMAN           │
                        └──────────────────┬──────────────────┘
                                           │ HTTP Request
                                           ▼
                        ┌─────────────────────────────────────┐
                        │         API GATEWAY  :8080          │
                        │                                     │
                        │  ┌─────────────────────────────┐   │
                        │  │  1. JWT Auth Filter (order -1)│  │
                        │  │  2. Redis Rate Limit  (-2)   │   │
                        │  │  3. Circuit Breaker          │   │
                        │  │  4. Route to Service         │   │
                        │  └─────────────────────────────┘   │
                        └───┬────────────┬────────────┬───────┘
                            │            │            │
               ┌────────────▼──┐  ┌──────▼─────┐ ┌──▼────────────┐
               │ User Service  │  │ Product Svc│ │ Order Service │
               │    :8081      │  │   :8083    │ │    :8082      │
               └───────┬───────┘  └─────┬──────┘ └──────┬────────┘
                       │                │               │
                       └────────────────▼───────────────┘
                                        │
                              ┌─────────▼────────┐
                              │    PostgreSQL     │
                              │     :5432        │
                              └──────────────────┘

           ┌──────────────────────────────────────────────────┐
           │               BACKGROUND PIPELINE               │
           │                                                  │
           │  Gateway ──► Kafka ──► AI Service :8085          │
           │                           │                      │
           │                    ┌──────▼──────┐               │
           │                    │ Rule Engine │               │
           │                    │ + Gemini AI │               │
           │                    └──────┬──────┘               │
           │                           │ Suspicious?          │
           │                    ┌──────▼──────┐               │
           │                    │    Redis    │ ◄─ block IP   │
           │                    └─────────────┘               │
           └──────────────────────────────────────────────────┘

           ┌──────────────────────────────────────────────────┐
           │              OBSERVABILITY STACK                 │
           │  All Services ──► Prometheus :9090 ──► Grafana :3000 │
           └──────────────────────────────────────────────────┘
```

---

## 🚀 Services Overview

| Service | Port | Description |
|---|---|---|
| **API Gateway** | 8080 | Entry point for all requests. JWT auth, rate limiting, routing, circuit breaker |
| **User Service** | 8081 | User CRUD — backed by PostgreSQL |
| **Order Service** | 8082 | Order management — backed by PostgreSQL |
| **Product Service** | 8083 | Product catalog — backed by PostgreSQL |
| **AI Service** | 8085 | Kafka consumer — detects threats using rules + Google Gemini AI |
| **Redis** | 6379 | Rate limiting counters + IP block store + AI result cache |
| **Kafka** | 9092 | Event streaming — gateway sends request metadata, AI service consumes |
| **PostgreSQL** | 5432 | Database for all three microservices |
| **Prometheus** | 9090 | Metrics scraping from all services |
| **Grafana** | 3000 | Metrics dashboard (admin/admin) |

---

## 🔐 Security Layer — How It Works

Every incoming request passes through **two global filters** in order:

### Filter 1: JWT Auth Filter (Order: -1)
```
Request arrives
      │
      ├── Path is /api/auth/** or /actuator? → SKIP (public route)
      │
      ├── Has Authorization: Bearer <token>? → NO → 401 Unauthorized
      │
      └── Token valid? → NO → 401 Unauthorized
                       → YES → Extract username, forward request
```

Public routes that skip JWT:
- `POST /api/auth/login`
- `POST /api/auth/register`
- `/actuator/**`

### Filter 2: Redis Rate Limit Filter (Order: -2)
```
Request arrives
      │
      ├── Check Redis: blocked:{ip}
      │       = "true" → 403 FORBIDDEN immediately
      │
      ├── Check Redis: rate:{ip}
      │       >= 10 requests/min → Set blocked:{ip}=true (5 min TTL)
      │                         → 429 TOO MANY REQUESTS
      │
      └── count < 10 → Increment counter (1-min TTL on first request)
                     → Forward to service
                     → Send metadata to Kafka (async, non-blocking)
```

---

## 🤖 AI Threat Detection Pipeline

```
Gateway → Kafka topic "request-events"
               │
               ▼
         AI Service consumes message
               │
         Step 1: Rule-Based Check (instant, no API call)
               ├── requests > 15/min?    → BLOCK (source: RULE)
               ├── User-Agent missing?   → BLOCK (source: RULE)
               └── Body > 1MB?          → BLOCK (source: RULE)
               │
         Step 2: Redis Cache Check
               ├── Already analyzed this IP? → Use cached result
               │
         Step 3: Google Gemini AI Analysis (only if not cached)
               ├── Response contains "SUSPICIOUS"? → BLOCK (source: AI)
               └── Cache result in Redis for 2 minutes
               │
         Block = Set Redis blocked:{ip} = "true" (10 min TTL)
         Gateway picks this up on next request → 403
```

---

## ⚡ Circuit Breaker

Prevents cascading failures when a microservice goes down.

| Setting | Value | Meaning |
|---|---|---|
| `sliding-window-size` | 5 | Look at last 5 requests |
| `failure-rate-threshold` | 50% | If 3 of 5 fail → OPEN |
| `wait-duration-in-open-state` | 10s | Stay open for 10 seconds |
| `permitted-calls-in-half-open` | 2 | Try 2 test requests to check recovery |

**Fallback responses (503 Service Unavailable):**
- `GET /fallback/users` → `"User Service is temporarily down. Please try again later!"`
- `GET /fallback/products` → `"Product Service is temporarily down. Please try again later!"`
- `GET /fallback/orders` → `"Order Service is temporarily down. Please try again later!"`

---

## 🗂️ Project Structure

```
API Gateway/
├── docker-compose.yml              ← Runs everything together
├── prometheus.yml                  ← Metrics scraping config
├── init-db.sql                     ← Creates userdb, productdb, orderdb
│
├── gatewayFinal/                   ← 🛡️ API Gateway (port 8080)
│   └── src/main/java/
│       ├── Auth/
│       │   ├── JwtAuthFilter.java  ← JWT validation filter
│       │   └── JwtUtil.java        ← Token parsing & validation
│       ├── Redis/
│       │   └── RedisLimitFilter.java ← Rate limiting + IP blocking
│       ├── Controller/
│       │   ├── AuthController.java ← /api/auth/login, /register
│       │   └── FallBackController.java ← Circuit breaker fallbacks
│       ├── Config/
│       │   └── KafkaConfig.java    ← Kafka producer config
│       └── DTO/
│           ├── MetaData.java       ← Request event sent to Kafka
│           └── RequestMetaData.java
│
├── aiService/                      ← 🤖 AI Service (port 8085)
│   └── src/main/java/
│       ├── Service/
│       │   ├── AiService.java      ← Kafka consumer + orchestrator
│       │   ├── GeminiClient.java   ← Google Gemini API integration
│       │   └── HybridService.java  ← Rule-based detection logic
│       └── DTO/
│           └── MetaData.java
│
├── userService/                    ← 👤 User Service (port 8081)
├── productService/                 ← 📦 Product Service (port 8083)
└── orderService/                   ← 📋 Order Service (port 8082)
```

---

## 🛣️ API Routes

All requests go through the gateway at `http://localhost:8080`

### Auth (Public — No JWT Required)
| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/login` | Login and get JWT token |
| POST | `/api/auth/register` | Register new user |

### Users (JWT Required)
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/users` | Get all users |
| GET | `/api/users/{id}` | Get user by ID |
| POST | `/api/users` | Create user |
| PUT | `/api/users/{id}` | Update user |
| DELETE | `/api/users/{id}` | Delete user |

### Products (JWT Required)
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/products` | Get all products |
| GET | `/api/products/{id}` | Get product by ID |
| POST | `/api/products` | Create product |
| PUT | `/api/products/{id}` | Update product |
| DELETE | `/api/products/{id}` | Delete product |

### Orders (JWT Required)
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/orders` | Get all orders |
| GET | `/api/orders/{id}` | Get order by ID |
| POST | `/api/orders` | Create order |
| PUT | `/api/orders/{id}` | Update order |
| DELETE | `/api/orders/{id}` | Delete order |

---

## 🐳 Running with Docker Compose

### Prerequisites
- Docker Desktop installed and running
- Java 17+
- Maven

### Step 1 — Set your Gemini API Key
In `docker-compose.yml`, replace the gateway environment variable:
```yaml
GEMINI_API_KEY: your_actual_gemini_key_here
```
Get a free key at [https://aistudio.google.com](https://aistudio.google.com)

### Step 2 — Build all services
```bash
# Build each service jar
cd userService/userService && mvn clean package -DskipTests && cd ../..
cd productService/productService && mvn clean package -DskipTests && cd ../..
cd orderService/orderService && mvn clean package -DskipTests && cd ../..
cd gatewayFinal/gatewayFinal && mvn clean package -DskipTests && cd ../..
cd aiService/aiService && mvn clean package -DskipTests && cd ../..
```

### Step 3 — Start everything
```bash
docker-compose up --build
```

### Step 4 — Verify all containers are running
```bash
docker ps
```

You should see: `gateway-service`, `user-service`, `product-service`, `order-service`, `ai-service`, `postgres`, `redis`, `kafka`, `zookeeper`, `prometheus`, `grafana`

---

## 🧪 Testing the Gateway

### 1. Register a user
```bash
POST http://localhost:8080/api/auth/register
Content-Type: application/json

{
  "username": "testuser",
  "password": "password123"
}
```

### 2. Login and get JWT token
```bash
POST http://localhost:8080/api/auth/login
Content-Type: application/json

{
  "username": "testuser",
  "password": "password123"
}
```
Copy the token from the response.

### 3. Call a protected route
```bash
GET http://localhost:8080/api/users
Authorization: Bearer <your_token_here>
```

### 4. Test Rate Limiting
Send more than 10 requests in 1 minute to the same endpoint from the same IP.
Expected: `429 Too Many Requests` → then `403 Forbidden` (IP blocked for 5 mins)

### 5. Test Circuit Breaker
Stop a microservice container:
```bash
docker stop user-service
```
Then call `/api/users` — you should get the fallback response immediately instead of hanging.

---

## 📊 Observability

### Prometheus
Open `http://localhost:9090`

Metrics available from all services via `/actuator/prometheus` endpoint.

### Grafana
Open `http://localhost:3000`
- Username: `admin`
- Password: `admin`

Add Prometheus as a data source (`http://prometheus:9090`) and import dashboards for Spring Boot / JVM metrics.

### Scrape targets configured:
- `gatewayFinal:8080`
- `userService:8081`
- `orderService:8082`
- `productService:8083`
- `aiService:8085`

---

## ⚙️ Key Technical Decisions

### Why Reactive (WebFlux)?
The gateway handles **every single request** in the system. Using blocking code would mean one thread per request — with 1000 concurrent users that's 1000 threads (~1GB RAM). With reactive non-blocking code, a few threads handle thousands of requests efficiently by never sitting idle while waiting for Redis/DB/network responses.

### Why Redis for Rate Limiting?
Redis operations are in-memory and extremely fast (~sub-millisecond). It also allows rate limit state to be shared across multiple gateway instances if you scale horizontally.

### Why Kafka for AI Detection?
AI analysis (especially Gemini API calls) can take 200–500ms. Doing this synchronously would add latency to every request. Instead, the gateway sends metadata to Kafka and returns the response immediately. The AI service processes it asynchronously in the background. If the IP turns out to be malicious, it gets blocked for the **next** request.

### Why Hybrid AI Detection?
Calling Gemini for every request would be expensive and slow. The hybrid approach first runs free, instant rule-based checks. Only genuinely ambiguous traffic gets sent to Gemini. Results are cached in Redis for 2 minutes to avoid duplicate API calls for the same IP.

---

## 🔧 Environment Variables

| Variable | Default | Description |
|---|---|---|
| `USER_SERVICE_URL` | `http://localhost:8081` | User service URL |
| `PRODUCT_SERVICE_URL` | `http://localhost:8083` | Product service URL |
| `ORDER_SERVICE_URL` | `http://localhost:8082` | Order service URL |
| `SPRING_DATA_REDIS_HOST` | `localhost` | Redis host |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker |
| `GEMINI_API_KEY` | *(required)* | Google Gemini API key |

---

## 🛠️ Tech Stack

| Technology | Purpose |
|---|---|
| Spring Boot 3 | Application framework |
| Spring Cloud Gateway | Reactive API gateway |
| Spring WebFlux | Non-blocking reactive web |
| Spring Security + JWT | Authentication & authorization |
| Redis (Reactive) | Rate limiting, IP blocking, AI caching |
| Apache Kafka | Async event streaming |
| Google Gemini AI | AI-powered threat detection |
| Resilience4j | Circuit breaker |
| PostgreSQL | Persistent data storage |
| Prometheus | Metrics collection |
| Grafana | Metrics visualization |
| Docker + Docker Compose | Containerization & orchestration |
| Lombok | Boilerplate reduction |

---

## 👨‍💻 Author

Built as a learning project to explore production-grade microservices architecture with reactive programming, event-driven design, and AI-enhanced security.
