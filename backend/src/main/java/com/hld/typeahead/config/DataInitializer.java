package com.hld.typeahead.config;

import com.hld.typeahead.repository.SearchQueryRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * High-Performance CSV Data Initializer.
 * Reads queries.csv and performs fast batch inserts into PostgreSQL using JdbcTemplate.
 * Handles massive datasets (200,000+ rows) efficiently in seconds.
 */
@Configuration
public class DataInitializer {

    private static final Logger LOGGER = Logger.getLogger(DataInitializer.class.getName());

    @Bean
    public CommandLineRunner seedDatabase(SearchQueryRepository searchQueryRepository, JdbcTemplate jdbcTemplate) {
        return args -> {
            // Check if database is already seeded (avoid re-running on restarts)
            long currentCount = searchQueryRepository.count();
            if (currentCount > 100) {
                LOGGER.info("Database already seeded from CSV (Contains " + currentCount + " entries). Skipping seeding.");
                return;
            }

            // CSV file location (Relative from the backend execution directory)
            File csvFile = new File("../queries.csv");
            if (!csvFile.exists()) {
                LOGGER.warning("queries.csv not found at: " + csvFile.getAbsolutePath() + ". Seeding skipped.");
                return;
            }

            LOGGER.info("Reading queries.csv from " + csvFile.getAbsolutePath() + "...");
            long startTime = System.currentTimeMillis();

            try (BufferedReader reader = new BufferedReader(new FileReader(csvFile))) {
                String line = reader.readLine(); // Skip CSV header row (query,count)
                
                List<Object[]> batchList = new ArrayList<>();
                int batchSize = 5000;
                int totalSeeded = 0;

                // Native SQL batch statement with deduplication check
                String sql = "INSERT INTO search_query (query, search_count, created_at, updated_at) " +
                             "VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP) " +
                             "ON CONFLICT (query) DO NOTHING";

                while ((line = reader.readLine()) != null) {
                    // Find the last comma in the line (handles cases where search queries contain commas)
                    int commaIdx = line.lastIndexOf(',');
                    if (commaIdx <= 0) {
                        continue;
                    }

                    String queryText = line.substring(0, commaIdx).trim().toLowerCase();
                    String countStr = line.substring(commaIdx + 1).trim();

                    if (queryText.isEmpty()) {
                        continue;
                    }

                    long searchCount = 0;
                    try {
                        searchCount = Long.parseLong(countStr);
                    } catch (NumberFormatException e) {
                        continue; // Skip lines with malformed count numbers
                    }

                    batchList.add(new Object[]{queryText, searchCount});

                    // Flush batch once it reaches limit
                    if (batchList.size() >= batchSize) {
                        jdbcTemplate.batchUpdate(sql, batchList);
                        totalSeeded += batchList.size();
                        batchList.clear();
                        LOGGER.info("Buffered & seeded " + totalSeeded + " queries...");
                    }
                }

                // Seed remaining elements
                if (!batchList.isEmpty()) {
                    jdbcTemplate.batchUpdate(sql, batchList);
                    totalSeeded += batchList.size();
                }

                long duration = System.currentTimeMillis() - startTime;
                LOGGER.info("CSV Database Seeding complete! Successfully loaded " + totalSeeded + " queries in " + duration + " ms.");

            } catch (Exception e) {
                LOGGER.severe("Error parsing or seeding from queries.csv: " + e.getMessage());
                e.printStackTrace();
            }
        };
    }
}
