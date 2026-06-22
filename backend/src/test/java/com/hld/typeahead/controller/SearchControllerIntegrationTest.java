package com.hld.typeahead.controller;

import com.hld.typeahead.dto.TrendingQuery;
import com.hld.typeahead.service.BatchWriteService;
import com.hld.typeahead.service.CacheManager;
import com.hld.typeahead.service.MetricsService;
import com.hld.typeahead.service.SearchService;
import com.hld.typeahead.service.TrendingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SearchController.class)
public class SearchControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SearchService searchService;

    @MockBean
    private BatchWriteService batchWriteService;

    @MockBean
    private TrendingService trendingService;

    @MockBean
    private CacheManager cacheManager;

    @MockBean
    private MetricsService metricsService;

    @Test
    public void testGetSuggestionsEndpoint() throws Exception {
        when(searchService.getSuggestions("spr", 5))
                .thenReturn(List.of("spring", "spring boot", "spring data"));

        mockMvc.perform(get("/api/search/suggest")
                .param("prefix", "spr")
                .param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size()").value(3))
                .andExpect(jsonPath("$[0]").value("spring"))
                .andExpect(jsonPath("$[1]").value("spring boot"));
    }

    @Test
    public void testExecuteSearchEndpoint() throws Exception {
        mockMvc.perform(post("/api/search/execute")
                .param("query", "testing query"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"));

        verify(batchWriteService, times(1)).recordSearch("testing query");
    }

    @Test
    public void testGetTrendingSearchesEndpoint() throws Exception {
        TrendingQuery tq = new TrendingQuery("hld", 10, 5, 8.5);
        when(trendingService.getTopKTrending(1)).thenReturn(List.of(tq));

        mockMvc.perform(get("/api/search/trending").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size()").value(1))
                .andExpect(jsonPath("$[0].query").value("hld"))
                .andExpect(jsonPath("$[0].score").value(8.5));
    }

    @Test
    public void testGetMetricsEndpoint() throws Exception {
        Map<String, Object> mockMetrics = Map.of(
            "cacheHits", 5L,
            "cacheMisses", 2L,
            "cacheHitRate", 0.71,
            "p95LatencyMs", 4.2
        );
        when(metricsService.getMetricsReport()).thenReturn(mockMetrics);
        when(batchWriteService.getBufferSnapshot()).thenReturn(Collections.emptyMap());
        when(batchWriteService.getBufferTotalCount()).thenReturn(0L);

        mockMvc.perform(get("/api/search/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheHits").value(5))
                .andExpect(jsonPath("$.cacheHitRate").value(0.71))
                .andExpect(jsonPath("$.p95LatencyMs").value(4.2));
    }
}
