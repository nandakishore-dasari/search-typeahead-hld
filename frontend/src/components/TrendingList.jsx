import React, { useState, useEffect, forwardRef, useImperativeHandle } from 'react';

/**
 * Trending Searches Component.
 * Displays weighted top searches from the past 24 hours, including historical and recent counts.
 */
const TrendingList = forwardRef(({ refreshTrigger }, ref) => {
  const [trending, setTrending] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const fetchTrending = async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await fetch('/api/search/trending?limit=8');
      if (!response.ok) {
        throw new Error('Failed to fetch trending searches');
      }
      const data = await response.json();
      setTrending(data);
    } catch (err) {
      setError('Failed to load trending items');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchTrending();
  }, [refreshTrigger]);

  // Expose reload function to parent components
  useImperativeHandle(ref, () => ({
    reload: fetchTrending
  }));

  return (
    <div className="glass-card animate-slide-up" style={{ height: '100%', display: 'flex', flexDirection: 'column' }}>
      <h3 style={{ marginBottom: '1rem', color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
        <span>📈</span> Trending Searches
      </h3>
      <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: '1.25rem' }}>
        Formula: <code>0.7 × Hist + 0.3 × Recent</code> (Window: 24h)
      </p>

      {loading && trending.length === 0 ? (
        <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', flexGrow: 1, padding: '2rem' }}>
          <div className="spinner" style={{
            width: '24px',
            height: '24px',
            border: '3px solid rgba(255,255,255,0.1)',
            borderTopColor: 'var(--color-accent-purple)',
            borderRadius: '50%',
            animation: 'spin 0.8s linear infinite'
          }} />
        </div>
      ) : error ? (
        <div style={{ color: 'var(--color-error)', padding: '1rem', textAlign: 'center' }}>
          {error}
        </div>
      ) : trending.length === 0 ? (
        <div style={{ color: 'var(--text-muted)', textAlign: 'center', padding: '3rem 1rem', flexGrow: 1 }}>
          No trending queries logged yet. Start searching to generate trends!
        </div>
      ) : (
        <div style={{ overflowX: 'auto', flexGrow: 1 }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left', fontSize: '0.9rem' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid rgba(255,255,255,0.08)', color: 'var(--text-muted)' }}>
                <th style={{ padding: '0.75rem 0.5rem' }}>Term</th>
                <th style={{ padding: '0.75rem 0.5rem', textAlign: 'right' }}>Hist</th>
                <th style={{ padding: '0.75rem 0.5rem', textAlign: 'right' }}>Recent</th>
                <th style={{ padding: '0.75rem 0.5rem', textAlign: 'right', color: 'var(--color-accent-purple)' }}>Score</th>
              </tr>
            </thead>
            <tbody>
              {trending.map((item, idx) => (
                <tr key={idx} style={{ 
                  borderBottom: '1px solid rgba(255,255,255,0.03)',
                  transition: 'background 0.2s',
                  background: idx === 0 ? 'rgba(168, 85, 247, 0.03)' : 'transparent'
                }}>
                  <td style={{ padding: '0.85rem 0.5rem', fontWeight: '500' }}>
                    <span style={{ color: idx < 3 ? 'var(--color-accent-blue)' : 'var(--text-secondary)', marginRight: '0.5rem', fontSize: '0.8rem' }}>
                      {idx + 1}.
                    </span>
                    {item.query}
                  </td>
                  <td style={{ padding: '0.85rem 0.5rem', textAlign: 'right', color: 'var(--text-secondary)' }}>
                    {item.historicalCount}
                  </td>
                  <td style={{ padding: '0.85rem 0.5rem', textAlign: 'right', color: 'var(--text-secondary)' }}>
                    {item.recentCount}
                  </td>
                  <td style={{ padding: '0.85rem 0.5rem', textAlign: 'right', fontWeight: '700', color: 'var(--color-accent-purple)' }}>
                    {item.score.toFixed(1)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
});

export default TrendingList;
