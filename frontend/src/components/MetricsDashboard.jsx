import React, { useState, useEffect, forwardRef, useImperativeHandle } from 'react';

/**
 * System Metrics Dashboard Component.
 * Visualizes cache rates, DB read/write sizes, P95 latencies,
 * consistent hashing active nodes, and memory buffering states.
 */
const MetricsDashboard = forwardRef((props, ref) => {
  const [metrics, setMetrics] = useState(null);
  const [cacheNodes, setCacheNodes] = useState([]);
  const [newNodeId, setNewNodeId] = useState('');
  const [loading, setLoading] = useState(false);

  const fetchData = async () => {
    try {
      // 1. Fetch system performance metrics
      const metricsRes = await fetch('/api/search/metrics');
      const metricsData = await metricsRes.json();
      setMetrics(metricsData);

      // 2. Fetch cache nodes status
      const cacheRes = await fetch('/api/search/cache/status');
      const cacheData = await cacheRes.json();
      setCacheNodes(cacheData);
    } catch (err) {
      console.error('Error fetching dashboard statistics:', err);
    }
  };

  useEffect(() => {
    fetchData();
    // Poll metrics every 3 seconds for active visual updates
    const interval = setInterval(fetchData, 3000);
    return () => clearInterval(interval);
  }, []);

  // Expose reload method to parent
  useImperativeHandle(ref, () => ({
    reload: fetchData
  }));

  const handleForceFlush = async () => {
    setLoading(true);
    try {
      await fetch('/api/search/cache/flush', { method: 'POST' });
      await fetchData();
      if (props.onFlushComplete) props.onFlushComplete();
    } catch (err) {
      alert('Error triggering flush');
    } finally {
      setLoading(false);
    }
  };

  const handleClearCache = async () => {
    try {
      await fetch('/api/search/cache/clear', { method: 'POST' });
      await fetchData();
    } catch (err) {
      alert('Error clearing cache');
    }
  };

  const handleResetMetrics = async () => {
    try {
      await fetch('/api/search/metrics/reset', { method: 'POST' });
      await fetchData();
    } catch (err) {
      alert('Error resetting metrics');
    }
  };

  const handleAddNode = async (e) => {
    e.preventDefault();
    if (!newNodeId.trim()) return;
    try {
      const response = await fetch(`/api/search/cache/add-node?nodeId=${encodeURIComponent(newNodeId.trim())}`, {
        method: 'POST',
      });
      if (response.ok) {
        setNewNodeId('');
        await fetchData();
      }
    } catch (err) {
      alert('Error adding cache node');
    }
  };

  const handleRemoveNode = async (nodeId) => {
    if (!window.confirm(`Are you sure you want to decommission cache node: ${nodeId}?`)) return;
    try {
      const response = await fetch(`/api/search/cache/remove-node?nodeId=${encodeURIComponent(nodeId)}`, {
        method: 'POST',
      });
      if (response.ok) {
        await fetchData();
      }
    } catch (err) {
      alert('Error removing cache node');
    }
  };

  if (!metrics) {
    return (
      <div className="glass-card" style={{ padding: '3rem', textAlign: 'center' }}>
        Loading System Design Metrics...
      </div>
    );
  }

  const hitRatePercentage = (metrics.cacheHitRate * 100).toFixed(1);

  return (
    <div className="glass-card animate-slide-up" style={{ display: 'flex', flexDirection: 'column', gap: '2rem' }}>
      {/* Telemetry Header */}
      <div>
        <h3 style={{ color: 'var(--text-primary)', display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          <span>⚡</span> System Telemetry & HLD Metrics
        </h3>
        <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginTop: '0.25rem' }}>
          Real-time diagnostics from consistent hash ring router and search aggregation buffer.
        </p>
      </div>

      {/* Grid of basic metric cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(130px, 1fr))', gap: '1rem' }}>
        <div style={{ background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', border: '1px solid rgba(255,255,255,0.03)' }}>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>CACHE HIT RATE</div>
          <div style={{ fontSize: '1.5rem', fontWeight: '700', color: hitRatePercentage > 50 ? 'var(--color-success)' : 'var(--color-accent-blue)', margin: '0.25rem 0' }}>
            {hitRatePercentage}%
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
            Hits: {metrics.cacheHits} / Misses: {metrics.cacheMisses}
          </div>
        </div>

        <div style={{ background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', border: '1px solid rgba(255,255,255,0.03)' }}>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>P95 LATENCY</div>
          <div style={{ fontSize: '1.5rem', fontWeight: '700', color: 'var(--color-accent-blue)', margin: '0.25rem 0' }}>
            {metrics.p95LatencyMs.toFixed(1)} <span style={{ fontSize: '0.9rem', fontWeight: '400' }}>ms</span>
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
            Avg: {metrics.averageLatencyMs.toFixed(1)}ms
          </div>
        </div>

        <div style={{ background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', border: '1px solid rgba(255,255,255,0.03)' }}>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>DATABASE ACCESS</div>
          <div style={{ fontSize: '1.5rem', fontWeight: '700', color: 'var(--color-accent-pink)', margin: '0.25rem 0' }}>
            {metrics.dbReads} <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', fontWeight: '400' }}>R</span> / {metrics.dbWrites} <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)', fontWeight: '400' }}>W</span>
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
            Throughput: {metrics.searchesProcessed} searches
          </div>
        </div>

        <div style={{ background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', border: '1px solid rgba(255,255,255,0.03)' }}>
          <div style={{ fontSize: '0.75rem', color: 'var(--text-muted)' }}>BUFFER FLUSHES</div>
          <div style={{ fontSize: '1.5rem', fontWeight: '700', color: 'var(--color-success)', margin: '0.25rem 0' }}>
            {metrics.batchFlushes}
          </div>
          <div style={{ fontSize: '0.7rem', color: 'var(--text-muted)' }}>
            Total counts: {metrics.bufferTotalCount}
          </div>
        </div>
      </div>

      <hr style={{ border: 'none', height: '1px', background: 'rgba(255,255,255,0.08)' }} />

      {/* Consistent Hashing Ring Nodes */}
      <div>
        <h4 style={{ color: 'var(--text-primary)', marginBottom: '0.75rem', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>🪐 Cache Ring Topology</span>
          <span style={{ fontSize: '0.75rem', color: 'var(--color-accent-blue)', background: 'rgba(6,182,212,0.1)', padding: '0.15rem 0.5rem', borderRadius: '4px' }}>
            {cacheNodes.length} Active Nodes
          </span>
        </h4>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem', marginBottom: '1rem' }}>
          {cacheNodes.map((node) => (
            <div key={node.nodeId} style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              padding: '0.65rem 1rem',
              background: 'rgba(255,255,255,0.02)',
              border: '1px solid rgba(255,255,255,0.04)',
              borderRadius: '8px'
            }}>
              <div>
                <span style={{ color: 'var(--text-primary)', fontWeight: '500' }}>💻 {node.nodeId}</span>
                <span style={{ fontSize: '0.7rem', color: 'var(--text-muted)', marginLeft: '0.75rem' }}>
                  ({node.size} prefixes cached)
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '1rem' }}>
                <span style={{ fontSize: '0.75rem', color: 'var(--text-secondary)' }}>
                  Hits: <span style={{ color: 'var(--color-success)', fontWeight: '600' }}>{node.hits}</span> | Misses: <span style={{ color: 'var(--color-error)' }}>{node.misses}</span>
                </span>
                <button
                  onClick={() => handleRemoveNode(node.nodeId)}
                  disabled={cacheNodes.length <= 1}
                  className="btn btn-danger"
                  style={{ padding: '0.2rem 0.5rem', fontSize: '0.75rem', borderRadius: '4px' }}
                  title="Remove from Ring"
                >
                  Decommission
                </button>
              </div>
            </div>
          ))}
        </div>

        {/* Form to add physical node */}
        <form onSubmit={handleAddNode} style={{ display: 'flex', gap: '0.5rem' }}>
          <input
            type="text"
            className="form-control"
            placeholder="New Node ID (e.g. cache-node-4)"
            value={newNodeId}
            onChange={(e) => setNewNodeId(e.target.value)}
            style={{ padding: '0.5rem 0.75rem', fontSize: '0.85rem' }}
          />
          <button type="submit" className="btn btn-success" style={{ padding: '0.5rem 1rem', fontSize: '0.85rem', flexShrink: 0 }}>
            + Provision Node
          </button>
        </form>
      </div>

      <hr style={{ border: 'none', height: '1px', background: 'rgba(255,255,255,0.08)' }} />

      {/* Memory Write Buffer Status */}
      <div>
        <h4 style={{ color: 'var(--text-primary)', marginBottom: '0.75rem', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <span>📥 Search Buffer (Write Queue)</span>
          <span style={{ fontSize: '0.75rem', color: 'var(--color-accent-pink)', background: 'rgba(236,72,153,0.1)', padding: '0.15rem 0.5rem', borderRadius: '4px' }}>
            Pending updates: {metrics.bufferTotalCount}
          </span>
        </h4>
        
        {metrics.bufferTotalCount === 0 ? (
          <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', background: 'rgba(255,255,255,0.01)', padding: '1rem', borderRadius: '8px', border: '1px dashed rgba(255,255,255,0.05)', textAlign: 'center', marginBottom: '1rem' }}>
            Write queue is empty. Database reads/writes are idle.
          </div>
        ) : (
          <div style={{ marginBottom: '1rem' }}>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', maxHeight: '100px', overflowY: 'auto', background: 'rgba(255,255,255,0.02)', padding: '0.75rem', borderRadius: '8px', border: '1px solid rgba(255,255,255,0.04)' }}>
              {Object.entries(metrics.bufferedQueries).map(([query, count]) => (
                <span key={query} style={{
                  fontSize: '0.75rem',
                  background: 'rgba(255,255,255,0.04)',
                  padding: '0.2rem 0.5rem',
                  borderRadius: '4px',
                  border: '1px solid rgba(255,255,255,0.06)',
                  color: 'var(--text-secondary)'
                }}>
                  {query}: <span style={{ color: 'var(--color-accent-pink)', fontWeight: '600' }}>+{count}</span>
                </span>
              ))}
            </div>
          </div>
        )}

        {/* Dashboard actions */}
        <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap' }}>
          <button
            onClick={handleForceFlush}
            disabled={metrics.bufferTotalCount === 0 || loading}
            className="btn btn-primary"
            style={{ fontSize: '0.85rem', padding: '0.5rem 1rem' }}
          >
            {loading ? 'Flushing...' : '⚡ Force Flush Queue'}
          </button>
          <button
            onClick={handleClearCache}
            className="btn btn-secondary"
            style={{ fontSize: '0.85rem', padding: '0.5rem 1rem' }}
          >
            🗑️ Clear Cache
          </button>
          <button
            onClick={handleResetMetrics}
            className="btn btn-secondary"
            style={{ fontSize: '0.85rem', padding: '0.5rem 1rem', marginLeft: 'auto' }}
          >
            🔄 Reset Statistics
          </button>
        </div>
      </div>
    </div>
  );
});

export default MetricsDashboard;
