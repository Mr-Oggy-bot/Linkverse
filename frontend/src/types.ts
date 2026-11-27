export type View = 'overview' | 'links' | 'analytics' | 'lab' | 'live';
export type Dataset = 'real' | 'synthetic' | 'all';
export type Algorithm = 'BASE62' | 'RANDOM' | 'HASH';
export type Bucket = { label: string; value: number };
export type Profile = { id: string; email: string; displayName: string; timezone: string; createdAt: string };
export type Auth = { accessToken: string; tokenType: string; expiresAt: string; user: Profile };
export type Link = {
  id: string; code: string; shortUrl: string; targetUrl: string; title: string; category: string;
  androidUrl: string | null; iosUrl: string | null; passwordProtected: boolean; active: boolean;
  oneTime: boolean; consumedAt: string | null; expiresAt: string | null; tags: string[];
  algorithm: Algorithm; synthetic: boolean; createdAt: string; updatedAt: string; version: number;
};
export type LinkInput = {
  targetUrl: string; title: string; category: string; alias?: string; algorithm?: Algorithm;
  androidUrl: string | null; iosUrl: string | null; password: string | null; active: boolean;
  oneTime: boolean; expiresAt: string | null; tags: string[];
};
export type Page<T> = { items: T[]; page: number; size: number; totalElements: number; totalPages: number };
export type Dashboard = {
  dataset: Dataset; totalLinks: number; activeLinks: number; expiredLinks: number; totalClicks: number;
  cacheHitRatio: number; averageRedirectLatencyMs: number; clicksOverTime: Bucket[];
  popularLinks: Bucket[]; devices: Bucket[]; browsers: Bucket[]; referrers: Bucket[];
  geography: Bucket[]; latencyDefinition: string;
};
export type Measurement = {
  name: string; status: 'MEASURED' | 'UNAVAILABLE'; samples: number; meanMs: number;
  medianMs: number; p95Ms: number; throughputPerSecond: number; collisions: number;
  collisionFrequency: number; cacheHitRatio: number | null; note: string;
};
export type Benchmark = {
  id: string; status: 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED'; createdAt: string;
  completedAt: string | null; error: string | null;
  results: null | { measurements: Measurement[]; iterations: number; concurrency: number; warmupOperationsPerStage: number; environment: string };
};
export type CacheStats = { available: boolean; hits: number; misses: number; failures: number; invalidations: number; hitRatio: number; ttlSeconds: number; scope: string };
export type Traffic = { owner: string; linkId: string; code: string; device: string; browser: string; country: string; cacheHit: boolean; latencyNanos: number; timestamp: string; synthetic: boolean; stages: string[] };
export type Demo = { kind: 'synthetic'; capturedAt: string; dashboard: Dashboard; links: Link[]; benchmark: Benchmark | null };
export type Resolution = { destination: string; code: string; cacheHit: boolean; stages: string[]; serverLatencyNanos: number };
