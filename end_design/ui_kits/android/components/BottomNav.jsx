// BottomNav.jsx — Material 3 NavigationBar (4 items).
// Active item uses a pill background (--secondary-cont) with a FILL=1 icon.
// `active` is the id of the active item.
//
// IMPORTANT: bottom nav has FOUR items, not three. The runtime audit confirms
// "Сообщения" was removed; it's reached via context buttons or deep link.
//
// Compose equivalent: NavigationBar with NavigationBarItem × 4, icon FILL = 1 when selected.

import React from 'react';

const items = [
  { id: 'home',   icon: 'home',   label: 'Лента' },
  { id: 'events', icon: 'event',  label: 'События' },
  { id: 'sno',    icon: 'groups', label: 'СНО' },
  { id: 'profile',icon: 'person', label: 'Профиль' },
];

export function BottomNav({ active = 'home', badges = {} }) {
  return (
    <div className="yas-bottom-nav">
      {items.map((it) => {
        const isActive = it.id === active;
        const badge = badges[it.id];
        return (
          <div key={it.id} className={`item ${isActive ? 'active' : ''}`}>
            <div className="pill">
              <span className={`ms ${isActive ? 'fill' : ''}`}>{it.icon}</span>
            </div>
            {it.label}
            {badge != null && <span className="badge">{badge}</span>}
          </div>
        );
      })}
    </div>
  );
}
