// Field.jsx — outlined text field, M3-style filled variant (background = surface-2).
//
// Props:
//   label       — small caption above
//   icon        — leading Material Symbols Rounded glyph
//   trail       — trailing element (icon, button, …)
//   value, placeholder — content
//   focus, error — visual state (this is a display component, not a controlled input)
//   helper      — secondary text below; use `error` class for red helper
//   multiline   — renders <textarea> instead of <input>
//
// Compose equivalent: OutlinedTextField, leadingIcon, trailingIcon, supportingText.
// Auto-validation in code; ViewModels expose error strings under each field.

import React from 'react';

export function Field({
  label,
  icon,
  value,
  placeholder,
  type = 'text',
  focus = false,
  error = false,
  helper,
  trail,
  multiline = false,
}) {
  const InputTag = multiline ? 'textarea' : 'input';
  const wrapCls = ['input', focus && 'focus', error && 'error'].filter(Boolean).join(' ');
  return (
    <div className="field">
      {label && <label className="lbl">{label}</label>}
      <div className={wrapCls}>
        {icon && <span className="ms">{icon}</span>}
        <InputTag type={type} value={value} placeholder={placeholder} readOnly />
        {trail}
      </div>
      {helper && <div className={`helper ${error ? 'error' : ''}`}>{helper}</div>}
    </div>
  );
}
