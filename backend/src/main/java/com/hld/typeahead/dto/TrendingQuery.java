package com.hld.typeahead.dto;

/**
 * Data Transfer Object representing a trending search query,
 * showing its historical counts, recent activity count, and final weighted ranking score.
 */
public class TrendingQuery {

    private String query;
    private long historicalCount;
    private long recentCount;
    private double score;

    public TrendingQuery() {}

    public TrendingQuery(String query, long historicalCount, long recentCount, double score) {
        this.query = query;
        this.historicalCount = historicalCount;
        this.recentCount = recentCount;
        this.score = score;
    }

    // Getters and Setters
    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public long getHistoricalCount() {
        return historicalCount;
    }

    public void setHistoricalCount(long historicalCount) {
        this.historicalCount = historicalCount;
    }

    public long getRecentCount() {
        return recentCount;
    }

    public void setRecentCount(long recentCount) {
        this.recentCount = recentCount;
    }

    public double getScore() {
        return score;
    }

    public void setScore(double score) {
        this.score = score;
    }
}
