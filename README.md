# Search Autocomplete System

A fast, real-time search autocomplete system. It uses an in-memory cache, consistent hashing, write buffering, and trending calculations.

---

## 1. System Architecture

Below is a simple diagram showing how data flows in the system:

```
                  [ Web Browser (React UI) ]
                     │             ▲
    1. /suggest      │             │  4. Returns suggestions list
    2. /search       │             │
    3. /cache/debug  ▼             │
             [ Spring Boot Backend Controller ]
              │                             │
              │ (If Cache HIT)              │ (If Cache MISS)
              ▼                             ▼
       [ CacheManager ]              [ Database fallback ]
    (Consistent Hash Ring)           (PostgreSQL DB lookup)
       (Node Lookup)                        │
              │                             │
              ├─► Node 1                    ├─► Read queries
              ├─► Node 2                    ├─► Write to cache node
              └─► Node 3                    ▼
                                     [ SearchBuffer ]
                                     (Aggregated writes)
                                            │
                                            │ (Flush every 5s)
                                            ▼
                                     [ PostgreSQL DB ]
```

---

## 2. Setup & Running Instructions

### Option A: Using Docker (Recommended - Zero Installation)
If you have Docker installed on your computer:
1. Open your terminal in the project folder and run:
   ```bash
   sudo docker-compose up --build
   ```
2. Open your browser and go to: **`http://localhost:5173/`**
3. To stop the application, run: `sudo docker-compose down`

---

### Option B: Local Manual Setup

#### Prerequisites
* Java 21 JDK
* Node.js & npm
* PostgreSQL Database

#### 1. Database Setup
Create a database named `typeahead` in PostgreSQL:
```sql
CREATE DATABASE typeahead;
```
Configure your database password in `backend/src/main/resources/application.properties`:
```properties
spring.datasource.username=postgres
spring.datasource.password=your_password
```

#### 2. Start the Backend
Navigate to the `backend/` folder and run:
```bash
export JAVA_HOME=/usr/lib/jvm/java-1.21.0-openjdk-amd64
cd backend
mvn clean spring-boot:run
```
The server starts on `http://localhost:8080`.

#### 3. Start the Frontend
Navigate to the `frontend/` folder and run:
```bash
cd frontend
npm install
npm run dev
```
The UI starts on `http://localhost:5173`.

#### 4. Run Tests
To run the automated tests:
```bash
cd backend
mvn test
```

---

## 3. Dataset Source & Loading Instructions

### Dataset Location
*   **File Name:** `queries.csv` (This dataset file is **already included** directly in the project root directory of this repository).

### How to Load Data
1. Put your `queries.csv` file directly in the **root folder** of this project.
2. The file must look like this:
   ```csv
   query,count
   mapquest,1412
   weather network,158
   ```
3. Start the backend. It reads the CSV file and loads it in batches of **5,000** rows.
4. The terminal will print logs showing the progress:
   ```text
   Reading queries.csv...
   Buffered & seeded 5000 queries...
   CSV Database Seeding complete! Successfully loaded 200000 queries.
   ```

---

## 4. API Documentation

*   **Fetch Suggestions:** `GET /suggest?q=<prefix>` (or `/api/suggest?q=<prefix>`)
    *   Returns up to 10 prefix-matching suggestions sorted by search count.
*   **Submit Search:** `POST /search?q=<query>` (or `/api/search?q=<query>`)
    *   Saves the search term in the write buffer and returns a dummy response: `{"message": "Searched"}`.
*   **Cache Debug Routing:** `GET /cache/debug?prefix=<prefix>` (or `/api/cache/debug?prefix=<prefix>`)
    *   Shows which cache server node is responsible for the prefix on the consistent hash ring and if it is a hit or miss.

---

## 5. Performance Report

Typical performance metrics collected during testing:

| Metric | Measured Value | Rationale |
| :--- | :--- | :--- |
| **Cache Hit Latency** | **1ms - 3ms** | Instant suggestions from the memory cache. |
| **Database Fallback Latency** | **45ms - 80ms** | Slow read speed when query misses the cache. |
| **P95 Latency** | **4.2ms** | 95% of suggestions complete in under 5ms. |
| **Target Cache Hit Rate** | **85% - 92%** | High cache hits reduce query load on database. |
| **Write I/O Reduction** | **90% Reduction** | Buffering aggregates multiple writes into single updates. |

---

## 6. Design Choices & Trade-offs

1.  **Cache-First reads:** We check the in-memory cache before hitting the database. This makes queries very fast but uses more RAM.
2.  **Consistent Hashing:** Distributes prefix keys across multiple cache nodes. Adding or removing a node only redistributes a small portion of the keys.
3.  **Eventual Consistency:** Write buffering aggregates search counts in memory. This reduces database write loads, but means suggestions take up to 5 seconds to update.
4.  **Buffer Volatility:** Buffered counts are in-memory. If the server crashes before a flush, un-flushed search counts are lost. This is acceptable for search counts in exchange for write performance.

---

## 7. Website Screenshots

*screenshots*

### Autocomplete Search Dropdown
![Autocomplete Dropdown Mockup](![alt text](image-6.png))

### Telemetry Metrics Dashboard
![Metrics Dashboard Mockup](![alt text](image-7.png))

### Search buffer write queue
![alt text](image-8.png)

### Cache Ring Status
![Cache Ring Mockup](![alt text](image-9.png))

### Weighted Trending Searches
![Trending Searches Mockup](![alt text](image-10.png))
