// Avatar.jsx — user (circle) or СНО (rounded square) avatar with initials.
//
// SHAPE IS A SIGNAL — do not blur this convention:
//   • person  → border-radius: 999px (.avatar)
//   • SNO     → border-radius: 8/10/14/18px depending on size (.avatar.sno)
//
// `name` is split on whitespace; first letter of first two words is used as initials.
// `color` overrides the gradient (mostly used for SNO category colour).
// `src` falls back to initials gradient when avatar upload isn't implemented yet
// (per runtime audit, avatar upload is NOT functional in Register; only EditProfile).

import React from 'react';

export function Avatar({ name = '?', size = 'md', sno = false, color, src }) {
  const initials = name.split(' ').map((s) => s[0]).slice(0, 2).join('').toUpperCase();
  const cls = ['avatar', size, sno && 'sno'].filter(Boolean).join(' ');
  const bg = color || 'linear-gradient(135deg,#E91E63 0%,#FF5722 100%)';
  return (
    <div className={cls} style={{ background: bg }}>
      {src ? <img src={src} alt={name} style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : initials}
    </div>
  );
}
