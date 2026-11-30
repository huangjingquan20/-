import { createApp } from 'vue';
import ElementPlus, { ElMessage } from 'element-plus';
import 'element-plus/dist/index.css';
import './style.css';
import App from './App.vue';
import router from './router';
import { setUnauthorizedHandler } from './utils/api';
import { vRipple, vTilt } from './directives/vInteractive';

// 全局 401 未授权统一重定向，防止登录过期或被强制下线后滞留受保护页面
setUnauthorizedHandler(() => {
  const current = router.currentRoute.value;
  if (current.path === '/login') return;
  ElMessage.error('登录状态已过期，请重新登录');
  router.replace({ path: '/login', query: { redirect: current.fullPath } });
});

const app = createApp(App);
app.use(ElementPlus);
app.use(router);
app.directive('tilt', vTilt);
app.directive('ripple', vRipple);
app.mount('#app');
