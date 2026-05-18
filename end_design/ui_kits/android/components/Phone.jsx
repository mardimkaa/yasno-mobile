// Phone.jsx — 360×780 device shell with status bar.
// Apply theme via the `theme` prop ("dark" | "light") — sets data-theme on the root.
// Children render inside a column flex: top app bar, body, bottom nav.
//
// Requires the design tokens from colors_and_type.css to be imported in the page.
// Compose equivalent: Scaffold(topBar = …, bottomBar = …, content = …) inside YasnoTheme.

import React from 'react';

export function Phone({ theme = 'dark', children, statusBar = true, time = '14:28' }) {
  return (
    <div className="yas yas-phone" data-theme={theme}>
      {statusBar && (
        <div className="yas-status">
          <span>{time}</span>
          <div className="s-icons">
            <span className="ms">signal_cellular_alt</span>
            <span className="ms">wifi</span>
            <span className="ms">battery_full</span>
          </div>
        </div>
      )}
      {children}
    </div>
  );
}
