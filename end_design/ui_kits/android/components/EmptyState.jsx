// EmptyState.jsx + ErrorState.jsx — unified system states.
//
// PER THE BRIEF (and SCREEN_MAP §6): empty/loading/error states MUST use the
// same visual language across all screens. Do NOT design unique loaders or
// error panels per screen.
//
// Compose equivalent: components/ScreenStates.kt — EmptyState, ErrorState, LoadingState.

import React from 'react';

export function Empty({ icon = 'inbox', title, body, action }) {
  return (
    <div className="empty">
      <div className="glyph"><span className="ms">{icon}</span></div>
      <h3>{title}</h3>
      {body && <p>{body}</p>}
      {action}
    </div>
  );
}

export function ErrorState({
  title = 'Что-то пошло не так',
  body = 'Проверьте соединение и попробуйте ещё раз.',
  onRetry,
}) {
  return (
    <div className="empty">
      <div className="glyph" style={{ background: 'var(--error-cont)' }}>
        <span className="ms" style={{ color: 'var(--error)' }}>cloud_off</span>
      </div>
      <h3>{title}</h3>
      <p>{body}</p>
      {onRetry && (
        <button className="btn fill dense" onClick={onRetry}>Повторить</button>
      )}
    </div>
  );
}

export function Skel({ w = '100%', h = 16, r = 8, style }) {
  return <div className="skeleton" style={{ width: w, height: h, borderRadius: r, ...style }} />;
}
