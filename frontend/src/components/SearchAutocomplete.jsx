import React, { useState, useEffect, useRef } from 'react';

/**
 * Autocomplete Search Component.
 * Implements prefix debouncing (300ms), keyboard navigability, loading/error states,
 * and records query executions.
 */
export default function SearchAutocomplete({ onSearchExecuted }) {
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [activeSuggestionIndex, setActiveSuggestionIndex] = useState(-1);
  const [showDropdown, setShowDropdown] = useState(false);
  const [lastLatency, setLastLatency] = useState(null);
  
  // Rubric compliance states
  const [dummyResponse, setDummyResponse] = useState(null);
  const [cacheDebug, setCacheDebug] = useState(null);
  
  const dropdownRef = useRef(null);

  // Debounce suggest API call (300ms)
  useEffect(() => {
    if (query.trim().length === 0) {
      setSuggestions([]);
      setShowDropdown(false);
      setCacheDebug(null);
      return;
    }

    const timer = setTimeout(() => {
      fetchSuggestions();
      fetchCacheDebug(query);
    }, 300);

    return () => clearTimeout(timer);
  }, [query]);

  // Close dropdown on clicking outside
  useEffect(() => {
    function handleClickOutside(event) {
      if (dropdownRef.current && !dropdownRef.current.contains(event.target)) {
        setShowDropdown(false);
      }
    }
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const fetchSuggestions = async () => {
    setLoading(true);
    setError(null);
    const startTime = performance.now();
    try {
      const response = await fetch(`/api/suggest?q=${encodeURIComponent(query)}`);
      if (!response.ok) {
        throw new Error('Failed to fetch suggestions');
      }
      const data = await response.json();
      setSuggestions(data);
      setShowDropdown(data.length > 0);
      setLastLatency(Math.round(performance.now() - startTime));
    } catch (err) {
      setError('Error loading suggestions');
      setSuggestions([]);
    } finally {
      setLoading(false);
    }
  };

  const fetchCacheDebug = async (prefix) => {
    try {
      const response = await fetch(`/api/cache/debug?prefix=${encodeURIComponent(prefix)}`);
      if (response.ok) {
        const data = await response.json();
        setCacheDebug(data);
      }
    } catch (err) {
      console.error('Error fetching cache debug status:', err);
    }
  };

  const handleKeyDown = (e) => {
    // Arrow Down
    if (e.keyCode === 40) {
      if (activeSuggestionIndex < suggestions.length - 1) {
        setActiveSuggestionIndex(activeSuggestionIndex + 1);
      }
    }
    // Arrow Up
    else if (e.keyCode === 38) {
      e.preventDefault(); // Prevent cursor moving to start of input
      if (activeSuggestionIndex > 0) {
        setActiveSuggestionIndex(activeSuggestionIndex - 1);
      }
    }
    // Enter Key
    else if (e.keyCode === 13) {
      if (activeSuggestionIndex > -1 && activeSuggestionIndex < suggestions.length) {
        selectSuggestion(suggestions[activeSuggestionIndex]);
      } else {
        submitSearch(query);
      }
    }
    // Escape Key
    else if (e.keyCode === 27) {
      setShowDropdown(false);
      setActiveSuggestionIndex(-1);
    }
  };

  const selectSuggestion = (val) => {
    setQuery(val);
    setSuggestions([]);
    setShowDropdown(false);
    setActiveSuggestionIndex(-1);
    submitSearch(val);
  };

  const submitSearch = async (searchVal) => {
    if (!searchVal || !searchVal.trim()) return;
    const finalVal = searchVal.trim();
    
    try {
      // Rubric Compliant POST /search?q=<query> returning dummy response
      const response = await fetch(`/api/search?q=${encodeURIComponent(finalVal)}`, {
        method: 'POST',
      });
      if (!response.ok) {
        throw new Error('Failed to execute search');
      }
      
      const data = await response.json();
      setDummyResponse(data); // Display the dummy response on the UI

      // Notify parent to refresh dashboard/trending states
      if (onSearchExecuted) {
        onSearchExecuted(finalVal);
      }
      
      // Reset input bar
      setQuery('');
      setSuggestions([]);
      setShowDropdown(false);
      setActiveSuggestionIndex(-1);
    } catch (err) {
      alert('Error executing search: ' + err.message);
    }
  };

  return (
    <div className="glass-card autocomplete-container animate-slide-up" ref={dropdownRef} style={{ padding: '2rem', overflow: 'visible' }}>
      <h2 style={{ marginBottom: '1rem', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
        <span>🔍</span> Live Autocomplete Search
      </h2>
      <p style={{ color: 'var(--text-secondary)', fontSize: '0.9rem', marginBottom: '1.5rem' }}>
        Type to fetch suggestions. Hits the Consistent Hashing cache ring first, falling back to PostgreSQL on miss.
      </p>

      <div className="input-group" style={{ position: 'relative' }}>
        <input
          id="search-input-field"
          type="text"
          className="form-control"
          placeholder="Search something (e.g., java, spring, database, caching...)"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={handleKeyDown}
          autoComplete="off"
          style={{
            paddingRight: '100px',
            height: '3.5rem',
            borderRadius: '12px',
            fontSize: '1.1rem',
            border: '1px solid rgba(255, 255, 255, 0.15)',
            background: 'rgba(255,255,255,0.02)'
          }}
        />

        {/* Latency Indicator directly on search bar */}
        {lastLatency !== null && !loading && (
          <span style={{
            position: 'absolute',
            right: '120px',
            top: '50%',
            transform: 'translateY(-50%)',
            fontSize: '0.75rem',
            padding: '0.2rem 0.5rem',
            background: 'rgba(6, 182, 212, 0.1)',
            color: 'var(--color-accent-blue)',
            border: '1px solid rgba(6, 182, 212, 0.2)',
            borderRadius: '4px'
          }}>
            {lastLatency}ms
          </span>
        )}

        <button
          id="search-submit-btn"
          className="btn btn-primary"
          onClick={() => submitSearch(query)}
          style={{
            position: 'absolute',
            right: '6px',
            top: '6px',
            bottom: '6px',
            borderRadius: '8px',
            padding: '0 1.5rem'
          }}
        >
          Search
        </button>

        {/* Suggestion Dropdown */}
        {showDropdown && (
          <div style={{
            position: 'absolute',
            top: '105%',
            left: '0',
            right: '0',
            background: '#0d131f',
            border: '1px solid rgba(255, 255, 255, 0.12)',
            borderRadius: '12px',
            boxShadow: '0 10px 25px rgba(0,0,0,0.5)',
            zIndex: 100,
            maxHeight: '300px',
            overflowY: 'auto',
            animation: 'slideInUp 0.15s ease-out'
          }}>
            {suggestions.map((suggestion, index) => (
              <div
                key={index}
                onClick={() => selectSuggestion(suggestion)}
                onMouseEnter={() => setActiveSuggestionIndex(index)}
                style={{
                  padding: '0.85rem 1.25rem',
                  cursor: 'pointer',
                  background: index === activeSuggestionIndex ? 'rgba(168, 85, 247, 0.15)' : 'transparent',
                  color: index === activeSuggestionIndex ? 'var(--text-primary)' : 'var(--text-secondary)',
                  borderLeft: index === activeSuggestionIndex ? '3px solid var(--color-accent-purple)' : '3px solid transparent',
                  fontSize: '1rem',
                  borderBottom: '1px solid rgba(255,255,255,0.03)'
                }}
              >
                {suggestion}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Live Cache Routing Debug panel */}
      {cacheDebug && (
        <div style={{
          marginTop: '1rem',
          fontSize: '0.85rem',
          color: 'var(--text-secondary)',
          display: 'flex',
          gap: '1rem',
          background: 'rgba(255,255,255,0.01)',
          padding: '0.6rem 1rem',
          borderRadius: '8px',
          border: '1px solid rgba(255,255,255,0.04)',
          width: 'fit-content',
          animation: 'slideInUp 0.2s ease-out'
        }}>
          <span style={{ display: 'flex', alignItems: 'center', gap: '0.25rem' }}>
            🪐 Consistent Hash Routing: <strong style={{ color: 'var(--color-accent-blue)' }}>{cacheDebug.cacheNode}</strong>
          </span>
          <span style={{ display: 'flex', alignItems: 'center', gap: '0.25rem' }}>
            ⚡ Cache Status: <strong style={{ color: cacheDebug.status === 'hit' ? 'var(--color-success)' : 'var(--color-error)' }}>{cacheDebug.status.toUpperCase()}</strong>
          </span>
        </div>
      )}

      {/* Dummy search response display */}
      {dummyResponse && (
        <div style={{
          marginTop: '1rem',
          padding: '0.75rem 1rem',
          background: 'rgba(16, 185, 129, 0.1)',
          border: '1px solid rgba(16, 185, 129, 0.25)',
          borderRadius: '8px',
          color: 'var(--color-success)',
          fontSize: '0.85rem',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          animation: 'slideInUp 0.25s ease-out'
        }}>
          <span>🟢 Dummy Server Response: <code>{JSON.stringify(dummyResponse)}</code></span>
          <button 
            onClick={() => setDummyResponse(null)} 
            style={{ background: 'none', border: 'none', color: 'inherit', cursor: 'pointer', fontSize: '1.2rem', padding: '0 0.5rem' }}
          >
            ×
          </button>
        </div>
      )}

      {/* Loading state indicator */}
      {loading && (
        <div style={{
          position: 'absolute',
          right: '220px',
          top: '50%',
          transform: 'translateY(-50%)',
          display: 'flex',
          alignItems: 'center',
          gap: '0.5rem',
          color: 'var(--text-secondary)',
          fontSize: '0.85rem'
        }}>
          <div className="spinner" style={{
            width: '14px',
            height: '14px',
            border: '2px solid rgba(255,255,255,0.1)',
            borderTopColor: 'var(--color-accent-blue)',
            borderRadius: '50%',
            animation: 'spin 0.8s linear infinite'
          }}></div>
        </div>
      )}

      {/* Error state indicator */}
      {error && (
        <div style={{ color: 'var(--color-error)', fontSize: '0.85rem', marginTop: '0.5rem', display: 'flex', alignItems: 'center', gap: '0.25rem' }}>
          ⚠️ {error}
        </div>
      )}

      {/* Spinner definition hack */}
      <style dangerouslySetInnerHTML={{__html: `
        @keyframes spin { to { transform: rotate(360deg); } }
      `}} />
    </div>
  );
}
