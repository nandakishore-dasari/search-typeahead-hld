package com.hld.typeahead.repository;

import com.hld.typeahead.entity.SearchActivity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Spring Data JPA Repository for managing and querying SearchActivity entities.
 */
@Repository
public interface SearchActivityRepository extends JpaRepository<SearchActivity, Long> {

    /**
     * Count the number of searches for a query that occurred after a specific timestamp.
     */
    long countByQueryIgnoreCaseAndTimestampAfter(String query, LocalDateTime timestamp);

    /**
     * Retrieve the most popular queries in the recent sliding window, ordered by their search count.
     * Returns a list of projection arrays: [String query, Long recentCount].
     */
    @Query("SELECT a.query, COUNT(a.id) as recentCount " +
           "FROM SearchActivity a " +
           "WHERE a.timestamp >= :since " +
           "GROUP BY a.query " +
           "ORDER BY recentCount DESC")
    List<Object[]> findTopRecentQueries(@Param("since") LocalDateTime since, Pageable pageable);

    /**
     * Delete/prune all search activities older than the specified timestamp to maintain database efficiency.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM SearchActivity a WHERE a.timestamp < :limitTime")
    void pruneActivitiesOlderThan(@Param("limitTime") LocalDateTime limitTime);
}
