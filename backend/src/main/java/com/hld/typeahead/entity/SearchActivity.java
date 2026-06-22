package com.hld.typeahead.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entity representing an individual timestamped search event,
 * used to track recent query activity velocity within the 24-hour trending window.
 */
@Entity
@Table(name = "search_activity", indexes = {
    @Index(name = "idx_search_activity_query", columnList = "query"),
    @Index(name = "idx_search_activity_timestamp", columnList = "timestamp")
})
public class SearchActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String query;

    @Column(nullable = false)
    private LocalDateTime timestamp;

    public SearchActivity() {}

    public SearchActivity(String query, LocalDateTime timestamp) {
        this.query = query;
        this.timestamp = timestamp;
    }

    @PrePersist
    protected void onCreate() {
        if (this.timestamp == null) {
            this.timestamp = LocalDateTime.now();
        }
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }
}
