import { createRouter, createWebHistory } from 'vue-router';

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/map' },
    { path: '/map', name: 'map', component: () => import('./views/MapPage.vue') },
    { path: '/listings/:id/3d', name: 'listing-3d', component: () => import('./views/Listing3DPage.vue'), props: true },
    { path: '/listings/:id', name: 'listing', component: () => import('./views/ListingAnalysisPage.vue'), props: true },
    { path: '/compare', name: 'compare', component: () => import('./views/ComparePage.vue') },
    { path: '/tools', name: 'tools', component: () => import('./views/ToolsPage.vue') },
    { path: '/watch', name: 'watch', component: () => import('./views/WatchPage.vue') },
    { path: '/regulations', name: 'regulations', component: () => import('./views/RegulationPage.vue') },
  ],
});
