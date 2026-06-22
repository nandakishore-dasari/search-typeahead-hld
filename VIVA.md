# Search Typeahead HLD System - Viva Q&A Guide

This guide contains 50+ viva questions and answers designed for academic evaluations on the High-Level Design (HLD) of the Search Typeahead System.

---

## Section 1: System Requirements & Architecture Fundamentals

### Q1: What is a Search Typeahead system?
**A:** A Search Typeahead system (also known as autocomplete or search-as-you-type) provides real-time search query suggestions to users as they type prefixes into a search bar. Its primary goal is to guide user searches, reduce typing effort, and improve search accuracy.

### Q2: What are the key non-functional requirements (NFRs) of a production-grade Typeahead system?
**A:**
*   **Low Latency:** Autocomplete suggestions must be returned within 100ms (P95) to feel instantaneous and keep up with user typing speed (average typing speed is ~200-300ms per character).
*   **High Availability:** The system must remain available even under massive traffic spikes (99.99% uptime).
*   **Scalability:** It must handle millions of search queries per second (QPS) globally.
*   **Eventual Consistency:** Suggestions do not need to be updated in real-time. It is acceptable if new search query popularities take a few minutes or hours to propagate to all users.

### Q3: Why is a read-to-write ratio highly skewed in this system?
**A:** Because for every single query executed (one write), the user types multiple characters to compose it. For example, typing "spring" triggers six read requests ("s", "sp", "spr", "spri", "sprin", "spring") but only one final enter/execute search request (one write). The read-to-write ratio is typically 5:1 to 10:1.

### Q4: Why is a cache-first approach critical in this design?
**A:** Accessing the database (like PostgreSQL) for every single keystroke is highly inefficient and creates a bottleneck. A cache-first architecture stores prefixes in memory (e.g., Redis or our simulated consistent cache) to serve reads in under 10ms, shielding the database from heavy read pressure.

### Q5: What is the downside of using a SQL database for prefix lookups?
**A:** SQL databases store data on disk. Running `LIKE 'prefix%'` queries against indexed tables is fast for small datasets but doesn't scale to millions of concurrent reads. It wastes CPU cycles on disk I/O, query parsing, and index traversal, degrading read latencies to hundreds of milliseconds.

---

## Section 2: Autocomplete Logic & Data Structures

### Q6: What is a Trie data structure, and how is it used in typeahead?
**A:** A Trie (prefix tree) is a tree-like data structure used to store a dynamic set of strings where keys are usually strings. In typeahead, each node represents a character. Traversing the tree from the root along a prefix matches all queries sharing that prefix, making it efficient to find matching completions.

### Q7: Why did we NOT build a raw, in-memory Trie on the Spring Boot server for our production design?
**A:** A raw in-memory Trie has several scalability flaws:
1.  **Memory Footprint:** Storing billions of phrases inside JVM heap memory leads to massive RAM usage and frequent garbage collection (GC) pauses.
2.  **Single Point of Failure / Partitioning:** If the server restarts, the Trie is lost. Distributing a single Trie across multiple servers requires complex synchronization.
3.  **Read Latency:** Traversal and sorting of top-K results at query time is CPU-heavy. Caching pre-computed suggestion lists (e.g., map of prefix to list of strings) is far faster than traversing a Trie on every keystroke.

### Q8: How does caching pre-computed prefix suggestions optimize read latency?
**A:** Instead of dynamically searching a Trie or querying the database, we pre-calculate the Top-K suggestions for each prefix (e.g., prefix "spr" maps directly to `["spring", "spring boot", "spring data"]`). At query time, we perform a simple $O(1)$ key-value lookup, achieving sub-millisecond latencies.

### Q9: What is the optimal prefix length to cache?
**A:** Typically, caching prefixes up to length 5 or 6 is optimal. Keystrokes beyond 5 characters are rare and highly specific, and can fall back to database queries. Caching prefixes of length 1 to 5 captures 90%+ of typeahead traffic while keeping the cache space manageable.

### Q10: How do we handle case sensitivity in typeahead?
**A:** We normalize all queries to lowercase and trim whitespace before processing, ensuring that "Spring", "SPRING", and "spring" map to the same cached key.

---

