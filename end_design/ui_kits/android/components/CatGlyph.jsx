// CatGlyph.jsx — coloured category badge (hero glyphs on event cards, list rows).
// The gradient is fixed per category and identical in both themes — see the
// CATEGORIES table. Never mix the brand green into category gradients.
//
// Compose: Box with Brush.linearGradient + Icon (Material Symbols).
// Category solid color (CatChip) is used for chips, dots, message tints.

import React from 'react';

export const CATEGORIES = {
  conference:  { grad: 'linear-gradient(135deg,#6E5BFF 0%,#3B7BFF 100%)',   solid: '#5B6BFF', icon: 'forum',    label: 'Конференция' },
  hackathon:   { grad: 'linear-gradient(135deg,#00B894 0%,#00D4A5 100%)',   solid: '#00B894', icon: 'code',     label: 'Хакатон' },
  webinar:     { grad: 'linear-gradient(135deg,#2A6FDB 0%,#4FB3FF 100%)',   solid: '#3B8FE8', icon: 'videocam', label: 'Вебинар' },
  roundtable:  { grad: 'linear-gradient(135deg,#E45A6F 0%,#B23E7C 100%)',   solid: '#C7466F', icon: 'group',    label: 'Круглый стол' },
  masterclass: { grad: 'linear-gradient(135deg,#FFA726 0%,#FF7043 100%)',   solid: '#F2913A', icon: 'palette',  label: 'Мастер-класс' },
};

export function CatGlyph({ kind = 'conference', size = 'md' }) {
  const c = CATEGORIES[kind];
  const cls = ['cat-glyph', size === 'sm' && 'sm', size === 'lg' && 'lg'].filter(Boolean).join(' ');
  return (
    <div className={cls} style={{ '--cat-grad': c.grad }}>
      <span className="ms">{c.icon}</span>
    </div>
  );
}

export function CatChip({ kind, dense = false }) {
  const c = CATEGORIES[kind];
  const cls = ['chip', dense && 'dense'].filter(Boolean).join(' ');
  return (
    <span className={cls}>
      <span style={{ width: 6, height: 6, borderRadius: 999, background: c.solid, display: 'inline-block' }} />
      {c.label}
    </span>
  );
}
