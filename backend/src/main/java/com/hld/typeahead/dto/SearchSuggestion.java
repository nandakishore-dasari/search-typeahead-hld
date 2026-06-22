package com.hld.typeahead.dto;

/**
 * Data Transfer Object representing a single search suggestion result returned during typeahead queries.
 */
public class SearchSuggestion {

    private String query;
    private long searchCount;

    public SearchSuggestion() {}

    public SearchSuggestion(String query, long searchCount) {
        this.query = query;
        this.searchCount = searchCount;
    }

    // Getters and Setters
    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public long getSearchCount() {
        return searchCount;
    }

    public void setSearchCount(long searchCount) {
        this.searchCount = searchCount;
    }
}