## Section 3: Caching Layer & Consistent Hashing

### Q11: What is Consistent Hashing, and why is it preferred over traditional hashing?
**A:** Traditional hashing (e.g., `hash(key) % N`) distributes keys across $N$ servers. If a server is added or removed, $N$ changes, causing almost all keys to rehash to different servers, resulting in a cache storm (mass cache misses). Consistent Hashing maps both keys and servers to a circular ring. Adding or removing a server only affects $1/N$ of the keys, minimizing redistribution overhead.

### Q12: Explain the circular ring topology of Consistent Hashing.
**A:** The hash space (e.g., 0 to $2^{32}-1$) is represented as a circle. Physical nodes are hashed and placed on the ring. When a key needs to be routed, we hash the key and walk clockwise along the ring until we encounter the first physical node. That node is responsible for storing and serving that key.

### Q13: What are "Virtual Nodes" (vnodes) in consistent hashing?
**A:** Physical nodes can be distributed unevenly on the hash ring, leading to hot spots where some servers handle much more data than others. To solve this, we hash each physical node multiple times (e.g., 100 or 200 virtual tokens per node) and place them at various locations on the ring. This balances key distribution across physical servers.

### Q14: How does our `ConsistentHashRing` implementation map virtual nodes?
**A:** In our `ConsistentHashRing.java`, we generate tokens like `nodeId + "-vn-" + i` (where $i$ ranges from $0$ to `virtualNodesCount - 1`). We compute the MD5 hash of this string to place it on a Java `TreeMap`. The `TreeMap` allows us to query the circular ring using `tailMap` and `firstKey` wrapper lookups.

### Q15: What happens when a new `CacheNode` is added to the ring? Explain key redistribution.
**A:** When a node is added, it claims a portion of the hash space. Some keys that previously routed to existing servers now map to the new node. Our `CacheManager` scans the other servers, determines which cached prefixes now route to the new node, copies them to the new node, and invalidates them from the old nodes.

### Q16: What happens when a `CacheNode` is removed (decommissioned)?
**A:** The decommissioned node's virtual nodes are deleted from the ring. All keys residing on it now route to the next clockwise nodes on the ring. The `CacheManager` evacuates the decommissioned node's key-value pairs and writes them to their new designated nodes.

### Q17: What hashing algorithm is suitable for Consistent Hashing, and why?
**A:** MD5, SHA-256, or Murmur3 are preferred because they provide uniform distribution of hash values across the 32-bit or 64-bit integer space. Standard Java `String.hashCode()` is not recommended because it has poor collision resistance and does not distribute keys uniformly.

### Q18: What is a Cache Storm (Cache Avalanche), and how does consistent hashing prevent it?
**A:** A cache storm occurs when a cache node fails, causing all requests routed to it to hit the database simultaneously, potentially crashing the DB. Consistent hashing ensures that if one node fails, only its keys migrate to the next node on the ring, confining the database load to a small fraction of the keys.

### Q19: Is our simulated cache state persistent?
**A:** No. Caches are in-memory. If a cache node goes down, its contents are lost. However, the system automatically falls back to the database to reconstruct the cache list on subsequent misses (cache-aside pattern).

### Q20: How do we prevent stale data in our cache?
**A:** By using cache invalidation. In our `BatchWriteService`, whenever query counts are flushed to the database, we call `cacheManager.invalidate(query)` for that query. This ensures that stale autocomplete suggestions are evicted, forcing a database reload with fresh counts on the next query.

---

## Section 4: Batch Write Processing & Buffering

### Q21: What is the purpose of the `SearchBuffer` in our architecture?
**A:** Under high traffic, writing to the database on every single search execution causes write locks and high CPU utilization. The `SearchBuffer` uses an in-memory `ConcurrentHashMap<String, AtomicLong>` to collect search increments. This aggregates multiple increments of the same query and writes them to the database in a single batch, reducing DB write transactions.

### Q22: How does the `BatchFlushScheduler` work?
**A:** The scheduler triggers a buffer flush under two conditions:
1.  **Periodic Flush:** Runs at fixed intervals (e.g., every 5 seconds) to guarantee that updates are written to the database eventually.
2.  **Threshold Flush:** Triggers immediately if the total accumulated increments in the buffer exceed a configuration limit (e.g., 100 queries) to prevent buffer overflows during high traffic.

