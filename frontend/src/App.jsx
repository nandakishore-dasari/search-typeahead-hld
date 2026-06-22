import React, { useState, useRef } from 'react';
import SearchAutocomplete from './components/SearchAutocomplete.jsx';
import TrendingList from './components/TrendingList.jsx';
import MetricsDashboard from './components/MetricsDashboard.jsx';

/**
 * Main application dashboard rendering navbar, autocompletion search box,
 * and side components for trending search popularity lists and metrics telemetries.
 */
export default function App() {
  const [refreshTrigger, setRefreshTrigger] = useState(0);
  
  const trendingRef = useRef(null);
  const metricsRef = useRef(null);

  // When a search is executed, refresh both the trending and metrics components
  const handleSearchExecuted = (query) => {
    setRefreshTrigger((prev) => prev + 1);
    
    // Manually trigger immediate reload if reference is mounted
    if (trendingRef.current) trendingRef.current.reload();
    if (metricsRef.current) metricsRef.current.reload();
  };

  const handleFlushComplete = () => {
    // Reload trending list as database updates were committed
    if (trendingRef.current) trendingRef.current.reload();
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', minHeight: '100vh' }}>
      {/* Top Header Navigation */}
      <header className="navbar">
        <div className="brand">
          <span>⚡</span> Search Typeahead HLD System
          <span className="badge">System Design</span>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.85rem', color: 'var(--text-secondary)' }}>
          <span style={{
            width: '8px',
            height: '8px',
            background: 'var(--color-success)',
            borderRadius: '50%',
            display: 'inline-block',
            boxShadow: '0 0 8px var(--color-success)'
          }}></span>
          Simulated Distributed Cache Active
        </div>
      </header>

      {/* Main Dashboard Layout */}
      <main className="app-container">
        
        {/* Row 1: Main Typeahead search widget */}
        <SearchAutocomplete onSearchExecuted={handleSearchExecuted} />

        {/* Row 2: Secondary content split */}
        <div className="dashboard-grid">
          {/* Left / Top column: System Diagnostics */}
          <MetricsDashboard 
            ref={metricsRef} 
            onFlushComplete={handleFlushComplete} 
          />

          {/* Right / Bottom column: Trending Popularities */}
          <TrendingList 
            ref={trendingRef} 
            refreshTrigger={refreshTrigger} 
          />
        </div>
      </main>

      {/* Footer copyright */}
      <footer>
        <p>Search Typeahead System (High Level Design Evaluation Submission)</p>
        <p style={{ marginTop: '0.5rem', fontSize: '0.75rem', color: 'var(--text-muted)' }}>
          Built with Spring Boot 3, Java 21, React, Vite, and PostgreSQL.
        </p>
      </footer>
    </div>
  );
}
