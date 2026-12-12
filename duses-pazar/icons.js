const art = {
  coin: `<circle cx="20" cy="21" r="17" fill="#ed8b13"/>
    <circle cx="20" cy="18" r="16" fill="#ffe561"/>
    <circle cx="20" cy="18" r="11" fill="#ffb920" stroke="#df8c11"/>
    <path d="M18 11v13q8 0 8-8m-12 1 9-4m-9 8 9-4" fill="none" stroke="#9f5512" stroke-width="2.8"/>
    <path d="M9 11q2-4 7-5" fill="none" stroke="#fffae1" stroke-width="3"/>`,
  bag: `<path d="M14 10V5q6-6 12 0v5" fill="none" stroke-width="3"/>
    <rect x="2" y="21" width="36" height="14" rx="4" fill="#a95d2b"/>
    <rect x="6" y="7" width="28" height="31" rx="8" fill="#d27a36"/>
    <rect x="6" y="7" width="28" height="14" rx="6" fill="#ffa948"/>
    <rect x="11" y="24" width="18" height="10" rx="3" fill="#fba341"/>
    <path d="M11 28h18" stroke="#9e5027"/>
    <rect x="17" y="16" width="6" height="8" rx="2" fill="#ffe068"/>`,
  sun: `<path d="M20 2v4m0 28v4M2 20h4m28 0h4M7 7l3 3m20 20 3 3M7 33l3-3m20-20 3-3" stroke="#ef8d16" stroke-width="3.6"/>
    <circle cx="20" cy="20" r="10.8" fill="#ffda3f" stroke="#e8881d"/>
    <path d="M14 18q1-4 5-5" fill="none" stroke="#fff5b2" stroke-width="3"/>`,
  tomato:`<path fill="#ff4736" d="M20 10C-3-2-4 38 20 37 44 38 42 1 20 10Z"/>
    <path d="M9 14l8-4-5-6 8 4 6-6-1 7 8 3-10 1-3 5-3-6Z" fill="#73b538" stroke="#346325"/>
    <path d="M8 22q0-3 2-4" fill="none" stroke="#ffb3a2" stroke-width="4"/>`,
  orange:`<circle cx="19" cy="22" r="15.5" fill="#ffa211"/>
    <path fill="#75b827" d="M20 8Q24-2 36 3q-4 11-16 5Z"/>
    <path d="M10 20q0-4 4-6" fill="none" stroke="#ffe178" stroke-width="4"/>`,
  grape:`<path fill="#8ebf29" d="M18 11Q19-1 34 3q-5 11-16 8Z"/>
    ${[[19,31],[14,23],[25,23],[9,15],[20,15],[31,15]].map(([x,y])=>`<circle cx="${x}" cy="${y}" r="6.4" fill="#a460ce"/>`).join('')}`,
  pear:`<path d="M20 11l4-9" stroke-width="4"/><path fill="#bada34" d="M12 13c0-9 16-9 16 0 1 7 7 8 7 15 0 14-30 14-30 0 0-7 6-9 7-15Z"/>
    <path d="M11 26l3-4" stroke="#f6ff99" stroke-width="4"/>`,
  melon:`<ellipse cx="20" cy="21" rx="18" ry="15" fill="#8eca39"/>
    <path d="M16 7q-13 14 0 28M24 7q13 14 0 28M20 8v26" stroke="#288242" fill="none" stroke-width="4"/>`,
  eggplant:`<path fill="#9957be" d="M21 9q-2 9-13 13c-16 11 6 25 21 7 8-10 5-24-8-20Z"/><path d="M17 10l9-3 7-5-1 7 5 7-8-2-4 5-2-7Z" fill="#70ab32"/>`,
  star:`<path fill="#ffcc27" stroke="#8c4d13" d="M20 2l6 11 12 2-9 9 2 13-11-6-11 6 2-13-9-9 12-2Z"/><path d="M13 18l5-1 3-6" stroke="#fff695" stroke-width="3" fill="none"/>`,
  sound:`<path d="M4 14h7l9-8v28l-9-8H4Z" fill="currentColor" stroke="currentColor"/>
    <path d="M25 14q6 6 0 12m5-18q12 12 0 24" stroke="currentColor" fill="none" stroke-width="3"/>`,
  muted:`<path d="M3 14h7l9-8v28l-9-8H3Z" fill="currentColor" stroke="currentColor"/>
    <path d="M25 15l11 11m0-11L25 26" stroke="currentColor" stroke-width="3"/>`,
  mouse:`<rect x="8" y="2" width="24" height="36" rx="12" fill="none" stroke="currentColor" stroke-width="3"/>
    <path d="M20 10v6" stroke="currentColor" stroke-width="4"/>`,
  shop:`<path fill="#ffaa42" d="M5 15h30v22H5Z"/><path fill="#fff0bc" d="M10 22h9v9h-9zm14 0h7v15h-7z"/>
    <path fill="#f96945" d="M6 4h28l4 10q-2 8-9 3-5 5-9 0-5 5-9 0-7 5-9-3Z"/>`,
}
export const icon = name => `<svg aria-hidden="true" viewBox="0 0 40 40" stroke="#542f20" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">${art[name]}</svg>`
