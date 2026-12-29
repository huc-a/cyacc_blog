<script setup lang="ts">
defineProps<{ name: string }>()
const paths: Record<string, string[]> = {
  palette: ['M21 12a9 9 0 1 0-9 9c4 0-1-6 4-6h2q3 0 3-3Z', 'M7 11h.3M10 7.5h.3M15 8.5h.3'],
  moon: ['M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10Z'],
  sun: ['M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1'],
  calendar: ['M3 5h18v16H3zM7 3v4m10-4v4M3 10h18M7 14h1m4 0h1m4 0h.1M7 17h1m4 0h1'],
  down: ['m5 9 7 7 7-7'],
  forward: ['m9 5 7 7-7 7'],
  up: ['M12 20V4m-7 7 7-7 7 7'],
  book: ['M12 6q-4-3-10-2v15q5-1 10 2 5-3 10-2V4q-6-1-10 2v15'],
  folder: ['M3 5h7l2 3h9v12H3Z'],
  check: ['M5 12l5 5L20 6'],
  draft: ['m4 16 12-12a2.8 2.8 0 0 1 4 4L8 20l-5 1zM14 6l4 4'],
  trash: ['M3 6h18M9 6V3h6v3m-10 0 1 15h12l1-15M10 10v7m4-7v7'],
  expand: ['M9 4H4v5m11-5h5v5M4 15v5h5m6 0h5v-5'],
  dashboard: ['M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z'],
  chart: ['M4 4v16h17M9 15v-5m5 5V5m5 10v-3'],
  tags: ['M3 4h9l9 9-8 8-10-10z','M8 7a1 1 0 1 0 0 2 1 1 0 1 0 0-2'],
  image: ['M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z','m3 17 5-5 4 4 3-3 6 6','M16 8a1 1 0 1 0 0 2 1 1 0 1 0 0-2'],
  globe: ['M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M3 12h18M12 3q-8 9 0 18 8-9 0-18'],
  settings: ['M3 7h3m4 0h11M3 17h11m4 0h3','M10 7a2 2 0 1 1-4 0 2 2 0 1 1 4 0M18 17a2 2 0 1 1-4 0 2 2 0 1 1 4 0'],
  accounts: ['M2 20a7 7 0 0 1 14 0M13 8a4 4 0 1 1-8 0 4 4 0 1 1 8 0M16 5a3 3 0 0 1 0 6m1 3a6 6 0 0 1 5 6'],
  logs: ['M4 6h1m4 0h11M4 12h1m4 0h11M4 18h1m4 0h11'],
  logout: ['M10 4H4v16h6m-1-8h12m-5-5 5 5-5 5'],
  menu: ['M4 6h16M4 12h16M4 18h16'],
  home: ['m3 10 9-7 9 7', 'M5 9v12h5v-7h4v7h5V9'],
  article: ['M6 3h9l4 4v14H6z', 'M14 3v5h5', 'M9 12h7M9 16h5'],
  profile: ['M20 21a8 8 0 0 0-16 0', 'M12 13a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z'],
  search: ['M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13', 'm16 16 5 5'],
  close: ['m6 6 12 12M6 18 18 6'],
  mail: ['M3 5h18v14H3z', 'm3 5 9 8 9-8'],
  github: [
    'M9 21v-4c-4 1-4-2-6-2M15 21v-4c0-1-1-2-1-2 5 0 6-3 6-5 0-2-1-3-1-3 0-2 0-3-1-4-2 0-4 2-4 2a11 11 0 0 0-4 0S8 3 6 3C5 4 5 5 6 7c0 0-2 1-2 3 0 3 2 5 6 5-1 0-1 1-1 2'
  ]
}
</script>
<template>
  <svg
    class="site-icon"
    width="18"
    height="18"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.6"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path v-for="(d, i) in paths[name] || paths.article" :key="i" :d="d" />
  </svg>
</template>
