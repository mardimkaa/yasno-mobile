// Btn.jsx — pill button family (fill / tonal / outline / text / danger).
// Default height: 48 (touch target). `dense` shrinks to 36 for inline actions.
//
// Variants map to Compose:
//   fill          → Button(colors = primary)
//   tonal         → FilledTonalButton
//   outline       → OutlinedButton
//   text          → TextButton
//   danger        → Button(colors = error)
//   danger-outline→ OutlinedButton(colors = error)

import React from 'react';

export function Btn({
  children,
  variant = 'fill',
  icon,
  full = false,
  dense = false,
  disabled = false,
  onClick,
  style,
}) {
  const cls = [
    'btn',
    variant,
    full && 'full',
    dense && 'dense',
    disabled && 'disabled',
  ].filter(Boolean).join(' ');

  return (
    <button className={cls} disabled={disabled} onClick={onClick} style={style}>
      {icon && <span className="ms">{icon}</span>}
      {children}
    </button>
  );
}
