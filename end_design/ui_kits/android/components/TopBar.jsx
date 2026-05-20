// TopBar.jsx — Material 3 top app bar.
//
// `large` switches to a tall (100px) display title bar with the title left-aligned
// at the bottom — used on landing screens like Home / Profile.
//
// Compose equivalent: TopAppBar (small) / LargeTopAppBar.

import React from 'react';

export function TopBar({ title, lead, trail, large = false, subtitle }) {
  return (
    <div className={`yas-top ${large ? 'lg' : ''}`}>
      {lead}
      <div style={{ flex: 1, minWidth: 0 }}>
        <h1>{title}</h1>
        {subtitle && <div style={{ font: 'var(--t-label-m)', color: 'var(--on-surface-var)' }}>{subtitle}</div>}
      </div>
      {trail}
    </div>
  );
}

export function IconBtn({ icon, fill = false, tonal = false, onClick, badge, color }) {
  return (
    <button
      className={`icon-btn ${tonal ? 'tonal' : ''}`}
      onClick={onClick}
      style={{ position: 'relative', color }}
    >
      <span className={`ms ${fill ? 'fill' : ''}`}>{icon}</span>
      {badge != null && (
        <span style={{
          position: 'absolute', top: 4, right: 4,
          minWidth: 16, height: 16, borderRadius: 8,
          background: 'var(--error)', color: '#fff',
          font: '700 10px/16px var(--font-sans)',
          padding: '0 4px',
        }}>{badge}</span>
      )}
    </button>
  );
}
