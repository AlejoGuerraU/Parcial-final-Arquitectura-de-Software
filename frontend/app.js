const API_VERSION = '1';

// URL base del backend. En local (mismo origen) queda vacío.
// En Render se inyecta via window._env_.API_URL (ver index.html).
const API_BASE = (window._env_ && window._env_.API_URL) ? window._env_.API_URL.replace(/\/$/, '') : '';

// Convierte un href a URL absoluta apuntando al backend correcto.
// Si API_BASE está definido, lo usa como origen; si no, mantiene ruta relativa.
function toRelative(href) {
  try {
    const u = new URL(href, window.location.origin);
    return API_BASE + u.pathname + u.search;
  } catch {
    return API_BASE + href;
  }
}

async function api(path, options = {}) {
  const res = await fetch(toRelative(path), {
    ...options,
    headers: {
      'X-API-Version': API_VERSION,
      'Accept': 'application/hal+json, application/json',
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...(options.headers || {})
    }
  });
  const text = await res.text();
  const body = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw { status: res.status, message: (body && body.message) || res.statusText };
  }
  return body;
}

const today = new Date().toISOString().slice(0, 10);

Vue.createApp({
  data() {
    return {
      apiVersion: API_VERSION,
      host: window.location.hostname,
      tab: 'search',
      loading: false,
      error: null,
      health: 'unknown',
      filters: { city: '', date: '', currency: 'USD', size: 10 },
      result: null,
      lastMs: 0,
      detail: null,
      created: null,
      labels: { first: '« Primera', prev: '‹ Anterior', next: 'Siguiente ›', last: 'Última »' },
      form: {
        hotelName: '', city: '', address: '', stars: 4,
        seasonName: 'Alta', startDate: today, endDate: today,
        pricePerNight: 100, currency: 'USD'
      }
    };
  },
  computed: {
    rates() {
      return (this.result && this.result._embedded && this.result._embedded.hotelRateResponseList) || [];
    },
    healthLabel() {
      return { up: 'API UP', down: 'API DOWN', unknown: 'API …' }[this.health];
    }
  },
  mounted() {
    this.checkHealth();
    this.search(0);
  },
  methods: {
    money(v, cur) {
      try {
        return new Intl.NumberFormat('es-CO', { style: 'currency', currency: cur }).format(v);
      } catch {
        return `${v} ${cur}`;
      }
    },
    async checkHealth() {
      try {
        const r = await fetch(API_BASE + '/actuator/health');
        const b = await r.json();
        this.health = b.status === 'UP' ? 'up' : 'down';
      } catch {
        this.health = 'down';
      }
    },
    buildUrl(page) {
      const p = new URLSearchParams({ currency: this.filters.currency, page, size: this.filters.size });
      if (this.filters.city.trim()) p.set('city', this.filters.city.trim());
      if (this.filters.date) p.set('date', this.filters.date);
      return `/api/hotels/cheapest?${p}`;
    },
    search(page) {
      return this.follow(this.buildUrl(page));
    },
    async follow(href) {
      this.loading = true;
      this.error = null;
      const t0 = performance.now();
      try {
        this.result = await api(href);
        this.lastMs = Math.round(performance.now() - t0);
      } catch (e) {
        this.error = e;
      } finally {
        this.loading = false;
      }
    },
    followCheapest(href) {
      const u = new URL(href, window.location.origin);
      this.filters.city = u.searchParams.get('city') || '';
      this.filters.currency = u.searchParams.get('currency') || 'USD';
      this.filters.date = '';
      this.tab = 'search';
      this.follow(href);
    },
    async openDetail(href) {
      try {
        this.detail = await api(href);
      } catch (e) {
        this.error = e;
      }
    },
    async create() {
      this.loading = true;
      this.error = null;
      this.created = null;
      try {
        this.created = await api('/api/rates', { method: 'POST', body: JSON.stringify(this.form) });
      } catch (e) {
        this.error = e;
      } finally {
        this.loading = false;
      }
    }
  }
}).mount('#app');
