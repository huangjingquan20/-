import { createRouter, createWebHashHistory } from 'vue-router';
import BackendLayout from '@/components/BackendLayout.vue';
import { getAuth } from '../utils/api';

const backendRoutes = [
  {
    path: '/back',
    component: BackendLayout,
    redirect: '/back/analysis',
    children: [
      {
        path: '/back/analysis',
        name: 'analysis',
        component: () => import('@/views/analysis.vue'),
      },
      {
        path: '/back/alerts',
        name: 'alerts',
        component: () => import('@/views/alerts.vue'),
      },
      {
        path: '/back/articles',
        name: 'articles',
        component: () => import('@/views/articles.vue'),
      },
      {
        path: '/back/consultations',
        name: 'consultations',
        component: () => import('@/views/consultations.vue'),
      },
      {
        path: '/back/users',
        name: 'users',
        component: () => import('@/views/users.vue'),
      },
      {
        path: '/back/system',
        name: 'system',
        component: () => import('@/views/system.vue'),
      },
    ],
  },
];

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', name: 'home', component: () => import('@/views/home.vue') },
    { path: '/knowledge', name: 'knowledge', component: () => import('@/views/knowledge.vue') },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/login.vue'),
      meta: { guestOnly: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/register.vue'),
      meta: { guestOnly: true },
    },
    {
      path: '/chat',
      name: 'chat',
      component: () => import('@/views/chat.vue'),
      meta: { requiresAuth: true, role: 'user' },
    },
    {
      path: '/mood',
      name: 'mood',
      component: () => import('@/views/mood.vue'),
      meta: { requiresAuth: true, role: 'user' },
    },
    ...backendRoutes,
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/not-found.vue'),
    },
  ],
});

router.beforeEach((to) => {
  const rawAuth = getAuth();
  const hasValidToken = Boolean(rawAuth?.token);
  const auth = hasValidToken ? rawAuth : null;
  const isAdmin = auth?.role === 'admin';
  if (to.meta.guestOnly && auth) {
    return isAdmin ? '/back/analysis' : '/';
  }
  // 管理员只用后台，访问任何前台页面都统一回到数据分析
  if (isAdmin && !to.path.startsWith('/back')) return '/back/analysis';
  if (to.path.startsWith('/back') && !auth)
    return { path: '/login', query: { redirect: to.fullPath } };
  if (to.meta.requiresAuth && !auth)
    return { path: '/login', query: { redirect: to.fullPath } };
  if (to.meta.role && auth?.role !== to.meta.role)
    return isAdmin ? '/back/analysis' : '/login';
  if (to.path.startsWith('/back') && auth.role !== 'admin') return '/chat';
});

export default router;
