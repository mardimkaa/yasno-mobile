// EventCard.jsx — hero event card with category gradient + key facts row.
//
// Two variants in the full kit:
//   • Editorial  — full-bleed cat-glyph at top, title below
//   • Ticket     — compact horizontal: glyph + meta + sticky CTA
// This file shows the Editorial variant as a reference. See index.html for Ticket.
//
// Compose: EventHeroCard.kt (already exists in the codebase).

import React from 'react';
import { CatGlyph, CATEGORIES } from './CatGlyph.jsx';

export function EventCard({
  category = 'hackathon',
  title,
  date,         // "20 мая · ср"
  time,         // "18:00"
  going,        // 124
  capacity,     // 200
  sno,          // "СНО «ИИ и МО»"
  status,       // 'open' | 'registered' | 'pending' | 'closed' | 'past'
  onClick,
}) {
  const c = CATEGORIES[category];
  const pct = capacity ? Math.round((going / capacity) * 100) : 0;
  return (
    <div className="card" onClick={onClick} style={{ display: 'flex', flexDirection: 'column', gap: 12, padding: 14, cursor: 'pointer' }}>
      <div style={{ display: 'flex', gap: 12 }}>
        <CatGlyph kind={category} size="lg" />
        <div style={{ display: 'flex', flexDirection: 'column', gap: 4, minWidth: 0, flex: 1 }}>
          <div className="row" style={{ gap: 6 }}>
            <span className="chip dense" style={{ background: 'transparent', border: '1px solid var(--outline)' }}>
              <span className="dot" style={{ background: c.solid, width: 6, height: 6, borderRadius: 999 }} />
              {c.label}
            </span>
            {status === 'registered' && <span className="badge-pill success">Записан</span>}
            {status === 'pending' && <span className="badge-pill warning">Ожидает</span>}
            {status === 'closed' && <span className="badge-pill error">Закрыта запись</span>}
          </div>
          <div style={{ font: 'var(--t-title-l)', letterSpacing: '-0.01em' }}>{title}</div>
          <div style={{ font: 'var(--t-body-s)', color: 'var(--on-surface-var)' }}>
            {date} · {time} · {sno}
          </div>
        </div>
      </div>
      {capacity && (
        <div>
          <div style={{ height: 6, borderRadius: 999, background: 'var(--surface-2)', overflow: 'hidden' }}>
            <div style={{ width: `${pct}%`, height: '100%', background: c.solid }} />
          </div>
          <div style={{ font: 'var(--t-label-s)', color: 'var(--on-surface-var)', marginTop: 4 }}>
            {going} / {capacity} участников · {pct}%
          </div>
        </div>
      )}
    </div>
  );
}
