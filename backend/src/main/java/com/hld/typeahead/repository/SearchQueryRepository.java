package com.hld.typeahead.repository;

import com.hld.typeahead.entity.SearchQuery;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA Repository for managing and querying SearchQuery entities.
 */
@Repository
public interface SearchQueryRepository extends JpaRepository<SearchQuery, Long> {

    /**
     * Retrieve a SearchQuery by its exact matching string.
     */
    Optional<SearchQuery> findByQuery(String query);

    /**
     * Fetch ranked suggestions matching the prefix. Returns results ordered by highest historical search count.
     */
    List<SearchQuery> findByQueryStartingWithIgnoreCaseOrderBySearchCountDesc(String prefix, Pageable pageable);

    /**
     * Perform an upsert in PostgreSQL: Insert a new query or increment its search count if it already exists.
     */
    @Modifying
    @Transactional
    @Query(value = "INSERT INTO search_query (query, search_count, created_at, updated_at) " +
                   "VALUES (:query, :searchCount, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) " +
                   "ON CONFLICT (query) " +
                   "DO UPDATE SET search_count = search_query.search_count + EXCLUDED.search_count, " +
                   "              updated_at = CURRENT_TIMESTAMP", nativeQuery = true)
    int upsertQueryCount(@Param("query") String query, @Param("searchCount") Long searchCount);
}