### Q23: Why do we use `ConcurrentHashMap` for the buffer?
**A:** Because multiple user requests execute search operations concurrently. `ConcurrentHashMap` allows high-concurrency writes without blockages or race conditions, unlike a standard synchronized `HashMap`.

### Q24: How does our batch upsert work in PostgreSQL?
**A:** In `SearchQueryRepository.java`, we use a native SQL query:
`INSERT INTO search_query ... ON CONFLICT (query) DO UPDATE SET search_count = search_count + EXCLUDED.search_count`.
This is atomic and performs the insert-or-increment operation in a single database round-trip.

### Q25: Why is `AtomicLong.getAndSet(0)` used when flushing the buffer?
**A:** Using `getAndSet(0)` reads the buffered count and resets the counter to 0 atomically. This ensures that no search counts are lost if new search events arrive while the flush transaction is active.

### Q26: What is Eventual Consistency, and how is it demonstrated here?
**A:** Eventual consistency means that changes to data do not propagate to all nodes immediately, but will resolve eventually. In our system, when a user searches for a term, the count is buffered. The autocomplete suggestions will reflect this search only after the buffer flushes to the database and evicts the corresponding cache entry. This trade-off is acceptable because autocomplete trends do not need to be updated instantly.

### Q27: How does write buffering protect the database from write locks?
**A:** Relational databases use row-level locks on updates. If thousands of users search for "java" concurrently, writing directly to the DB causes severe lock contention. Buffering aggregates those searches in memory, resulting in a single database update query that increments the count by $N$, eliminating lock contention.

### Q28: What happens to the buffer if the backend application crashes?
**A:** Since the buffer is in-memory, any un-flushed search increments are lost during a crash. This is a design trade-off where we prioritize system availability and write throughput over strict count durability.

### Q29: How can we make the write buffer durable in a production system?
**A:** By using a write-ahead log (WAL) or introducing a message queue like Apache Kafka. Every search event is written to Kafka first. A consumer group then pulls events, aggregates them, and writes them to the database in batches, ensuring durability and fault tolerance.

### Q30: What is the difference between Scheduled flushing and Threshold flushing?
**A:** Scheduled flushing is time-driven (e.g., every 5 seconds) and handles low to moderate traffic. Threshold flushing is volume-driven (e.g., when the buffer holds 100 items) and prevents memory pressure during sudden traffic spikes.

---

## Section 5: Trending Algorithms & Weighted Rankings

### Q31: How do we calculate the trending score in this assignment?
**A:** The trending score is calculated using a weighted formula:
$$\text{FinalScore} = 0.7 \times \text{HistoricalCount} + 0.3 \times \text{RecentCount}$$
Where `HistoricalCount` is the cumulative search count since system inception, and `RecentCount` is the count of searches within the last 24 hours.

### Q32: Why not rank trending queries based on historical counts alone?
**A:** Historical counts favor older terms (e.g., "java" searched 1 million times over 5 years). A breaking news event (e.g., "chatgpt release" searched 50,000 times in 2 hours) would not make the top list because its historical count is low. Weighted ranking allows fresh, high-velocity queries to trend.

### Q33: How does the system track the `RecentCount`?
**A:** We maintain a `search_activity` table where every search event is logged with a timestamp. To calculate `RecentCount` for a query, we count the number of matching records in this table with a timestamp in the last 24 hours.

### Q34: What is the purpose of database pruning in our `TrendingService`?
**A:** Logging every search event in `search_activity` can cause the table to grow rapidly. To prevent this, a scheduled background job runs hourly to delete all activity records older than 24 hours, keeping the table size stable.

### Q35: What is the fallback strategy in `TrendingService` if there is no recent search activity?
**A:** If there are no searches in the last 24 hours, the `TrendingService` fetches the top historically popular queries from the `search_query` table and uses them to populate the trending list, preventing an empty display.

### Q36: How does the system handle a heavy load when computing trending scores?
**A:** Computing trending scores dynamically by running aggregations on the `search_activity` table is resource-intensive. In a production environment, this is solved by running a MapReduce or Spark job hourly to calculate scores, and saving the results in a read-only trending cache.

### Q37: Why do we use a 70% historical and 30% recent weight distribution?
**A:** This distribution provides a balance: it prevents short-term noise from dominating the trends while allowing sustained spikes in popularity to rise to the top. These weights can be tuned based on user engagement metrics.

### Q38: What is a Sliding Window algorithm, and how is it used here?
**A:** A sliding window tracks events in a moving time frame (e.g., `now() - 24 hours`). As time progresses, old events fall out of the window. We implement this by querying activity records where `timestamp >= now() - 24h` and pruning older records.

### Q39: What is the time complexity of retrieving trending searches in our design?
**A:**
*   **Pruning:** $O(1)$ with index-based deletes.
*   **Aggregation:** $O(N \log N)$ where $N$ is the number of active queries in the window, due to grouping and sorting. In production, caching the results reduces the read time complexity to $O(1)$.

### Q40: How does a search count update affect the trending score?
**A:** The update increments both the historical count in `search_query` and adds an entry to `search_activity`. The trending score increases next time the scheduler flushes the buffer and the trending cache is refreshed.

---

## Section 6: Telemetry, Latencies, & System Operations

### Q41: Explain the difference between Average Latency and P95 Latency.
**A:**
*   **Average Latency:** The sum of all request latencies divided by the number of requests. It can obscure slow requests (outliers).
*   **P95 Latency (95th Percentile):** The latency threshold below which 95% of all requests fall. It is a better indicator of user experience, showing what the slowest 5% of users experience.

### Q42: What metrics does our `MetricsService` track?
**A:**
*   **Cache Hits & Misses:** To compute cache hit rate.
*   **DB Reads & Writes:** To monitor database load.
*   **Searches Processed:** Overall throughput.
*   **Batch Flushes:** Buffer efficiency.
*   **P95 and Average Latency:** System responsiveness.

### Q43: How do we calculate P95 latency in memory?
**A:** We maintain a thread-safe sliding window list of the last 1000 request execution times. To compute P95, we copy the list, sort it in ascending order, and return the value at the 95th percentile index:
$$\text{Index} = \lceil 0.95 \times \text{Size} \rceil - 1$$

### Q44: What is the target read latency for typeahead queries?
**A:** Under 20ms for cache hits, and under 100ms for database fallbacks.

### Q45: How does the system handle garbage collection (GC) latency?
**A:** By using Java 21's G1 (Garbage First) or ZGC (Z Garbage Collector), which are optimized for low-latency applications and keep GC pauses under 10ms.

---

## Section 7: Frontend Optimization & Best Practices

### Q46: What is debouncing, and why is it crucial in autocomplete frontends?
**A:** Debouncing limits the rate at which a function is triggered. In autocomplete, it delays the API request until the user has stopped typing for a specified time (e.g., 300ms). This prevents sending a request on every keystroke, reducing network traffic and backend load.

### Q47: How is keyboard navigation implemented in the suggestion dropdown?
**A:** We listen to the `onKeyDown` event in the input field. We track the `activeSuggestionIndex` in React state. Pressing `ArrowDown` increments the index, `ArrowUp` decrements it, `Enter` selects the highlighted item, and `Escape` closes the dropdown.

### Q48: Why is React hot-reload proxy configured in `vite.config.js`?
**A:** To solve Cross-Origin Resource Sharing (CORS) issues during development. The React dev server (port 5173) forwards `/api` requests to the backend (port 8080) internally, making it appear as a same-origin request.

### Q49: What is layout shift, and how does the frontend UI prevent it?
**A:** Layout shift occurs when elements move on the page as content loads, causing a jarring user experience. We prevent this by styling the suggestion dropdown as an absolute-positioned container, ensuring it overlays other elements without pushing them down.

### Q50: How does the frontend handle loading and error states?
**A:** It uses state flags (`loading`, `error`). When fetching suggestions, a loading spinner is displayed inside the input bar. If the API fails, a warning message is rendered below the input field to notify the user.

### Q51: How does the frontend metrics dashboard communicate with the backend?
**A:** It polls the `/api/search/metrics` and `/api/search/cache/status` endpoints every 3 seconds, updating the state and graphs to show real-time changes in cache hits, database writes, and cache node statistics.
